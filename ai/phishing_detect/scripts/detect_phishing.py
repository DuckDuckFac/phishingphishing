import torch
from transformers import AutoModelForCausalLM, AutoTokenizer, BitsAndBytesConfig
import time
import argparse
import os
# 로컬 모델 사용 시 .env 파일과 토큰은 필요 없으므로 아래 두 줄은 삭제해도 됩니다.
# from dotenv import load_dotenv
# load_dotenv()

# 양자화 없이 실행
# python detect_phishing.py

# 또는 4-bit 양자화로 실행
# python detect_phishing.py --quantize 4bit

# 또는 8-bit 양자화로 실행
# python detect_phishing.py --quantize 4bit

# --- Few-Shot 프롬프트 템플릿 (이전과 동일) ---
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

# detect_phishing 함수는 이전과 동일합니다.
def detect_phishing(model, tokenizer, text_to_analyze: str, device: str):
    """
    Few-shot 프롬프트를 사용하여 주어진 텍스트의 피싱 여부를 판별합니다.
    """
    print(f"\n--- 분석 시작: '{text_to_analyze}' ---")
    prompt = PROMPT_TEMPLATE.format(input_text=text_to_analyze)
    input_ids = tokenizer(prompt, return_tensors="pt")["input_ids"].to(device)
    
    start_time = time.time()
    output = model.generate(
        input_ids, max_new_tokens=100, do_sample=True, top_k=50,
        early_stopping=True, eos_token_id=tokenizer.eos_token_id,
        pad_token_id=tokenizer.pad_token_id
    )
    end_time = time.time()
    
    full_output = tokenizer.decode(output[0], skip_special_tokens=True)
    result = full_output.split("[실제 분석 작업]\n입력:")[1].split("출력:")[1].strip()
    
    print(f"✅ 분석 완료! (소요 시간: {end_time - start_time:.2f}초)")
    print(f"모델 결과: {result}")
    return result

def main(quantize_mode: str = None):
    """
    모델을 로드하고 피싱 탐지를 실행하는 메인 함수
    """
    # --- 1. 모델 경로 및 환경 설정 ---
    # 다운로드한 로컬 모델 폴더 경로를 지정합니다.
    MODEL_PATH = "./kanana-nano-2.1b-base-local"

    print(f"--- 1. 로컬 모델 로드: {os.path.abspath(MODEL_PATH)} ---")
    device = "cuda" if torch.cuda.is_available() else "cpu"
    
    quantization_config = None
    dtype = torch.bfloat16
    
    if quantize_mode == '8bit':
        quantization_config = BitsAndBytesConfig(load_in_8bit=True)
        dtype = torch.float16
    elif quantize_mode == '4bit':
        quantization_config = BitsAndBytesConfig(
            load_in_4bit=True,
            bnb_4bit_compute_dtype=torch.bfloat16,
            bnb_4bit_quant_type="nf4",
            bnb_4bit_use_double_quant=True,
        )

    try:
        # --- 2. 로컬 경로에서 모델과 토크나이저 불러오기 ---
        # HF_TOKEN은 더 이상 필요 없습니다.
        model = AutoModelForCausalLM.from_pretrained(
            MODEL_PATH,  # Hugging Face ID 대신 로컬 경로 사용
            quantization_config=quantization_config,
            dtype=dtype,
            trust_remote_code=True,
            device_map="auto",
        )
        tokenizer = AutoTokenizer.from_pretrained(
            MODEL_PATH  # Hugging Face ID 대신 로컬 경로 사용
        )
        print("✅ 모델 로드 완료!\n")

        # --- 피싱 탐지 테스트 (이전과 동일) ---
        text_1 = "고객님, 신한은행입니다. 고객님의 계좌에서 이상 해외 거래가 감지되어 본인 확인이 필요합니다. 아래 링크를 클릭하여 인증을 완료해주세요. [http://shinhan-bank-info.com](http://shinhan-bank-info.com)"
        text_2 = "엄마, 나 폰 액정 깨져서 수리 맡겼어. 보험 처리 때문에 그런데 100만원만 이쪽으로 먼저 보내줄 수 있어? 확인하고 바로 줄게. 123-456-7890 OOO은행"
        text_3 = "오늘 저녁 7시에 스터디룸 예약했습니다. 잊지 말고 시간 맞춰서 오세요!"

        detect_phishing(model, tokenizer, text_1, device)
        detect_phishing(model, tokenizer, text_2, device)
        detect_phishing(model, tokenizer, text_3, device)

    except Exception as e:
        print(f"\n오류가 발생했습니다: {e}")

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Kanana 모델로 피싱 텍스트를 탐지합니다.")
    parser.add_argument("--quantize", type=str, choices=['8bit', '4bit'], default=None,
                        help="양자화 모드를 선택합니다: '8bit' 또는 '4bit'")
    args = parser.parse_args()
    
    main(quantize_mode=args.quantize)
