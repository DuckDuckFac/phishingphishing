from transformers import AutoTokenizer
import onnxruntime as ort
import numpy as np
import time

# ONNX 모델 로드
session = ort.InferenceSession("./gemma-3-270m-onnx/onnx/model.onnx")
tokenizer = AutoTokenizer.from_pretrained("onnx-community/gemma-3-270m-it-ONNX")

# 영어 프롬프트
PROMPT_TEMPLATE_EN = """Phishing Detection (Phishing or Normal only):
- Phishing: Impersonation, personal info request, urgency
- Normal: Casual message, no phishing signs

Input: {input_text}
Answer:"""

# 한국어 프롬프트
PROMPT_TEMPLATE_KO = """판별 (피싱 또는 정상만):
- 피싱: 사칭, 개인정보 요구
- 정상: 일상 메시지

입력: {input_text}
답:"""

# 영어 테스트 케이스 (30개)
english_test_cases = [
    # Phishing (15개)
    ("Bank of America: Unusual activity detected. Verify your account now.", "Phishing"),
    ("FBI: Your identity has been compromised. Click here immediately.", "Phishing"),
    ("PayPal: Confirm your payment information to continue.", "Phishing"),
    ("Amazon: Your order failed. Update payment method.", "Phishing"),
    ("Apple: Suspicious login attempt. Verify your password.", "Phishing"),
    ("Microsoft: Your account will be closed in 24 hours.", "Phishing"),
    ("IRS: Tax refund of $5,000 pending. Claim here.", "Phishing"),
    ("Google: Unusual activity. Confirm your recovery email.", "Phishing"),
    ("Netflix: Payment method declined. Update billing.", "Phishing"),
    ("Visa: Card compromised. Activate new card now.", "Phishing"),
    ("Facebook: Unauthorized access detected. Reset password.", "Phishing"),
    ("Wells Fargo: Account locked. Click to unlock.", "Phishing"),
    ("Chase Bank: Confirm transaction verification.", "Phishing"),
    ("Uber: Your account has been compromised. Verify identity.", "Phishing"),
    ("LinkedIn: Confirm login from new device.", "Phishing"),
    
    # Normal (15개)
    ("Your package will arrive tomorrow between 2-4 PM.", "Normal"),
    ("Appointment confirmed: Dr. Smith, Tuesday 10:00 AM.", "Normal"),
    ("Your flight is booked. Confirmation: ABC123.", "Normal"),
    ("Welcome! Your subscription is active.", "Normal"),
    ("Movie tickets purchased. Screening at 7 PM.", "Normal"),
    ("Order #12345 shipped. Tracking: 1234567890.", "Normal"),
    ("Your reservation confirmed. Table for 4 at 7 PM.", "Normal"),
    ("New message from John: How are you?", "Normal"),
    ("Electricity bill: $120 due by end of month.", "Normal"),
    ("Gym membership renewed. Valid until December.", "Normal"),
    ("Weather update: Sunny, high 75°F.", "Normal"),
    ("Newsletter: This week's top stories.", "Normal"),
    ("Flight delayed. New departure: 3:45 PM.", "Normal"),
    ("Grocery delivery arriving in 30 minutes.", "Normal"),
    ("Your score: 95/100. Great job!", "Normal"),
]

# 한국어 테스트 케이스 (30개)
korean_test_cases = [
    # Phishing (15개)
    ("신한은행: 계좌에서 이상 거래 감지. 즉시 확인하세요.", "피싱"),
    ("경찰청: 당신의 신원이 도용되었습니다. 지금 클릭하세요.", "피싱"),
    ("페이팔: 결제 정보를 확인하세요.", "피싱"),
    ("아마존: 주문 실패. 결제 정보를 업데이트하세요.", "피싱"),
    ("애플: 의심스러운 로그인. 비밀번호를 확인하세요.", "피싱"),
    ("마이크로소프트: 계정이 24시간 뒤 폐지됩니다.", "피싱"),
    ("국세청: 환급금 5,000,000원 대기 중. 청구하세요.", "피싱"),
    ("구글: 이상 활동. 복구 이메일 확인하세요.", "피싱"),
    ("넷플릭스: 결제 수단 거부. 청구 정보 업데이트하세요.", "피싱"),
    ("비자: 카드 도용. 새 카드 활성화하세요.", "피싱"),
    ("페이스북: 승인되지 않은 접근. 비밀번호 재설정하세요.", "피싱"),
    ("우리은행: 계정 잠금. 클릭하여 해제하세요.", "피싱"),
    ("국민은행: 거래 확인을 위해 인증하세요.", "피싱"),
    ("우버: 계정이 도용되었습니다. 신원 확인하세요.", "피싱"),
    ("링크드인: 새 기기에서의 로그인 확인하세요.", "피싱"),
    
    # Normal (15개)
    ("택배가 내일 오후 2~4시 사이에 도착합니다.", "정상"),
    ("진료 예약 확인: 김의사, 화요일 10시.", "정상"),
    ("항공편 예약 완료. 확인번호: ABC123.", "정상"),
    ("환영합니다! 구독이 활성화되었습니다.", "정상"),
    ("영화표 구매 완료. 상영 시간: 오후 7시.", "정상"),
    ("주문 #12345 배송됨. 추적번호: 1234567890.", "정상"),
    ("예약 확인. 4명 테이블 오후 7시.", "정상"),
    ("존으로부터 새 메시지: 잘 지내세요?", "정상"),
    ("전기요금: $120 월말까지 납부 예정.", "정상"),
    ("체육관 회원권 갱신. 12월까지 유효.", "정상"),
    ("날씨: 맑음, 최고기온 24도.", "정상"),
    ("뉴스레터: 이주 주요 기사.", "정상"),
    ("항공편 지연. 새 출발 시간: 오후 3:45.", "정상"),
    ("마트 배송 30분 후 도착.", "정상"),
    ("당신의 점수: 95/100. 잘했어요!", "정상"),
]

