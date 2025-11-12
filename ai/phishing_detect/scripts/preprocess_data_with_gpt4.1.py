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
OUTPUT_FILE = "finetuning_dataset_final.jsonl" 
MODEL_NAME = "gpt-4.1"
CHUNK_SIZE = 10 # 10개 단위로 진행 상황 출력
API_DELAY_SECONDS = 1 # API 호출 사이의 지연 시간 (초)

# --- 시스템 프롬프트 (검증된 상세 버전) ---
SYSTEM_PROMPT = """
You are an expert AI that generates detailed, logical reasons for phishing detection, specifically for fine-tuning a smaller language model. Your goal is to provide rich context, not just a simple answer.

### Core Mission:
- Analyze the provided transcript and judgment.
- Generate a detailed, analytical 'reason' that explains the logical steps leading to the judgment.
- The reason must be a single, well-structured Korean paragraph.
- Your output will be used as the ground truth for training another AI, so clarity, accuracy, and richness of context are paramount.
"""

def generate_reason_with_gpt(transcript, label):
    if not API_KEY:
        raise ValueError("GMS_KEY가 .env 파일에 설정되지 않았습니다.")

    headers = {
        "Content-Type": "application/json",
        "Authorization": f"Bearer {API_KEY}"
    }
    
    label_text = "피싱" if label == 1 else "정상"
    
    user_content = f"""
Analyze the following phone call transcript and its final judgment. Based on this, generate a detailed, single-paragraph reason in Korean that a smaller AI model can learn from.

### Guiding Principles for a Good Reason:
1.  **Contextual Analysis**: Don't just state the obvious. Explain the *implication* of the words used. (e.g., "Requesting a move to a 'quiet place' implies an attempt to isolate the victim.")
2.  **Chain of Thought**: Briefly outline the logical flow. (e.g., "The caller first builds authority by impersonating an institution, then creates urgency...")
3.  **Specify Tactics**: Use specific terms like "기관 사칭 (impersonation)", "심리적 압박 (psychological pressure)", "긴급성 조성 (creating urgency)", "정보 요구 (information request)".
4.  **Contrastive Explanation (for 'Normal' cases)**: Explicitly state what phishing elements are *absent*. (e.g., "...does not request sensitive financial information or create undue urgency.")
5.  **Format**: A single, well-written Korean paragraph. No lists, no bullet points.

---
### Example 1 (Phishing):
- **Transcript**: "서울중앙지검입니다. 선생님 명의의 대포통장이 발견됐으니 조용한 곳으로 가서 전화 받으세요."
- **Judgment**: 피싱
- **Your Generated Reason**: 검찰이라는 공신력 있는 기관을 사칭하여 피해자에게 심리적 압박을 가하고, '조용한 곳'으로 이동하라는 구체적인 지시를 통해 상황을 통제하려는 시도가 명백한 피싱의 특징과 일치합니다.

### Example 2 (Normal):
- **Transcript**: "네 고객님, 주문하신 상품 배송 관련해서 연락드렸습니다. 내일 오후 3시쯤 방문 괜찮으신가요?"
- **Judgment**: 정상
- **Your Generated Reason**: 상품 배송 시간 조율을 목적으로 하는 일상적인 고객 서비스 대화이며, 금전을 요구하거나 불필요한 긴급성을 조성하는 등 피싱으로 의심할 만한 요소가 전혀 없습니다.

---
### Your Task:
- **Transcript**: "{transcript}"
- **Judgment**: {label_text}
- **Reason**:
"""

    payload = {
        "model": MODEL_NAME,
        "messages": [
            { "role": "system", "content": SYSTEM_PROMPT },
            { "role": "user", "content": user_content.strip() }
        ],
        "max_tokens": 250,
        "temperature": 0.4,
    }

    try:
        response = requests.post(API_URL, headers=headers, json=payload, timeout=90)
        response.raise_for_status()
        reason = response.json()["choices"][0]["message"]["content"].strip()
        return reason
    except Exception as e:
        return f"오류 발생: {e}"

def main():
    try:
        with open(INPUT_FILE, 'r', encoding='utf-8') as f:
            # <<<--- 전체 데이터를 로드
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
            print(f"경고: {i+1}번째 항목에 'transcript' 또는 'label' 필드가 없습니다. 건너뜁니다.")
            continue
            
        label_text = "피싱" if label == 1 else "정상"

        # GPT-4.1을 통해 상세 이유 생성
        reason = generate_reason_with_gpt(transcript, label)
        
        # 이유 생성 실패 시, 해당 데이터는 제외하고 계속 진행
        if "오류" in reason:
            print(f"경고: {i+1}번째 항목 이유 생성 실패. 건너뜁니다. (사유: {reason})")
            continue

        # 파인튜닝을 위한 최종 데이터 형식
        new_item = {
            "instruction": "다음 통화 내용을 분석하고 피싱 여부를 판정하세요.",
            "input": transcript,
            "output": f"판정: {label_text}\n이유: {reason}"
        }
        augmented_data.append(new_item)
        
        # 10개 작업 단위로 진행 상황 출력
        if (i + 1) % CHUNK_SIZE == 0 or (i + 1) == total_count:
            print(f"✅ {i + 1}/{total_count}개 작업 완료...")
        
        # API 과부하 방지를 위한 딜레이
        time.sleep(API_DELAY_SECONDS)

    # <<<--- 최종 결과를 JSON Lines 파일로 저장
    try:
        with open(OUTPUT_FILE, 'w', encoding='utf-8') as f:
            for entry in augmented_data:
                f.write(json.dumps(entry, ensure_ascii=False) + '\n')
        print(f"\n🎉 모든 작업이 완료되었습니다! {len(augmented_data)}개의 데이터가 '{OUTPUT_FILE}' 파일에 성공적으로 저장되었습니다.")
    except IOError as e:
        print(f"\n오류: 결과를 '{OUTPUT_FILE}' 파일에 저장하는 데 실패했습니다: {e}")

if __name__ == "__main__":
    main()
