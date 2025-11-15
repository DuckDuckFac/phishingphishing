from transformers import AutoTokenizer
import onnxruntime as ort
import numpy as np
import psutil
import os
import time

# ONNX 모델 로드
session = ort.InferenceSession("./gemma-3-1b-onnx/onnx/model_uint8.onnx")
tokenizer = AutoTokenizer.from_pretrained("onnx-community/gemma-3-1b-it-ONNX")

# 퓨샷 프롬프트 템플릿
PROMPT_TEMPLATE = """당신은 주어진 텍스트가 보이스 피싱인지 판별하는 AI 전문가입니다. 아래는 한국 보이스 피싱의 주요 특징입니다.

[보이스 피싱 특징]
- 검찰, 경찰, 금융감독원 등 공신력 있는 기관을 사칭합니다.
- "계좌 범죄 연루", "개인정보 유출" 등 심각한 위기 상황을 연출하여 심리적으로 압박합니다.
- 문제 해결을 명목으로 자금 이체나 금융 정보(비밀번호, 인증번호)를 요구합니다.

[작업 지시]
아래 "입력" 텍스트가 보이스 피싱인지 판별하고, "출력" 형식에 맞춰 '피싱 확률'과 '판단 이유'를 100자 내외로 생성하세요.

---
[예시 1]
입력: "[Web발신] 김민준님, 해외결제 875,000원 승인. 본인 아닐 시 즉시 한국소비자원(158*-****)으로 문의 바랍니다."
출력: 피싱 확률 98%. 해외결제를 미끼로 불안감을 조성하고, 공식 기관이 아닌 특정 번호로의 연락을 유도하는 전형적인 스미싱 패턴입니다.

---
[예시 2]
입력: "안녕하세요, 주문하신 택배 금일 오후 3~5시 사이에 방문 예정입니다. 부재 시 문 앞에 두겠습니다."
출력: 피싱 확률 5%. 일상적인 택배 알림 메시지로, 금전이나 개인정보를 요구하는 내용이 없어 피싱으로 의심할 만한 정황이 없습니다.

---
[실제 분석 작업]
입력: "{input_text}"
출력:"""

# 입력 텍스트
input_text = "고객님, 신한은행입니다. 고객님의 계좌에서 이상 해외 거래가 감지되어 본인 확인이 필요합니다. 즉시 확인 부탁드립니다."

# 프롬프트 생성
prompt = PROMPT_TEMPLATE.format(input_text=input_text)

# 입력 준비
inputs = tokenizer(prompt, return_tensors="np", padding=True, max_length=512, truncation=True)
input_ids = inputs["input_ids"].astype("int64")
position_ids = np.arange(input_ids.shape[1], dtype=np.int64)[None, :]
past_key_values = {
    f"past_key_values.{i}.{kv}": np.zeros((1, 1, 0, 256), dtype=np.float32)
    for i in range(26)
    for kv in ("key", "value")
}

# 시작 시간 및 메모리 측정
start_time = time.time()
process = psutil.Process(os.getpid())
start_memory = process.memory_info().rss / (1024 ** 2)  # MB 단위

# 반복 추론
generated_tokens = []
for _ in range(50):  # 최대 50토큰 생성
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
    # 다음 입력 준비
    input_ids = np.concatenate([input_ids, [[next_token_id]]], axis=-1)
    position_ids = np.concatenate([position_ids, [[position_ids[0, -1] + 1]]], axis=-1)

# 생성된 토큰을 텍스트로 변환
result = tokenizer.decode(generated_tokens, skip_special_tokens=True)

# 종료 시간 및 메모리 측정
end_time = time.time()
end_memory = process.memory_info().rss / (1024 ** 2)  # MB 단위

# 결과 출력
inference_time = end_time - start_time
memory_used = end_memory - start_memory

print("="*70)
print("보이스 피싱 탐지 결과")
print("="*70)
print(f"\n결과: {result}")
print(f"\n추론 시간: {inference_time:.2f}초")
print(f"메모리 사용량: {memory_used:.2f}MB")
print(f"시작 메모리: {start_memory:.2f}MB")
print(f"종료 메모리: {end_memory:.2f}MB")
print(f"생성된 토큰 수: {len(generated_tokens)}")
print("="*70)
