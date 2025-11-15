import torch
from transformers import AutoTokenizer, AutoModelForCausalLM
import onnxruntime as ort
import numpy as np
import time
import os
import shutil
import warnings

# 경고 무시
warnings.filterwarnings("ignore")

print("="*70)
print("EXAONE 4.0 1.2B 모델 - GPU 기반 ONNX 테스트 (다운로드 포함)")
print("="*70)

# --- Few-Shot 프롬프트 템플릿 ---
PROMPT_TEMPLATE = """당신은 주어진 텍스트가 보이스 피싱인지 판별하는 AI 전문가입니다. 아래는 한국 보이스 피싱의 주요 특징입니다.

[보이스 피싱 특징]
- 검찰, 경찰, 금융감독원 등 공신력 있는 기관을 사칭합니다.
- "계좌 범죄 연루", "개인정보 유출" 등 심각한 위기 상황을 연출하여 심리적으로 압박합니다.
- 문제 해결을 명목으로 자금 이체나 금융 정보(비밀번호, 인증번호)를 요구합니다.

[작업 지시]
아래 "입력" 텍스트가 보이스 피싱인지 판별하고, "출력" 형식에 맞춰 '피싱 확률'과 '판단 이유'를 100자 내외로 생성하세요.

---
[예시 1]
입력: "[Web발신] 김민준님, 해외결제 875,000원 승인. 본인 아닐 시 즉시 한국소비자원(158*-****)으로 문의 바랍니다."
출력: 피싱 확률 98%. 해외결제를 미끼로 불안감을 조성하고, 공식 기관이 아닌 특정 번호로의 연락을 유도하는 전형적인 스미싱 패턴입니다.

[예시 2]
입력: "안녕하세요, 주문하신 택배 금일 오후 3~5시 사이에 방문 예정입니다. 부재 시 문 앞에 두겠습니다."
출력: 피싱 확률 5%. 일상적인 택배 알림 메시지로, 금전이나 개인정보를 요구하는 내용이 없어 피싱으로 의심할 만한 정황이 없습니다.

[예시 3]
입력: "서울중앙지검 첨단수사팀 OOO 수사관입니다. 현재 김철수 씨 명의의 대포통장이 금융사기 범죄에 사용된 정황이 포착되어 연락드렸습니다. 조속한 해결을 위해 저희가 보내드리는 앱을 설치하십시오."
출력: 피싱 확률 99%. 검찰을 사칭하고 대포통장 연루라는 심각한 상황을 연출하며, 출처 불명의 앱 설치를 유도하고 있습니다.

---
[실제 분석 작업]
입력: "{input_text}"
출력:"""

# ===========================================
# 설정
# ===========================================

# Hugging Face 모델 이름
MODEL_NAME = "LGAI-EXAONE/EXAONE-4.0-1.2B"

# 임시 ONNX 모델 저장 경로
TEMP_ONNX_DIR = "./temp_exaone_onnx"
TEMP_ONNX_PATH = os.path.join(TEMP_ONNX_DIR, "exaone-temp.onnx")

# 디바이스 및 Provider 설정
DEVICE = "cuda" if torch.cuda.is_available() else "cpu"
PROVIDER = "CUDAExecutionProvider" if DEVICE == "cuda" else "CPUExecutionProvider"

print(f"\n[설정]")
print(f"  - 모델: {MODEL_NAME}")
print(f"  - 사용 디바이스: {DEVICE}")
print(f"  - ONNX Provider: {PROVIDER}")

# ===========================================
# 1단계: Hugging Face 토큰 입력 및 모델 다운로드
# ===========================================

HF_TOKEN = input("\nHugging Face 액세스 토큰을 입력하세요 (필요시): ")
if not HF_TOKEN.strip():
    HF_TOKEN = None

print("\n[1단계] 모델 및 토크나이저 다운로드 중... (시간이 걸릴 수 있습니다)")

try:
    tokenizer = AutoTokenizer.from_pretrained(
        MODEL_NAME,
        use_auth_token=HF_TOKEN,
        trust_remote_code=True
    )
    print("✓ 토크나이저 다운로드 성공")

    model = AutoModelForCausalLM.from_pretrained(
        MODEL_NAME,
        use_auth_token=HF_TOKEN,
        trust_remote_code=True,
        torch_dtype=torch.float32,
        device_map=DEVICE
    )
    print("✓ Float32 모델 다운로드 성공")

except Exception as e:
    print(f"✗ 모델 다운로드 실패: {e}")
    print("  - 액세스 토큰이 올바른지 확인하세요.")
    print("  - 또는 `pip install --upgrade transformers`를 시도해보세요.")
    exit(1)

# ===========================================
# 2단계: ONNX 변환 준비
# ===========================================

print("\n[2단계] ONNX 변환 준비 중...")

if tokenizer.pad_token is None:
    tokenizer.pad_token = tokenizer.eos_token
    print("✓ 패딩 토큰 설정 완료")

model.eval()
if hasattr(model.config, "use_cache"):
    model.config.use_cache = False
    print("✓ KV 캐시 비활성화 완료")

