import onnxruntime as ort
from transformers import AutoTokenizer, AutoConfig
import numpy as np
import time

# 전역 변수로 tokenizer 선언
tokenizer = None

# 개선된 채팅 기반 프롬프트 템플릿
def build_chat_prompt(phishing_text):
    chat = [
        {
            "role": "system",
            "content": (
                "당신은 피싱과 정상 메시지를 정확하게 분류하는 AI 전문가입니다. "
                "아래 특징과 예시를 참고하여, 피싱의 특징이 명확할 때만 '피싱'으로 판단하고, 그렇지 않으면 '정상'으로 분류하세요.\n\n"
                "### 피싱 메시지 특징:\n"
                "- 기관 사칭 (검찰, 경찰, 은행, 국세청 등)\n"
                "- 심리적 압박 (계좌 정지, 해킹, 미납, 법적 조치 등)\n"
                "- 개인정보/금융정보 요구 또는 출처 불분명한 링크/앱 설치 유도\n\n"
                "### 정상 메시지 특징:\n"
                "- 일상적인 알림 (택배, 예약, 공지 등)\n"
                "- 금전 또는 민감한 개인정보를 직접적으로 요구하지 않음\n\n"
                "### 예시:\n"
                "- 입력: '[긴급] 경찰청입니다. 개인정보 유출 사고가 발생했으니 즉시 여기를 클릭해 확인하세요.' -> 출력: 피싱 확률: 95%. 경찰청을 사칭하고 심리적 압박을 가하며 출처 불명의 링크 클릭을 유도하고 있습니다.\n"
                "- 입력: '주문하신 택배가 오늘 오후 3시~5시 사이에 방문 예정입니다.' -> 출력: 피싱 확률: 5%. 일상적인 택배 배송 알림으로, 금전이나 개인정보를 요구하지 않아 정상 메시지입니다.\n\n"
                "이제 주어진 문장을 분석하고 '피싱 확률: [0-100]%' 형식으로 답변하세요."
            )
        },
        {
            "role": "user",
            "content": phishing_text
        }
    ]
    # Hugging Face의 공식 채팅 템플릿 적용
    prompt = tokenizer.apply_chat_template(chat, tokenize=False, add_generation_prompt=True)
    return prompt

def detect_phishing_onnx(session, config, input_text, max_new_tokens=100, repetition_penalty=1.2):
    prompt = build_chat_prompt(input_text)
    inputs = tokenizer(prompt, return_tensors="np")

    input_ids = inputs["input_ids"].astype(np.int64)
    attention_mask = inputs["attention_mask"].astype(np.int64)
    
    num_layers = config.num_hidden_layers
    
    past_key_values = None
    
    total_generated_ids = input_ids.copy()
    
    start_time = time.time()

    for step in range(max_new_tokens):
        current_input_ids = total_generated_ids if step == 0 else next_token_id
        
        if step == 0:
            position_ids = np.arange(current_input_ids.shape[1], dtype=np.int64).reshape(1, -1)
        else:
            previous_seq_len = total_generated_ids.shape[1] - 1
            position_ids = np.array([[previous_seq_len]], dtype=np.int64)

        onnx_inputs = {
            "input_ids": current_input_ids,
            "attention_mask": attention_mask,
            "position_ids": position_ids,
        }
        
        if past_key_values is None:
            batch_size = current_input_ids.shape[0]
            num_key_value_heads = config.num_key_value_heads
            head_dim = config.head_dim
            for i in range(num_layers):
                 onnx_inputs[f'past_key_values.{i}.key'] = np.zeros((batch_size, num_key_value_heads, 0, head_dim), dtype=np.float32)
                 onnx_inputs[f'past_key_values.{i}.value'] = np.zeros((batch_size, num_key_value_heads, 0, head_dim), dtype=np.float32)
        else:
            for i, (key, value) in enumerate(zip(past_key_values[::2], past_key_values[1::2])):
                onnx_inputs[f'past_key_values.{i}.key'] = key
                onnx_inputs[f'past_key_values.{i}.value'] = value

        outputs = session.run(None, onnx_inputs)
        logits = outputs[0]
        
        next_token_logits = logits[:, -1, :]

        # --- Repetition Penalty 적용 ---
        if step > 0:
            for token_id in np.unique(total_generated_ids):
                # 생성된 토큰에 페널티 적용
                if next_token_logits[0, token_id] > 0:
                    next_token_logits[0, token_id] /= repetition_penalty
                else:
                    next_token_logits[0, token_id] *= repetition_penalty

        next_token_id = np.argmax(next_token_logits, axis=-1).reshape(-1, 1)

        total_generated_ids = np.concatenate([total_generated_ids, next_token_id], axis=1)
        
        attention_mask = np.concatenate([attention_mask, np.ones((attention_mask.shape[0], 1), dtype=np.int64)], axis=1)
        
        past_key_values = outputs[1:]

        if tokenizer.eos_token_id is not None and next_token_id[0, 0] == tokenizer.eos_token_id:
            break

    end_time = time.time()
    
    full_text = tokenizer.batch_decode(total_generated_ids, skip_special_tokens=True)[0]
    
    # 생성된 답변만 추출
    result_text = full_text.split("assistant")[-1].strip()

    print(f"[{input_text}] ->\n✅ 모델 결과: {result_text} (소요 시간: {end_time - start_time:.2f}초)\n")
    return result_text

