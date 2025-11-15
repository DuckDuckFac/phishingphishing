# 파일명: 2_test_exaone_optimum.py
from optimum.onnxruntime import ORTModelForCausalLM
from transformers import AutoTokenizer
import time
import os
import torch
import warnings

# 경고 무시
warnings.filterwarnings("ignore")

print("="*70)
print("Optimum으로 변환된 EXAONE ONNX 모델 - 보이스 피싱 탐지 테스트")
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

# --- 설정 ---
MODEL_DIR = "./exaone-onnx-optimum"  # 1단계에서 생성된 디렉토리
DEVICE = "cuda" if torch.cuda.is_available() else "cpu"
PROVIDER = "CUDAExecutionProvider" if DEVICE == "cuda" else "CPUExecutionProvider"

# --- 1. 모델 로드 ---
print(f"\n[1단계] 변환된 ONNX 모델 로드 중...")
print(f"  - 모델 경로: {MODEL_DIR}")
print(f"  - Provider: {PROVIDER}")

if not os.path.exists(MODEL_DIR):
    print(f"✗ 모델 디렉토리를 찾을 수 없습니다: {MODEL_DIR}")
    print("  - `1_convert_exaone_optimum.py`를 먼저 실행하여 모델을 변환하세요.")
    exit(1)

try:
    # ORTModelForCausalLM.from_pretrained는 Reshape 문제를 해결하고 .generate()를 지원
    model = ORTModelForCausalLM.from_pretrained(
        MODEL_DIR,
        provider=PROVIDER,
        use_cache=True, # 생성 속도 향상을 위해 KV 캐시 사용
        local_files_only=True
    )
    tokenizer = AutoTokenizer.from_pretrained(MODEL_DIR, local_files_only=True)
    print("✓ 모델 및 토크나이저 로드 성공!")

except Exception as e:
    print(f"✗ 모델 로드 실패: {e}")
    print("  - `onnxruntime-gpu`가 올바르게 설치되었는지 확인하세요.")
    print("  - CUDA 버전과 호환되는지 확인하세요.")
    exit(1)

# --- 2. 탐지 함수 ---
def detect_phishing(model, tokenizer, text_to_analyze: str, device: str):
    """Optimum ONNX 모델로 보이스 피싱을 탐지합니다."""
    print(f"\n--- 분석 시작: '{text_to_analyze[:40]}...' ---")
    prompt = PROMPT_TEMPLATE.format(input_text=text_to_analyze)
    inputs = tokenizer(prompt, return_tensors="pt").to(device)

    start_time = time.time()
    # .generate() 메소드를 직접 사용할 수 있어 매우 편리합니다.
    output_ids = model.generate(**inputs, max_new_tokens=100)
    end_time = time.time()
    inference_time = (end_time - start_time) * 1000

    full_output = tokenizer.decode(output_ids[0], skip_special_tokens=True)
    # "출력:" 이후의 텍스트만 깔끔하게 추출
    try:
        result = full_output.split("출력:")[-1].strip()
    except IndexError:
        result = "[분석 오류] '출력:' 키워드를 찾을 수 없습니다."

    print(f"✅ 분석 완료! (소요 시간: {inference_time:.2f}ms)")
    print(f"모델 결과: {result}")
    return inference_time

# --- 3. 테스트 실행 ---
print("\n[2단계] 보이스피싱 탐지 테스트 시작...")
test_cases = [
    "[Web발신] 김철수님, 해외결제 975,000원 승인. 본인 아닐 시 즉시 소비자보호원(159*-****)으로 문의 바랍니다.",
    "아들, 지금 통화 어려우니 50만원만 이쪽으로 보내줘. 나중에 전화할게.",
    "김대리, 오늘 회의 자료 준비 다 됐지? 오후에 봅시다."
]
try:
    results = [detect_phishing(model, tokenizer, text, DEVICE) for text in test_cases]

    # --- 4. 결과 요약 ---
    print("\n" + "="*70)
    print("테스트 결과 요약")
    print("="*70)
    print(f"- 모델: EXAONE 4.0 1.2B (Optimum ONNX)")
    print(f"- Provider: {model.providers[0]}")
    print(f"- 평균 추론 시간: {sum(results) / len(results):.2f}ms")
    print("\n✓ `optimum`으로 변환된 모델이 GPU에서 정상적으로 작동합니다!")

except Exception as e:
     print(f"\n✗ 테스트 실행 중 오류 발생: {e}")

print("\n" + "="*70)
print("모든 과정이 종료되었습니다.")
print("="*70)
