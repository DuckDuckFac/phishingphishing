import torch
from transformers import DistilBertTokenizerFast, DistilBertForSequenceClassification
import torch.nn.functional as F

# 1. 저장된 학습된 모델과 토크나이저 불러오기
model_path = "./distilbert-phishing-final"
tokenizer = DistilBertTokenizerFast.from_pretrained("distilbert-base-uncased")
model = DistilBertForSequenceClassification.from_pretrained(model_path)
model.eval()

# 2. 피싱 여부 예측 함수 (확률 반환 포함)
def predict_phishing(text):
    inputs = tokenizer(text, return_tensors="pt", padding=True, truncation=True, max_length=128)
    with torch.no_grad():
        outputs = model(**inputs)
        logits = outputs.logits
        probs = F.softmax(logits, dim=1).squeeze()  # 확률 계산
        pred = torch.argmax(probs).item()
        pred_label = "phishing" if pred == 1 else "not phishing"
        pred_prob = probs[pred].item()
    return pred_label, pred_prob

# 3. 테스트 예시 (앞서 주신 60개 텍스트 중 일부 예시만 사용)
sample_texts = [
 # 30개 테스트 케이스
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
    "도서관 연체료: 반납 기한이 내일입니다."

]

for text in sample_texts:
    label, prob = predict_phishing(text)
    print(f"Text: {text}\nPrediction: {label}, Probability: {prob:.4f}\n")