def main():
    onnx_model_path = "./HyperCLOVAX-SEED-onnx/model.onnx"
    print(f"--- ONNX 모델 로드 시도: {onnx_model_path} ---")

    session = ort.InferenceSession(onnx_model_path)

    global tokenizer
    model_name = "naver-hyperclovax/HyperCLOVAX-SEED-Text-Instruct-0.5B"
    tokenizer = AutoTokenizer.from_pretrained(model_name)
    config = AutoConfig.from_pretrained(model_name)
    
    # (이전과 동일한 테스트 케이스 리스트)
    test_cases = [
        # 피싱 30개
        "고객님, 신한은행입니다. 계좌에서 이상 거래 감지. 본인 확인이 필요합니다.", "서울중앙지검입니다. 대포통장이 적발되었습니다. 앱을 설치하세요.",
        "[긴급] 카카오페이 비정상 거래 감지. 본인 확인 링크를 클릭하세요.", "경찰청입니다. 개인정보가 유출되었습니다. 여기를 누르세요.",
        "국세청: 환급금 2,000,000원이 준비되었습니다. 확인하세요.", "금융감독원: 비밀번호 변경이 필요합니다.",
        "은행 보안 점검: 계좌 잠금 해제에 본인 인증이 필요합니다.", "[긴급] 신용카드가 도용되었습니다. 즉시 확인하세요.",
        "아마존: 결제 실패. 결제 정보를 업데이트하세요.", "삼성전자: 품질 이상으로 제품 회수 중. 정보를 입력하세요.",
        "[긴급공지] 계정이 해킹되었습니다. 비밀번호를 변경하세요.", "우체국: 소포 배송 실패. 개인정보 재입력이 필요합니다.",
        "KT: 요금이 미납되었습니다. 지금 납부하세요.", "카드사: 비정상 거래 감지. 카드 재발급을 위해 개인정보 확인이 필요합니다.",
        "[경고] 시스템에 바이러스가 감지되었습니다. 클릭하세요.", "대출 연체로 법적 조치 예정입니다. 즉시 연락 바랍니다.",
        "경찰입니다. 조사 중이니 당사로 즉시 연락 바랍니다.", "보안 시스템 이상, 즉시 비밀번호를 변경하세요.",
        "정부 지원금 신청이 마감 임박했습니다. 지금 클릭하세요.", "신규 채용관련 개인정보 입력 요청 메일입니다.",
        "휴대폰 요금이 미납되어 서비스가 중지될 예정입니다.", "긴급 출석 통보서가 발송되었습니다. 확인이 필요합니다.",
        "보험금 청구를 위해 신분증 사진을 보내주세요.", "채무 불이행으로 계좌가 동결될 예정입니다.",
        "금융 사기 피해 신고를 위해 연락 바랍니다.", "건강 보험료 미납으로 서비스 중단 경고.",
        "카카오톡 계정이 정지되었습니다. 본인 인증 후 복구하세요.", "개인정보 유출 사고가 발생했습니다. 확인 요청드립니다.",
        "해외 결제 승인 거부, 계좌 확인 필요.", "긴급: 스마트폰 해킹 의심, 즉시 조치가 필요합니다.",
        # 정상 30개
        "주문하신 택배가 금일 오후 3~5시에 방문 예정입니다.", "배송이 배송 중입니다. 추적 번호: 1234567890",
        "예약하신 병원 진료는 내일 오전 10시입니다.", "카페입니다. 오늘 신메뉴가 출시되었습니다.",
        "뉴스레터: 이번 주 추천 글 모음입니다.", "영화표 예약이 완료되었습니다. 예매번호: 8765432",
        "친구 김철수님이 메시지를 보냈습니다.", "이달의 전기요금은 45,000원입니다.", "설문조사에 응해주셔서 감사합니다.",
        "오늘 날씨: 맑음, 최고기온 25도입니다.", "주문번호 #12345의 반품이 처리되었습니다.", "회의 일정: 내일 오전 2시 → 오후 3시로 변경됨.",
        "학원 수강료 납입 영수증입니다.", "신용카드 포인트 적립: 10,000원 적립됨.", "도서관 연체료: 반납 기한이 내일입니다.",
        "휴대폰 요금이 정상적으로 청구되었습니다.", "친구 결혼식 초대장입니다. 참석 부탁드립니다.", "회사 내부 공지: 월례 회의 안내입니다.",
        "동창 모임 날짜가 확정되었습니다.", "주식 거래 내역이 정상적으로 처리되었습니다.", "학교에서 보내는 긴급 알림입니다.",
        "주간 날씨 예보: 비 없이 맑은 날씨 지속.", "건강검진 결과가 나왔습니다. 이상 없습니다.", "구독하신 잡지 최신호가 발송되었습니다.",
        "택시 예약이 완료되었습니다.", "자동차 보험 갱신 안내문입니다.", "정기 기부 내역 확인서입니다.", "은행 거래 내역서입니다.",
        "이벤트 당첨 축하 메시지입니다.", "온라인 강의 출석 체크 완료되었습니다."
    ]

    for i, text in enumerate(test_cases):
        print(f"--- 테스트 {i+1}/{len(test_cases)} ---")
        detect_phishing_onnx(session, config, text, max_new_tokens=100)

if __name__ == "__main__":
    main()
