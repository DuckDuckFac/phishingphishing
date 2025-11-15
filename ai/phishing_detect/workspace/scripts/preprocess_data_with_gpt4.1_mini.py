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
OUTPUT_FILE = "finetuning_dataset_gpt4_1_mini_final.jsonl"
MODEL_NAME = "gpt-4.1-mini"
CHUNK_SIZE = 10
API_DELAY_SECONDS = 1

def generate_reason_with_gpt(transcript, label):
    if not API_KEY:
        raise ValueError("GMS_KEY가 .env 파일에 설정되지 않았습니다.")

    headers = {
        "Content-Type": "application/json",
        "Authorization": f"Bearer {API_KEY}"
    }
    
    label_text = "피싱" if label == 1 else "정상"
    
    raw_prompt = f"""
As an expert AI, your task is to generate a detailed, single-paragraph reason in Korean for the provided judgment. This reason is for fine-tuning a smaller AI, so it must be logical, clear, and context-rich.

### Guiding Principles:
1.  **Contextual Analysis**: Explain the *implication* of the words used.
2.  **Chain of Thought**: Briefly outline the logical flow.
3.  **Specify Tactics**: Use terms like "기관 사칭", "심리적 압박", "긴급성 조성", "정보 요구".
4.  **Contrastive Explanation (for 'Normal' cases)**: State what phishing elements are *absent*.
5.  **Format**: A single, well-written Korean paragraph (approximately 3-5 sentences, 150-250 characters).

### Critical Constraints:
- **DO NOT** use conversational language like "피셜", "~것 같다", "~인 듯하다".
- **DO NOT** add any preamble or commentary before the reason.
- **DO NOT** use bullet points or lists - write as a flowing paragraph.

---
### Example 1 (Phishing - Authority Impersonation):
- **Transcript**: "서울중앙지검입니다. 선생님 명의의 대포통장이 발견됐으니 조용한 곳으로 가서 전화 받으세요."
- **Generated Reason**: 검찰이라는 공신력 있는 기관을 사칭하여 피해자에게 심리적 압박을 가하고, '조용한 곳'으로 이동하라는 구체적인 지시를 통해 상황을 통제하려는 시도가 명백한 피싱의 특징과 일치합니다.

---
### Example 2 (Phishing - Urgency & Information Request):
- **Transcript**: "고객님, 카드 부정사용이 감지되어 즉시 확인이 필요합니다. 카드번호와 비밀번호를 말씀해주세요."
- **Generated Reason**: 긴급성을 조성하여 즉각적인 행동을 유도하고, 카드번호와 비밀번호 같은 민감한 개인정보를 직접 요구하는 전형적인 정보 탈취형 피싱 수법입니다.

---
### Example 3 (Normal - Customer Service):
- **Transcript**: "네 고객님, 주문하신 상품 배송 관련해서 연락드렸습니다. 내일 오후 3시쯤 방문 괜찮으신가요?"
- **Generated Reason**: 상품 배송 시간 조율을 목적으로 하는 일상적인 고객 서비스 대화이며, 금전을 요구하거나 불필요한 긴급성을 조성하는 등 피싱으로 의심할 만한 요소가 전혀 없습니다.

---
### Example 4 (Normal - General Inquiry):
- **Transcript**: "안녕하세요, 지난주에 신청하신 서비스 설치 일정을 조율하려고 연락드렸습니다. 언제가 편하신가요?"
- **Generated Reason**: 서비스 일정 조율을 위한 일반적인 업무 연락으로, 개인정보나 금전을 요구하지 않으며 기관 사칭이나 심리적 압박과 같은 피싱의 전형적 특징이 전혀 나타나지 않습니다.

---
### Your Task:
- **Transcript**: "{transcript}"
- **Judgment**: {label_text}
- **Generated Reason**: [Write your single-paragraph reason here in Korean, following all principles and constraints above]
"""

    payload = {
        "model": MODEL_NAME,
        "messages": [
            { "role": "system", "content": "Answer in Korean" },
            { "role": "user", "content": raw_prompt.strip() }
        ],
        "max_tokens": 4096,
        "temperature": 0.3
    }

    start_time = time.time()
    
    try:
        response = requests.post(API_URL, headers=headers, json=payload, timeout=90)
        response.raise_for_status()
        reason = response.json()["choices"][0]["message"]["content"].strip()
        elapsed_time = time.time() - start_time
        return reason, elapsed_time
    except Exception as e:
        elapsed_time = time.time() - start_time
        return f"오류 발생: {e}", elapsed_time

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

    total_start_time = time.time()
    total_api_time = 0

    for i, item in enumerate(total_data):
        transcript = item.get("transcript")
        label = item.get("label")

        if transcript is None or label is None:
            print(f"경고: {i+1}번째 항목 스킵 (필드 부족)")
            continue
            
        label_text = "피싱" if label == 1 else "정상"
        reason, api_time = generate_reason_with_gpt(transcript, label)
        total_api_time += api_time
        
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
            avg_time = total_api_time / (i + 1)
            remaining = total_count - (i + 1)
            eta_minutes = (remaining * avg_time) / 60
            print(f"✅ {i + 1}/{total_count}개 작업 완료 (평균: {avg_time:.2f}초/건, 예상 남은 시간: {eta_minutes:.1f}분)")
        
        time.sleep(API_DELAY_SECONDS)

    total_elapsed_time = time.time() - total_start_time

    try:
        with open(OUTPUT_FILE, 'w', encoding='utf-8') as f:
            for entry in augmented_data:
                f.write(json.dumps(entry, ensure_ascii=False) + '\n')
        print(f"\n🎉 모든 작업이 완료되었습니다! {len(augmented_data)}개의 데이터가 '{OUTPUT_FILE}' 파일에 성공적으로 저장되었습니다.")
    except IOError as e:
        print(f"\n오류: 결과를 '{OUTPUT_FILE}' 파일에 저장하는 데 실패했습니다: {e}")

    print(f"\n📊 최종 통계:")
    print(f"  - 총 API 호출 시간: {total_api_time:.2f}초 ({total_api_time/60:.1f}분)")
    print(f"  - 평균 API 호출 시간: {total_api_time/total_count:.2f}초")
    print(f"  - 전체 실행 시간: {total_elapsed_time:.2f}초 ({total_elapsed_time/60:.1f}분)")
    print(f"  - 성공률: {len(augmented_data)}/{total_count} ({len(augmented_data)/total_count*100:.1f}%)")

if __name__ == "__main__":
    main()
