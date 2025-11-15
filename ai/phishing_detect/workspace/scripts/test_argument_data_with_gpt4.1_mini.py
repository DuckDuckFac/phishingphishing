import os
import requests
import json
from dotenv import load_dotenv
import re
import redis
import tiktoken # 토큰 수 계산을 위한 라이브러리

# .env 파일에서 환경 변수 로드
load_dotenv()

# --- 설정값 ---
API_URL = "https://gms.ssafy.io/gmsapi/api.openai.com/v1/chat/completions"
API_KEY = os.getenv("GMS_KEY")
MODEL_NAME = "gpt-4.1-mini"
# <<<<<<< 변경점: 지정된 길이별로 테스트
TARGET_LENGTHS = [200, 400, 500, 600, 800]

# --- Redis 설정 ---
REDIS_HOST = "localhost"
REDIS_PORT = 6379
REDIS_KEY = "generated_conversations"
MAX_HISTORY = 20

# --- 컨텍스트 윈도우 관리 설정 ---
CONTEXT_WINDOW_LIMIT = 4096 

# --- 초기화 ---
# Redis 클라이언트 초기화
try:
    redis_client = redis.Redis(host=REDIS_HOST, port=REDIS_PORT, db=0, decode_responses=True)
    redis_client.ping()
    print("✓ Redis 연결 성공!")
except redis.exceptions.ConnectionError as e:
    print(f"✗ Redis 연결 실패: {e}\nRedis 서버가 실행 중인지 확인해주세요.")
    exit()

# Tiktoken 인코더 초기화
tokenizer = tiktoken.get_encoding("cl100k_base")

# --- 프롬프트 정의 (길이 부분을 변수로 처리) ---

# <<<<<<< 변경점: 길이를 지정할 수 있도록 프롬프트를 템플릿으로 변경
PROMPT_TEMPLATE_FOR_INPUT_GENERATION = """
### 지시사항
두 사람 사이의 '정상 통화' 대화 내용을 **약 {length}자**로 생성해줘.
매번 새롭고 창의적인 대화가 되도록, 이전에 생성한 내용과 다른 주제와 표현을 사용해줘.

### 대화 형식
- 'A:', 'B:'와 같이 화자를 명시적으로 구분하지 마.
- 마치 통화 내용을 그대로 녹음해서 옮겨 적은 것처럼, 대화 내용만 이어서 자연스럽게 작성해줘.
- 피싱(사기)과 관련된 어떠한 요소도 포함해서는 안 돼.

### 주제 예시 (아래 목록에서 자유롭게 선택하거나 여러 주제를 결합)
- **일반적인 일상 대화:** 주말 계획, 퇴근 후 활동, 최근의 소소한 에피소드, 건강 상태, 날씨, 취미, 반려동물
- **정보 교환:** 맛집/카페 후기, 영화/드라마/책 추천, 쇼핑 정보(최근 산 물건, 위시리스트), 여행 계획 공유
- **업무 및 안내 (목적이 명확한 대화):**
  - **금융:** 예적금 상품 문의, 카드 발급 조건 문의, 대출 이자율 확인
  - **고객센터:** 배송 현황 조회, 제품 AS 접수, 서비스 환불/교환 요청, 예약 변경/취소
  - **교육:** 학원 수강 문의, 수업 시간 변경 안내, 보강 일정 조율
  - **병원/부동산:** 진료 예약 확인, 검사 결과 문의, 월세 매물 문의

### 출력 규칙
- 다른 어떤 설명도 없이, 순수한 대화 내용만 바로 출력해줘.
"""
INSTRUCTION_TEXT = "다음 통화 내용을 분석하고 피싱 여부를 판정하세요."
PROMPT_FOR_OUTPUT_GENERATION_SYSTEM = """
당신은 보이스피싱 탐지 전문가입니다.
주어진 통화 내용(Input)이 왜 '정상' 통화인지 분석하고, 반드시 아래 형식에 맞춰 답변해주세요.

판정: 정상
이유: (분석 내용)
"""

