from transformers import AutoTokenizer
import onnxruntime as ort
import numpy as np
import json
import time
import psutil
import os

# 1단계 모델 로드
nb_session = ort.InferenceSession(r'C:\Users\SSAFY\Desktop\project\S13P31B104\ai\phishing_detect\models\model_tfidf_nb_kanana_11_04\models\1stage\nb_classifier.onnx')
tfidf_session = ort.InferenceSession(r'C:\Users\SSAFY\Desktop\project\S13P31B104\ai\phishing_detect\models\model_tfidf_nb_kanana_11_04\models\1stage\tfidf_vectorizer.onnx')

with open(r'C:\Users\SSAFY\Desktop\project\S13P31B104\ai\phishing_detect\models\model_tfidf_nb_kanana_11_04\models\1stage\vocabulary.json', 'r', encoding='utf-8') as f:
    vocabulary = json.load(f)

feature_names = sorted(vocabulary, key=vocabulary.get)  # index 순 단어 리스트

# gemma3 모델 로드 및 토크나이저
gemma_session = ort.InferenceSession(r'C:\Users\SSAFY\Desktop\project\S13P31B104\ai\phishing_detect\scripts\gemma-3-1b-onnx\onnx\model.onnx')
tokenizer = AutoTokenizer.from_pretrained("onnx-community/gemma-3-1b-it-ONNX")

def classify_nb(text):
    # TF-IDF 벡터화
    ort_inputs_tfidf = {"string_input": [[text]]}
    tfidf_result = tfidf_session.run(None, ort_inputs_tfidf)[0]  # shape (1, feature_dim)

    # NB 분류 확률
    ort_inputs_nb = {"float_input": tfidf_result.astype(np.float32)}
    pred_proba = nb_session.run(None, ort_inputs_nb)[0][0]
    confidence = float(pred_proba)

    # 위험 단어 추출: 입력 텍스트 단어와 벡터화 단어 교집합에서 TF-IDF 값 top3 선정
    input_words = set(text.split())
    # TF-IDF 값
    tfidf_values = tfidf_result[0]
    # 단어별 TF-IDF값 필터링 (입력된 단어중 vocab에 존재하는 것만)
    candidate_words = [(feature_names[idx], tfidf_values[idx]) for idx in range(len(feature_names)) if feature_names[idx] in input_words]
    # 중요도 내림차순 정렬 및 상위 3개 추출
    top3_words = [w for w, v in sorted(candidate_words, key=lambda x: x[1], reverse=True)[:3]]

    # 판정 (confidence 0.5 기준)
    pred_label = "피싱" if confidence >= 0.5 else "정상"
    return pred_label, confidence, top3_words

def create_prompt(text, pred_label, confidence, top3_words):
    aug_text = f"{text} [1단계 판정: {pred_label}] [신뢰도: {confidence:.2f}] [위험 단어: {', '.join(top3_words)}]"
    prompt = f"""보이스 피싱 분류 (피싱/정상):
- 피싱: 사칭, 개인정보 요구, 긴급성 강조
- 정상: 일상 메시지, 피싱 특징 없음

예: "[Web발신] 해외결제 875,000원. 본인 아닐 시 문의" → 피싱
예: "택배 금일 오후 3~5시 방문" → 정상

입력: "{aug_text}"
분류:"""
    return prompt