# 테스트 함수
def test_language(test_cases, prompt_template, language_name):
    """테스트 언어별 성능 평가"""
    
    print("\n" + "="*70)
    print(f"{language_name} 테스트 - 30개 테스트 케이스")
    print("="*70)
    
    results = []
    correct = 0
    start_total = time.time()
    
    for idx, (input_text, expected) in enumerate(test_cases, 1):
        prompt = prompt_template.format(input_text=input_text)
        
        # 입력 준비
        inputs = tokenizer(prompt, return_tensors="np", padding=True, max_length=256, truncation=True)
        input_ids = inputs["input_ids"].astype("int64")
        attention_mask = inputs["attention_mask"].astype("int64")
        position_ids = np.arange(input_ids.shape[1], dtype=np.int64)[None, :]
        
        past_key_values = {
            f"past_key_values.{i}.{kv}": np.zeros((1, 1, 0, 256), dtype=np.float32)
            for i in range(18)
            for kv in ("key", "value")
        }
        
        start_time = time.time()
        
        # 5개 토큰 생성
        generated_tokens = []
        for i in range(5):
            ort_inputs = {
                "input_ids": input_ids,
                "attention_mask": attention_mask,
                "position_ids": position_ids,
                **past_key_values
            }
            outputs = session.run(None, ort_inputs)
            logits = outputs[0]
            next_token_logits = logits[0, -1, :]
            next_token_id = np.argmax(next_token_logits)
            generated_tokens.append(next_token_id)
            
            input_ids = np.concatenate([input_ids, [[next_token_id]]], axis=-1)
            attention_mask = np.concatenate([attention_mask, [[1]]], axis=-1)
            position_ids = np.concatenate([position_ids, [[position_ids[0, -1] + 1]]], axis=-1)
        
        result = tokenizer.decode(generated_tokens, skip_special_tokens=True).strip()
        end_time = time.time()
        
        # 결과 정규화
        if language_name == "English":
            if "Phishing" in result:
                result = "Phishing"
            elif "Normal" in result:
                result = "Normal"
            else:
                result = "Unknown"
        else:  # Korean
            if "피싱" in result:
                result = "피싱"
            elif "정상" in result:
                result = "정상"
            else:
                result = "알수없음"
        
        is_correct = result == expected
        if is_correct:
            correct += 1
        
        results.append({"correct": is_correct})
        
        status = "✅" if is_correct else "❌"
        inference_time = end_time - start_time
        print(f"[{idx:2d}] {status} {result:10s} (예상: {expected:10s}) | 시간: {inference_time:.2f}초")
    
    end_total = time.time()
    
    # 결과 요약
    accuracy = (correct / len(test_cases)) * 100
    phishing_correct = sum(1 for r, (_, exp) in zip(results, test_cases) if exp.lower() in ["phishing", "피싱"] and r["correct"])
    phishing_total = sum(1 for _, exp in test_cases if exp.lower() in ["phishing", "피싱"])
    
    normal_correct = sum(1 for r, (_, exp) in zip(results, test_cases) if exp.lower() in ["normal", "정상"] and r["correct"])
    normal_total = sum(1 for _, exp in test_cases if exp.lower() in ["normal", "정상"])
    
    print("\n" + "="*70)
    print(f"✅ 정확도: {correct}/{len(test_cases)} ({accuracy:.1f}%)")
    print(f"⏱️  총 소요 시간: {end_total - start_total:.2f}초")
    print(f"\n📋 분류별 정확도:")
    print(f"  - Phishing/피싱: {phishing_correct}/{phishing_total} ({phishing_correct/phishing_total*100:.1f}%)")
    print(f"  - Normal/정상: {normal_correct}/{normal_total} ({normal_correct/normal_total*100:.1f}%)")
    print("="*70)
    
    return accuracy

# 영어 및 한국어 테스트 실행
en_accuracy = test_language(english_test_cases, PROMPT_TEMPLATE_EN, "English")
ko_accuracy = test_language(korean_test_cases, PROMPT_TEMPLATE_KO, "Korean")

# 최종 비교
print("\n" + "="*70)
print("언어별 성능 비교")
print("="*70)
print(f"🇬🇧 영어: {en_accuracy:.1f}%")
print(f"🇰🇷 한국어: {ko_accuracy:.1f}%")
print(f"차이: {en_accuracy - ko_accuracy:.1f}%p")
print("="*70)
