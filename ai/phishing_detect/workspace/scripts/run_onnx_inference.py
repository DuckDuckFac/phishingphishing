import torch
from optimum.onnxruntime import ORTModelForCausalLM
from transformers import AutoTokenizer
import time
import os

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


def detect_phishing(model, tokenizer, text_to_analyze: str, device: str):
    print(f"\n--- 분석 시작: '{text_to_analyze}' ---")
    prompt = PROMPT_TEMPLATE.format(input_text=text_to_analyze)
    
    inputs = tokenizer(prompt, return_tensors="pt")
    input_ids = inputs["input_ids"].to(device)
    attention_mask = inputs["attention_mask"].to(device)

    if tokenizer.pad_token_id is None:
        tokenizer.pad_token_id = tokenizer.eos_token_id

    start_time = time.time()
    
    # CLI에서 --task text-generation으로 변환했으므로, use_cache=True(기본값)로 동작해야 합니다.
    output = model.generate(
        input_ids, 
        attention_mask=attention_mask,
        max_new_tokens=100, 
        do_sample=True, 
        top_k=50,
        eos_token_id=tokenizer.eos_token_id,
        pad_token_id=tokenizer.pad_token_id
    )
    end_time = time.time()
    
    full_output = tokenizer.decode(output[0], skip_special_tokens=True)
    
    try:
        result = full_output.split("출력:")[1].strip()
    except IndexError:
        result = "[오류] 출력 형식 분석 실패. 전체 출력: " + full_output

    print(f"✅ 분석 완료! (소요 시간: {end_time - start_time:.2f}초)")
    print(f"모델 결과: {result}")
    return result

def main():
    # [수정] 최종적으로 생성된 ONNX 모델 폴더를 지정합니다.
    ONNX_MODEL_PATH = "./kanana-nano-2.1b-onnx-final"
    print(f"--- 1. ONNX 모델 로드 시도: {os.path.abspath(ONNX_MODEL_PATH)} ---")
    
    device = "cuda" if torch.cuda.is_available() else "cpu"
    provider = "CUDAExecutionProvider" if device == "cuda" else "CPUExecutionProvider"
    print(f"사용 장치(Provider): {provider}")

    try:
        # [수정] use_cache=True 옵션을 로딩 시에도 명시적으로 전달합니다.
        model = ORTModelForCausalLM.from_pretrained(
            ONNX_MODEL_PATH, 
            provider=provider, 
            use_cache=True, # 캐시 사용을 명시
            local_files_only=True
        )
        tokenizer = AutoTokenizer.from_pretrained(ONNX_MODEL_PATH, local_files_only=True)
        
        print("✅ ONNX 모델 로드 완료!\n")

        # 테스트 텍스트...
        text_1 = "고객님, 신한은행입니다. 고객님의 계좌에서 이상 해외 거래가 감지되어 본인 확인이 필요합니다..."
        text_2 = "엄마, 나 폰 액정 깨져서..."
        text_3 = "오늘 저녁 7시에 스터디룸 예약했습니다..."

        detect_phishing(model, tokenizer, text_1, device)
        detect_phishing(model, tokenizer, text_2, device)
        detect_phishing(model, tokenizer, text_3, device)

    except Exception as e:
        print(f"\n❌ 오류가 발생했습니다: {e}")

if __name__ == "__main__":
    main()