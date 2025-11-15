import torch
from transformers import AutoTokenizer, AutoModelForSequenceClassification

# 모델 로드
model_path = r'phishing_distilbert_model'
tokenizer = AutoTokenizer.from_pretrained(model_path)
model = AutoModelForSequenceClassification.from_pretrained(model_path)
model.eval()

# 테스트 함수
def test_phishing(text):
    inputs = tokenizer(text, truncation=True, padding='max_length', 
                      max_length=512, return_tensors='pt')
    
    with torch.no_grad():
        outputs = model(**inputs)
        probs = torch.softmax(outputs.logits, dim=-1)
        pred = torch.argmax(probs, dim=-1).item()
        
    label = '피싱' if pred == 1 else '정상'
    confidence = probs[0][pred].item()
    
    print(f"텍스트: {text[:50]}...")
    print(f"예측: {label} (신뢰도: {confidence:.4f})\n")

# 10개 테스트 케이스
test_cases = [
    "롯데백화점 사용하시는 분 계세요? 금융권 관련입니다.",
    "여보세요, 민감한 이야기니까 사람 없는 곳으로 가세요.",
    "안녕하세요, 회의 일정 확인 부탁드립니다.",
    "지금 당장 돈을 보내지 않으면 어머님을 해칠 겁니다.",
    "내일 점심 같이 먹을까요?",
    "1500만원이 필요합니다. 없으면 전화 끊고 찾아갈게요.",
    "프로젝트 자료 첨부합니다. 검토 부탁드려요.",
    "너 지금 경찰에 신고하면 손가락 잘라버린다.",
    "오늘 저녁 메뉴 추천 좀 해주세요.",
    "당장 통장에서 돈 빼서 보내. 안 그러면 큰일 난다."
]

for i, text in enumerate(test_cases, 1):
    print(f"[테스트 {i}]")
    test_phishing(text)