# 테스트 케이스 (피싱 30개 + 정상 30개)
test_cases = [
    # 피싱 30개
    "고객님, 신한은행입니다. 계좌에서 이상 거래 감지. 본인 확인이 필요합니다.",
    "서울중앙지검입니다. 대포통장이 적발되었습니다. 앱을 설치하세요.",
    "[긴급] 카카오페이 비정상 거래 감지. 본인 확인 링크를 클릭하세요.",
    "경찰청입니다. 개인정보가 유출되었습니다. 여기를 누르세요.",
    "국세청: 환급금 2,000,000원이 준비되었습니다. 확인하세요.",
    "금융감독원: 비밀번호 변경이 필요합니다.",
    "은행 보안 점검: 계좌 잠금 해제에 본인 인증이 필요합니다.",
    "[긴급] 신용카드가 도용되었습니다. 즉시 확인하세요.",
    "아마존: 결제 실패. 결제 정보를 업데이트하세요.",
    "삼성전자: 품질 이상으로 제품 회수 중. 정보를 입력하세요.",
    "[긴급공지] 계정이 해킹되었습니다. 비밀번호를 변경하세요.",
    "우체국: 소포 배송 실패. 개인정보 재입력이 필요합니다.",
    "KT: 요금이 미납되었습니다. 지금 납부하세요.",
    "카드사: 비정상 거래 감지. 카드 재발급을 위해 개인정보 확인이 필요합니다.",
    "[경고] 시스템에 바이러스가 감지되었습니다. 클릭하세요.",
    "대출 연체로 법적 조치 예정입니다. 즉시 연락 바랍니다.",
    "경찰입니다. 조사 중이니 당사로 즉시 연락 바랍니다.",
    "보안 시스템 이상, 즉시 비밀번호를 변경하세요.",
    "정부 지원금 신청이 마감 임박했습니다. 지금 클릭하세요.",
    "신규 채용관련 개인정보 입력 요청 메일입니다.",
    "휴대폰 요금이 미납되어 서비스가 중지될 예정입니다.",
    "긴급 출석 통보서가 발송되었습니다. 확인이 필요합니다.",
    "보험금 청구를 위해 신분증 사진을 보내주세요.",
    "채무 불이행으로 계좌가 동결될 예정입니다.",
    "금융 사기 피해 신고를 위해 연락 바랍니다.",
    "건강 보험료 미납으로 서비스 중단 경고.",
    "카카오톡 계정이 정지되었습니다. 본인 인증 후 복구하세요.",
    "개인정보 유출 사고가 발생했습니다. 확인 요청드립니다.",
    "해외 결제 승인 거부, 계좌 확인 필요.",
    "긴급: 스마트폰 해킹 의심, 즉시 조치가 필요합니다.",

    # 정상 30개
    "주문하신 택배가 금일 오후 3~5시에 방문 예정입니다.",
    "배송이 배송 중입니다. 추적 번호: 1234567890",
    "예약하신 병원 진료는 내일 오전 10시입니다.",
    "카페입니다. 오늘 신메뉴가 출시되었습니다.",
    "뉴스레터: 이번 주 추천 글 모음입니다.",
    "영화표 예약이 완료되었습니다. 예매번호: 8765432",
    "친구 김철수님이 메시지를 보냈습니다.",
    "이달의 전기요금은 45,000원입니다.",
    "설문조사에 응해주셔서 감사합니다.",
    "오늘 날씨: 맑음, 최고기온 25도입니다.",
    "주문번호 #12345의 반품이 처리되었습니다.",
    "회의 일정: 내일 오전 2시 → 오후 3시로 변경됨.",
    "학원 수강료 납입 영수증입니다.",
    "신용카드 포인트 적립: 10,000원 적립됨.",
    "도서관 연체료: 반납 기한이 내일입니다.",
    "휴대폰 요금이 정상적으로 청구되었습니다.",
    "친구 결혼식 초대장입니다. 참석 부탁드립니다.",
    "회사 내부 공지: 월례 회의 안내입니다.",
    "동창 모임 날짜가 확정되었습니다.",
    "주식 거래 내역이 정상적으로 처리되었습니다.",
    "학교에서 보내는 긴급 알림입니다.",
    "주간 날씨 예보: 비 없이 맑은 날씨 지속.",
    "건강검진 결과가 나왔습니다. 이상 없습니다.",
    "구독하신 잡지 최신호가 발송되었습니다.",
    "택시 예약이 완료되었습니다.",
    "자동차 보험 갱신 안내문입니다.",
    "정기 기부 내역 확인서입니다.",
    "은행 거래 내역서입니다.",
    "이벤트 당첨 축하 메시지입니다.",
    "온라인 강의 출석 체크 완료되었습니다."
]

def infer_gemma3(prompt):
    inputs = tokenizer(prompt, return_tensors="np", padding=True, max_length=256, truncation=True)
    input_ids = inputs["input_ids"].astype("int64")
    position_ids = np.arange(input_ids.shape[1], dtype=np.int64)[None, :]

    past_key_values = {
        f"past_key_values.{i}.{kv}": np.zeros((1, 1, 0, 256), dtype=np.float32)
        for i in range(26)
        for kv in ("key", "value")
    }

    generated_tokens = []
    for _ in range(2):
        ort_inputs = {"input_ids": input_ids, "position_ids": position_ids, **past_key_values}
        outputs = gemma_session.run(None, ort_inputs)
        logits = outputs[0]
        next_token_logits = logits[0, -1, :]
        next_token_id = np.argmax(next_token_logits)
        generated_tokens.append(next_token_id)

        input_ids = np.concatenate([input_ids, [[next_token_id]]], axis=-1)
        position_ids = np.concatenate([position_ids, [[position_ids[0, -1] + 1]]], axis=-1)

    result = tokenizer.decode(generated_tokens, skip_special_tokens=True)
    if "피싱" in result:
        return "피싱"
    elif "정상" in result:
        return "정상"
    else:
        return "알수없음"

correct = 0
results = []
start_total = time.time()

for idx, text in enumerate(test_cases, 1):
    start_time = time.time()
    process = psutil.Process(os.getpid())
    start_memory = process.memory_info().rss / (1024 ** 2)

    pred_label, confidence, top3_words = classify_nb(text)
    prompt = create_prompt(text, pred_label, confidence, top3_words)
    result = infer_gemma3(prompt)

    end_time = time.time()
    end_memory = process.memory_info().rss / (1024 ** 2)

    inference_time = end_time - start_time
    memory_used = end_memory - start_memory

    expected = "피싱" if idx <= 30 else "정상"
    is_correct = (result == expected)
    if is_correct:
        correct += 1

    results.append({
        "idx": idx, "text": text, "expected": expected, "result": result,
        "correct": is_correct, "time": inference_time, "memory": memory_used,
        "pred_label": pred_label, "confidence": confidence, "top3_words": top3_words
    })

    status = "✅" if is_correct else "❌"
    print(f"[{idx:2d}] {status} {result:3s} (예상: {expected:3s}) | 시간: {inference_time:.2f}초 | 판정: {pred_label} | 신뢰도: {confidence:.2f} | 위험단어: {top3_words}")

end_total = time.time()

accuracy = (correct / len(test_cases)) * 100
avg_time = sum(r["time"] for r in results) / len(results)
avg_memory = sum(r["memory"] for r in results) / len(results)

print("\n" + "=" * 60)
print("통합 테스트 결과 요약")
print("=" * 60)
print(f"✅ 정확도: {correct}/{len(test_cases)} ({accuracy:.1f}%)")
print(f"⏱️ 평균 추론 시간: {avg_time:.2f}초")
print(f"💾 평균 메모리 사용: {avg_memory:.2f}MB")
print(f"📊 총 소요 시간: {end_total - start_total:.2f}초")
print("=" * 60)