def call_llm_api(messages, temperature=0.7):
    """LLM API 호출 함수"""
    if not API_KEY:
        raise ValueError("GMS_KEY 환경 변수를 찾을 수 없습니다. .env 파일을 확인해주세요.")
    headers = {"Content-Type": "application/json", "Authorization": f"Bearer {API_KEY}"}
    data = {"model": MODEL_NAME, "messages": messages, "max_tokens": 4096, "temperature": temperature}
    try:
        response = requests.post(API_URL, headers=headers, json=data, timeout=90) # 타임아웃 증가
        response.raise_for_status()
        return response.json()['choices'][0]['message']['content']
    except requests.exceptions.RequestException as e:
        print(f"API 호출 중 오류 발생: {e}")
        return None

def main():
    """지정된 글자 수별로 데이터 생성 및 분석 작업을 1회씩 수행합니다."""
    # <<<<<<< 변경점: 지정된 길이 목록을 순회하며 테스트
    for length in TARGET_LENGTHS:
        print(f"\n{'='*30} 목표 길이: {length}자 테스트 시작 {'='*30}")

        # --- Redis 연동 및 컨텍스트 관리 로직 ---
        previous_conversations = redis_client.lrange(REDIS_KEY, 0, MAX_HISTORY - 1)
        history_context_string = ""
        if previous_conversations:
            # (이전 코드와 동일한 컨텍스트 관리 로직)
            history_header = "\n\n### 참고: 이전에 생성된 대화 내용 (이 내용과 중복되지 않게 생성해줘)\n"
            base_prompt = PROMPT_TEMPLATE_FOR_INPUT_GENERATION.format(length=length)
            base_prompt_tokens = len(tokenizer.encode(base_prompt + history_header))
            remaining_tokens = CONTEXT_WINDOW_LIMIT - base_prompt_tokens
            temp_history, current_history_tokens = [], 0
            for conv in previous_conversations:
                conv_tokens = len(tokenizer.encode(conv))
                if current_history_tokens + conv_tokens < remaining_tokens:
                    temp_history.append(conv)
                    current_history_tokens += conv_tokens
                else:
                    break
            history_context_string = history_header + "\n---\n".join(temp_history)
        
        # <<<<<<< 변경점: 현재 목표 길이를 프롬프트에 적용
        final_user_prompt = PROMPT_TEMPLATE_FOR_INPUT_GENERATION.format(length=length) + history_context_string

        # --- 1단계: Input 생성 ---
        print("\n[1단계] '정상 통화' 대화 내용(Input)을 생성합니다...")
        input_messages = [
            {"role": "system", "content": "Answer in Korean"},
            {"role": "user", "content": final_user_prompt}
        ]
        generated_input = call_llm_api(input_messages, temperature=0.85) # 다양성을 위해 온도 약간 더 높임

        if not generated_input:
            print("[1단계] Input 생성 실패. 다음 테스트로 넘어갑니다.")
            continue

        # --- 2단계: 후처리 및 Redis 저장 ---
        cleaned_input = re.sub(r'[!,.?\n]', '', generated_input).strip()
        redis_client.lpush(REDIS_KEY, cleaned_input)
        redis_client.ltrim(REDIS_KEY, 0, MAX_HISTORY - 1)
        
        print(f"\n--- 후처리된 Input (실제 길이: {len(cleaned_input)}자) ---")
        print(cleaned_input)
        print("---------------------------------")

        # --- 3단계: Output 생성 ---
        print("\n[3단계] 후처리된 Input을 분석하여 Output을 생성합니다...")
        output_messages = [
            {"role": "system", "content": PROMPT_FOR_OUTPUT_GENERATION_SYSTEM},
            {"role": "user", "content": cleaned_input}
        ]
        generated_output = call_llm_api(output_messages)

        if not generated_output:
            print("[3단계] Output 생성 실패.")
            continue
            
        print("\n--- 생성된 Output ---")
        print(generated_output)
        print("---------------------")

        # --- 4단계: 최종 JSON 조립 및 출력 ---
        final_json_object = {
            "instruction": INSTRUCTION_TEXT,
            "input": cleaned_input,
            "output": generated_output
        }
        print("\n[최종 결과] 생성된 JSON 데이터:")
        print(json.dumps(final_json_object, ensure_ascii=False, indent=2))
        print(f"{'='*30} 목표 길이: {length}자 테스트 종료 {'='*30}\n")

if __name__ == "__main__":
    main()
