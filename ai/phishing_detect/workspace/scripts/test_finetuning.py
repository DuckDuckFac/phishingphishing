# test_finetuning_optimized.py

import torch
from transformers import AutoModelForCausalLM, AutoTokenizer

# 1. 모델 로드
model_path = "./merged_finetuned_model" # 재학습된 모델 경로
model = AutoModelForCausalLM.from_pretrained(
    model_path,
    dtype=torch.float16,
    device_map="auto"
)
tokenizer = AutoTokenizer.from_pretrained(model_path)

# 2. EOS 토큰 설정 (매우 중요)
model.config.eos_token_id = tokenizer.eos_token_id

test_transcripts = [
    "서울중앙검찰청입니다. 선생님 명의로 대포통장이 발견되었으니 조용한 곳으로 가서 전화 받으세요.",
    "안녕하세요, 우리 배송사입니다. 주문하신 상품 배송 관련해서 내일 오후 3시쯤 방문 괜찮으신가요?",
    "긴급합니다! 당신의 계좌에서 이상 거래가 감지되었습니다. 지금 바로 앱을 열어 확인하세요!"
]

for i, transcript in enumerate(test_transcripts, 1):
    print(f"\n{'='*60}")
    print(f"테스트 사례 {i}:")
    print(f"대화: {transcript}")
    print(f"{'='*60}")
    
    prompt = f"### Instruction:\n다음 통화 내용을 분석하고 피싱 여부를 판정하세요.\n\n### Input:\n{transcript}\n\n### Response:\n"
    inputs = tokenizer(prompt, return_tensors="pt").to(model.device)
    
    # 3. 최적화된 생성 옵션
    with torch.no_grad():
        outputs = model.generate(
            inputs.input_ids,
            max_new_tokens=80,          # 답변 길이 제한
            repetition_penalty=1.2,     # 반복 방지
            no_repeat_ngram_size=3,     # N-gram 반복 방지
            eos_token_id=model.config.eos_token_id, # 명시적으로 종료 토큰 지정
            pad_token_id=model.config.pad_token_id,
            do_sample=False,            # 항상 동일한 결과 출력
        )
    
    # 4. 결과 디코딩 및 정리
    response_ids = outputs[0][inputs.input_ids.shape[-1]:]
    response = tokenizer.decode(response_ids, skip_special_tokens=True).strip()
    
    print(f"모델의 판정:")
    print(response)
