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
MODEL_NAME = "gpt-4.1"

# <<<--- [핵심 수정] 파인튜닝 모델의 학습을 위한 상세한 지시 프롬프트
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
    
    # <<<--- [핵심 수정] 사용자 프롬프트에 상세한 규칙과 풍부한 예시 추가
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
        "max_tokens": 250, # 더 상세한 답변을 위해 토큰 수 증가
        "temperature": 0.4, # 약간의 창의성을 허용하여 더 풍부한 문장 생성
    }

    try:
        response = requests.post(API_URL, headers=headers, json=payload, timeout=90)
        response.raise_for_status()
        reason = response.json()["choices"][0]["message"]["content"].strip()
        return reason
    except Exception as e:
        return f"오류 발생: {e}"

# (main 함수는 이전 테스트 코드와 동일)
def main():
    try:
        with open(INPUT_FILE, 'r', encoding='utf-8') as f:
            data = json.load(f)
    except Exception as e:
        print(f"파일 로드 오류: {e}")
        return

    test_data = data[:5]
    total_count = len(test_data)
    
    print(f"총 {total_count}개의 샘플 데이터에 대한 상세 이유 생성을 시작합니다...")
    print(f"모델: {MODEL_NAME}\n")

    for i, item in enumerate(test_data):
        transcript = item.get("transcript")
        label = item.get("label")

        if transcript is None or label is None:
            continue
            
        label_text = "피싱" if label == 1 else "정상"

        print(f"{'='*60}")
        print(f"테스트 {i+1}/{total_count} | 실제 판정: {label_text}")
        print(f"  - 입력 (일부): {transcript[:100]}...")
        
        reason = generate_reason_with_gpt(transcript, label)

        print(f"  - 생성된 상세 이유:\n    {reason}")
        print(f"{'='*60}\n")
        
        time.sleep(1)

    print("✅ 5개 샘플 테스트가 완료되었습니다.")

if __name__ == "__main__":
    main()