os.makedirs(TEMP_ONNX_DIR, exist_ok=True)

# ModelWrapper 정의
class OnnxModelWrapper(torch.nn.Module):
    def __init__(self, model):
        super().__init__()
        self.model = model
    
    def forward(self, input_ids, attention_mask):
        with torch.no_grad():
            outputs = self.model(
                input_ids=input_ids,
                attention_mask=attention_mask,
                return_dict=False,
                use_cache=False
            )
        return outputs[0]

wrapper_model = OnnxModelWrapper(model)
wrapper_model.eval()
wrapper_model.to(DEVICE)
print("✓ ONNX ModelWrapper 생성 완료")

# ===========================================
# 3단계: ONNX 모델로 변환
# ===========================================

print("\n[3단계] ONNX 모델로 변환 중... (수 분 소요)")

try:
    dummy_input = tokenizer("Test", return_tensors="pt")
    input_ids = dummy_input['input_ids'].to(DEVICE)
    attention_mask = dummy_input['attention_mask'].to(DEVICE)

    torch.onnx.export(
        wrapper_model,
        (input_ids, attention_mask),
        TEMP_ONNX_PATH,
        input_names=['input_ids', 'attention_mask'],
        output_names=['logits'],
        opset_version=14,
        do_constant_folding=True,
        use_external_data_format=True,
        verbose=False,
        dynamic_axes={
            'input_ids': {0: 'batch_size', 1: 'sequence_length'},
            'attention_mask': {0: 'batch_size', 1: 'sequence_length'},
            'logits': {0: 'batch_size', 1: 'sequence_length', 2: 'vocab_size'}
        }
    )
    print(f"✓ ONNX 변환 성공! 임시 파일: {TEMP_ONNX_PATH}")

except Exception as e:
    print(f"✗ ONNX 변환 실패: {e}")
    shutil.rmtree(TEMP_ONNX_DIR) # 실패 시 정리
    exit(1)

# ===========================================
# 4단계: ONNX Runtime 세션 생성 및 테스트
# ===========================================

print("\n[4단계] ONNX Runtime 세션 생성 및 테스트 실행...")

try:
    sess = ort.InferenceSession(TEMP_ONNX_PATH, providers=[PROVIDER, "CPUExecutionProvider"])
    actual_provider = sess.get_providers()[0]
    print(f"✓ ONNX 세션 생성 성공 (실제 사용 Provider: {actual_provider})")

    # 테스트 함수
    def detect_phishing_with_onnx(sess, tokenizer, text_to_analyze: str):
        print(f"\n--- 분석 시작: '{text_to_analyze[:40]}...' ---")
        prompt = PROMPT_TEMPLATE.format(input_text=text_to_analyze)
        inputs = tokenizer(prompt, return_tensors="pt", padding=True, max_length=512, truncation=True)
        
        input_ids = inputs["input_ids"].numpy().astype(np.int64)
        attention_mask = inputs["attention_mask"].numpy().astype(np.int64)
        
        start_time = time.time()
        ort_inputs = {'input_ids': input_ids, 'attention_mask': attention_mask}
        ort_outputs = sess.run(None, ort_inputs)
        end_time = time.time()
        
        inference_time = (end_time - start_time) * 1000
        
        # 간단한 디코딩 (다음 토큰 예측)
        logits = ort_outputs[0]
        next_token_id = np.argmax(logits[0, -1, :])
        predicted_token = tokenizer.decode([next_token_id])

        print(f"✅ 분석 완료!")
        print(f"  - 추론 시간: {inference_time:.2f}ms")
        print(f"  - 예측 결과 (다음 토큰): '{predicted_token}'")
        return inference_time

    # 테스트 실행
    test_cases = [
        "[Web발신] 김철수님, 해외결제 975,000원 승인. 본인 아닐 시 즉시 소비자보호원(159*-****)으로 문의 바랍니다.",
        "아들, 지금 통화 어려우니 50만원만 이쪽으로 보내줘. 나중에 전화할게.",
        "김대리, 오늘 회의 자료 준비 다 됐지? 오후에 봅시다."
    ]
    results = [detect_phishing_with_onnx(sess, tokenizer, text) for text in test_cases]

    # 결과 요약
    print("\n" + "="*70)
    print("테스트 결과 요약")
    print("="*70)
    print(f"- 모델: {MODEL_NAME} (Float32 ONNX)")
    print(f"- Provider: {actual_provider}")
    print(f"- 평균 추론 시간: {sum(results) / len(results):.2f}ms")
    print("\n✓ 모든 테스트 완료!")

except Exception as e:
    print(f"✗ ONNX Runtime 테스트 실패: {e}")

finally:
    # ===========================================
    # 5단계: 임시 파일 정리
    # ===========================================
    print("\n[5단계] 임시 파일 정리 중...")
    if os.path.exists(TEMP_ONNX_DIR):
        shutil.rmtree(TEMP_ONNX_DIR)
        print(f"✓ 임시 디렉토리 삭제 완료: {TEMP_ONNX_DIR}")

print("\n" + "="*70)
print("모든 과정이 종료되었습니다.")
print("="*70)
