import os
import json
import requests
import time
from dotenv import load_dotenv

# .env 파일에서 환경 변수 로드
load_dotenv()

# --- 설정값 ---
API_URL = "https://gms.ssafy.io/gmsapi/api.openai.com/v1/chat/completions"
API_KEY = os.getenv("GMS_KEY")
INPUT_FILE = r'C:\Users\SSAFY\Desktop\project\S13P31B104\ai\phishing_detect\data\cleaned_data.json'
# <<<--- 최종 결과가 저장될 파일 이름
OUTPUT_FILE = "finetuning_dataset_gpt5_mini_final.jsonl" 
MODEL_NAME = "gpt-5-mini"
CHUNK_SIZE = 10 # 10개 단위로 진행 상황 출력
API_DELAY_SECONDS = 1 # API 호출 사이의 지연 시간 (초)

def generate_reason_with_gpt(transcript, label):
    if not API_KEY:
        raise ValueError("GMS_KEY가 .env 파일에 설정되지 않았습니다.")

    headers = {
        "Content-Type": "application/json",
        "Authorization": f"Bearer {API_KEY}"
    }
    
    label_text = "피싱" if label == 1 else "정상"
    
    # "깡 텍스트" 프롬프트
    raw_prompt = f"""
As an expert AI, your task is to generate a detailed, single-paragraph reason in Korean for the provided judgment. This reason is for fine-tuning a smaller AI, so it must be logical, clear, and context-rich.

### Guiding Principles:
1.  **Contextual Analysis**: Explain the *implication* of the words used.
2.  **Chain of Thought**: Briefly outline the logical flow.
3.  **Specify Tactics**: Use terms like "기관 사칭", "심리적 압박", "긴급성 조성", "정보 요구".
4.  **Contrastive Explanation (for 'Normal' cases)**: State what phishing elements are *absent*.
5.  **Format**: A single, well-written Korean paragraph.

---
### Example 1 (Phishing):
- **Transcript**: "서울중앙지검입니다. 선생님 명의의 대포통장이 발견됐으니 조용한 곳으로 가서 전화 받으세요."
- **Generated Reason**: 검찰이라는 공신력 있는 기관을 사칭하여 피해자에게 심리적 압박을 가하고, '조용한 곳'으로 이동하라는 구체적인 지시를 통해 상황을 통제하려는 시도가 명백한 피싱의 특징과 일치합니다.

---
### Example 2 (Normal):
- **Transcript**: "네 고객님, 주문하신 상품 배송 관련해서 연락드렸습니다. 내일 오후 3시쯤 방문 괜찮으신가요?"
- **Generated Reason**: 상품 배송 시간 조율을 목적으로 하는 일상적인 고객 서비스 대화이며, 금전을 요구하거나 불필요한 긴급성을 조성하는 등 피싱으로 의심할 만한 요소가 전혀 없습니다.

---
### Your Task:
- **Transcript**: "{transcript}"
- **Judgment**: {label_text}
- **Generated Reason**:
"""

    payload = {
        "model": MODEL_NAME,
        "messages": [
            { "role": "user", "content": raw_prompt.strip() }
        ],
    }

    try:
        response = requests.post(API_URL, headers=headers, json=payload, timeout=90)
        response.raise_for_status()
        reason = response.json()["choices"][0]["message"]["content"].strip()
        return reason
    except requests.exceptions.RequestException as e:
        return f"오류 발생: {e}, 서버 응답: {response.text}"
    except Exception as e:
        return f"알 수 없는 오류 발생: {e}"

# <<<--- [핵심 수정] main 함수를 전체 데이터 처리 및 파일 저장용으로 복원
def main():
    try:
        with open(INPUT_FILE, 'r', encoding='utf-8') as f:
            total_data = json.load(f)
    except Exception as e:
        print(f"파일 로드 오류: {e}")
        return

    total_count = len(total_data)
    augmented_data = []
    
    print(f"총 {total_count}개의 전체 데이터에 대한 상세 이유 생성을 시작합니다...")
    print(f"모델: {MODEL_NAME}, 작업 단위: {CHUNK_SIZE}, 호출 간 지연: {API_DELAY_SECONDS}초\n")

    for i, item in enumerate(total_data):
        transcript = item.get("transcript")
        label = item.get("label")

        if transcript is None or label is None:
            print(f"경고: {i+1}번째 항목 스킵 (필드 부족)")
            continue
            
        label_text = "피싱" if label == 1 else "정상"
        reason = generate_reason_with_gpt(transcript, label)
        
        if "오류" in reason:
            print(f"경고: {i+1}번째 항목 이유 생성 실패. 건너뜁니다. (사유: {reason})")
            continue

        new_item = {
            "instruction": "다음 통화 내용을 분석하고 피싱 여부를 판정하세요.",
            "input": transcript,
            "output": f"판정: {label_text}\n이유: {reason}"
        }
        augmented_data.append(new_item)
        
        if (i + 1) % CHUNK_SIZE == 0 or (i + 1) == total_count:
            print(f"✅ {i + 1}/{total_count}개 작업 완료...")
        
        time.sleep(API_DELAY_SECONDS)

    # 최종 결과를 JSON Lines 파일로 저장
    try:
        with open(OUTPUT_FILE, 'w', encoding='utf-8') as f:
            for entry in augmented_data:
                f.write(json.dumps(entry, ensure_ascii=False) + '\n')
        print(f"\n🎉 모든 작업이 완료되었습니다! {len(augmented_data)}개의 데이터가 '{OUTPUT_FILE}' 파일에 성공적으로 저장되었습니다.")
    except IOError as e:
        print(f"\n오류: 결과를 '{OUTPUT_FILE}' 파일에 저장하는 데 실패했습니다: {e}")

if __name__ == "__main__":
    main()
