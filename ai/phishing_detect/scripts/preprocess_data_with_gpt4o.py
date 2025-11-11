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
OUTPUT_FILE = "output_with_reasons.jsonl"  # 파인튜닝에 적합한 .jsonl 형식으로 저장
MODEL_NAME = "gpt-4o"
CHUNK_SIZE = 10

# --- 시스템 프롬프트 정의 ---
SYSTEM_PROMPT = """
당신은 주어진 통화 내용과 판정 결과를 바탕으로, 왜 그런 판정을 내렸는지 논리적인 '이유'를 한 문장으로 생성하는 AI 전문가입니다.

### 규칙:
- 반드시 한 문장으로, 간결하고 명확하게 작성하세요.
- 피싱인 경우: 어떤 피싱 특징(기관 사칭, 긴급성, 정보 요구, 주변 경계 등) 때문에 피싱인지 명시하세요.
- 정상인 경우: 왜 정상인지(일상적 대화, 정보 요구 없음 등)를 명시하세요.

### 예시 1:
- 통화 내용: "서울중앙지검입니다. 선생님 명의의 대포통장이 발견됐으니 조용한 곳으로 가서 전화 받으세요."
- 판정: 피싱
- 생성할 이유: 검찰을 사칭하고 '조용한 곳'으로 이동을 요구하며 심리적 압박을 가하는 전형적인 피싱 수법입니다.

### 예시 2:
- 통화 내용: "네 고객님, 주문하신 상품 배송 관련해서 연락드렸습니다. 내일 오후 3시쯤 방문 괜찮으신가요?"
- 판정: 정상
- 생성할 이유: 일상적인 배송 시간 조율을 위한 대화이며 금전이나 개인정보를 요구하지 않습니다.
"""

def generate_reason_with_gpt(transcript, label):
    """
    GPT-4o API를 호출하여 이유를 생성합니다.
    """
    if not API_KEY:
        raise ValueError("GMS_KEY가 .env 파일에 설정되지 않았습니다.")

    headers = {
        "Content-Type": "application/json",
        "Authorization": f"Bearer {API_KEY}"
    }
    
    # 레이블을 텍스트로 변환 (1: 피싱, 0: 정상)
    label_text = "피싱" if label == 1 else "정상"
    
    user_content = f"### 통화 내용:\n{transcript[:1500]}\n\n### 판정:\n{label_text}\n\n### 이유:"

    payload = {
        "model": MODEL_NAME,
        "messages": [
            { "role": "system", "content": SYSTEM_PROMPT },
            { "role": "user", "content": user_content }
        ],
        "max_tokens": 150,
        "temperature": 0.5,
    }

    try:
        response = requests.post(API_URL, headers=headers, json=payload, timeout=45)
        response.raise_for_status()
        response_json = response.json()
        reason = response_json["choices"][0]["message"]["content"].strip()
        return reason
    except requests.exceptions.RequestException as e:
        print(f"API 호출 오류: {e}")
        return "오류: 이유 생성 실패"
    except (KeyError, IndexError) as e:
        print(f"API 응답 파싱 오류: {e}\n전체 응답: {response.text}")
        return "오류: 응답 파싱 실패"

def main():
    """
    메인 실행 함수
    """
    try:
        with open(INPUT_FILE, 'r', encoding='utf-8') as f:
            data = json.load(f)
    except FileNotFoundError:
        print(f"오류: '{INPUT_FILE}'을 찾을 수 없습니다. 경로를 다시 확인해주세요.")
        return
    except json.JSONDecodeError:
        print(f"오류: '{INPUT_FILE}'이 올바른 JSON 형식이 아닙니다.")
        return

    augmented_data = []
    total_count = len(data)
    
    print(f"총 {total_count}개의 데이터에 대한 이유 생성을 시작합니다...")
    print(f"모델: {MODEL_NAME}, 작업 단위: {CHUNK_SIZE}개\n")

    for i, item in enumerate(data):
        # <<<--- [수정됨] 키 이름을 'transcript'와 'label'로 변경
        transcript = item.get("transcript")
        label = item.get("label")

        if transcript is None or label is None:
            print(f"경고: {i+1}번째 항목에 'transcript' 또는 'label' 필드가 없습니다. 건너뜁니다.")
            continue
            
        label_text = "피싱" if label == 1 else "정상"

        # GPT-4o를 통해 이유 생성
        reason = generate_reason_with_gpt(transcript, label)
        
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
            time.sleep(1)

    # 최종 결과를 JSON Lines 파일로 저장
    try:
        with open(OUTPUT_FILE, 'w', encoding='utf-8') as f:
            for entry in augmented_data:
                f.write(json.dumps(entry, ensure_ascii=False) + '\n')
        print(f"\n🎉 모든 작업이 완료되었습니다! 결과가 '{OUTPUT_FILE}' 파일에 저장되었습니다.")
    except IOError as e:
        print(f"\n오류: 결과를 '{OUTPUT_FILE}' 파일에 저장하는 데 실패했습니다: {e}")

if __name__ == "__main__":
    main()
