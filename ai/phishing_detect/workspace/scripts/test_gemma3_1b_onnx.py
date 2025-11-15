from transformers import AutoTokenizer
import onnxruntime as ort
import numpy as np
import psutil
import os
import time

# ONNX 모델 로드
session = ort.InferenceSession(r'C:\Users\SSAFY\Desktop\project\S13P31B104\ai\phishing_detect\scripts\gemma-3-1b-onnx\onnx\model.onnx')
tokenizer = AutoTokenizer.from_pretrained("onnx-community/gemma-3-1b-it-ONNX")

# 정상/피싱만 구분하는 프롬프트
PROMPT_TEMPLATE = """보이스 피싱 분류 (피싱/정상):
- 피싱: 사칭, 개인정보 요구, 긴급성 강조
- 정상: 일상 메시지, 피싱 특징 없음

예: "[Web발신] 해외결제 875,000원. 본인 아닐 시 문의" → 피싱
예: "택배 금일 오후 3~5시 방문" → 정상

입력: "{input_text}"
분류:"""

# 30개 테스트 케이스
test_cases = [
    # 피싱 (15개)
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
    
    # 정상 (15개)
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
]

# 성능 통계
results = []
correct = 0
start_total = time.time()

for idx, input_text in enumerate(test_cases, 1):
    # 프롬프트 생성
    prompt = PROMPT_TEMPLATE.format(input_text=input_text)
    
    # 입력 준비
    inputs = tokenizer(prompt, return_tensors="np", padding=True, max_length=256, truncation=True)
    input_ids = inputs["input_ids"].astype("int64")
    position_ids = np.arange(input_ids.shape[1], dtype=np.int64)[None, :]
    
    # 26개 레이어 past_key_values 생성
    past_key_values = {
        f"past_key_values.{i}.{kv}": np.zeros((1, 1, 0, 256), dtype=np.float32)
        for i in range(26)
        for kv in ("key", "value")
    }
    
    # 시작
    start_time = time.time()
    process = psutil.Process(os.getpid())
    start_memory = process.memory_info().rss / (1024 ** 2)
    
    # 반복 추론 (2개 토큰만 생성)
    generated_tokens = []
    for i in range(2):
        ort_inputs = {
            "input_ids": input_ids,
            "position_ids": position_ids,
            **past_key_values
        }
        outputs = session.run(None, ort_inputs)
        logits = outputs[0]
        next_token_logits = logits[0, -1, :]
        next_token_id = np.argmax(next_token_logits)
        generated_tokens.append(next_token_id)
        
        input_ids = np.concatenate([input_ids, [[next_token_id]]], axis=-1)
        position_ids = np.concatenate([position_ids, [[position_ids[0, -1] + 1]]], axis=-1)
    
    # 결과
    result = tokenizer.decode(generated_tokens, skip_special_tokens=True)
    # 결과 후처리
    if "피싱" in result:
        result = "피싱"
    elif "정상" in result:
        result = "정상"
    else:
        result = "알수없음"
    
    end_time = time.time()
    end_memory = process.memory_info().rss / (1024 ** 2)
    
    inference_time = end_time - start_time
    memory_used = end_memory - start_memory
    
    # 정확도 확인
    is_correct = result == "피싱" if idx <= 15 else result == "정상"
    if is_correct:
        correct += 1
    
    results.append({
        "idx": idx,
        "input": input_text[:50] + "...",
        "expected": "피싱" if idx <= 15 else "정상",
        "result": result,
        "correct": is_correct,
        "time": inference_time,
        "memory": memory_used
    })
    
    # 진행상황 출력
    status = "✅" if is_correct else "❌"
    print(f"[{idx:2d}] {status} {result:3s} (예상: {'피싱' if idx <= 15 else '정상':3s}) | 시간: {inference_time:.2f}초")

end_total = time.time()

# 결과 요약
print("\n" + "="*70)
print("테스트 결과 요약")
print("="*70)

accuracy = (correct / len(test_cases)) * 100
avg_time = sum(r["time"] for r in results) / len(results)
avg_memory = sum(r["memory"] for r in results) / len(results)

print(f"\n✅ 정확도: {correct}/{len(test_cases)} ({accuracy:.1f}%)")
print(f"⏱️  평균 추론 시간: {avg_time:.2f}초")
print(f"💾 평균 메모리 사용: {avg_memory:.2f}MB")
print(f"📊 총 소요 시간: {end_total - start_total:.2f}초")

# 분류별 정확도
phishing_correct = sum(1 for r in results if r["expected"] == "피싱" and r["correct"])
normal_correct = sum(1 for r in results if r["expected"] == "정상" and r["correct"])

phishing_total = sum(1 for r in results if r["expected"] == "피싱")
normal_total = sum(1 for r in results if r["expected"] == "정상")

print(f"\n📋 분류별 정확도:")
print(f"  - 피싱: {phishing_correct}/{phishing_total} ({phishing_correct/phishing_total*100:.1f}%)")
print(f"  - 정상: {normal_correct}/{normal_total} ({normal_correct/normal_total*100:.1f}%)")

print("="*70)
