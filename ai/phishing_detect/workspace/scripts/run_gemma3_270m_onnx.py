from transformers import AutoTokenizer
import onnxruntime as ort
import numpy as np
import psutil
import os
import time

# ONNX 모델 로드
session = ort.InferenceSession("./gemma-3-270m-onnx/onnx/model.onnx")
tokenizer = AutoTokenizer.from_pretrained("onnx-community/gemma-3-270m-it-ONNX")

# 압축된 프롬프트
PROMPT_TEMPLATE = """보이스 피싱 분류 (정상/주의/피싱):
- 정상: 일상 메시지, 피싱 특징 없음
- 주의: 약간 의심스러움
- 피싱: 사칭, 긴급성, 개인정보 요구

예: "[Web발신] 해외결제 875,000원. 본인 아닐 시 문의" → 피싱
예: "택배 금일 오후 3~5시 방문" → 정상

입력: "{input_text}"
분류:"""

# 입력 텍스트
input_text = "고객님, 신한은행입니다. 고객님의 계좌에서 이상 해외 거래가 감지되어 본인 확인이 필요합니다."

# 프롬프트 생성
prompt = PROMPT_TEMPLATE.format(input_text=input_text)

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

# 시작
start_time = time.time()
process = psutil.Process(os.getpid())
start_memory = process.memory_info().rss / (1024 ** 2)

# 반복 추론 (2개 토큰만 생성)
generated_tokens = []
for i in range(2):  # 10 → 2로 변경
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

# 결과
result = tokenizer.decode(generated_tokens, skip_special_tokens=True)
end_time = time.time()
end_memory = process.memory_info().rss / (1024 ** 2)

inference_time = end_time - start_time
memory_used = end_memory - start_memory

print("\n" + "="*70)
print("보이스 피싱 탐지 (최적화)")
print("="*70)
print(f"\n입력: {input_text}")
print(f"\n분류: {result}")
print(f"\n추론 시간: {inference_time:.2f}초")
print(f"메모리 사용: {memory_used:.2f}MB")
print("="*70)
