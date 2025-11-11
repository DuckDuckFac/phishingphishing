import onnxruntime as ort
from transformers import AutoTokenizer, AutoConfig
import numpy as np

# ONNX 모델 경로와 세션 생성
onnx_model_path = "./HyperCLOVAX-SEED-onnx/model.onnx"
session = ort.InferenceSession(onnx_model_path)

# 토크나이저 및 설정 로드
model_name = "naver-hyperclovax/HyperCLOVAX-SEED-Text-Instruct-0.5B"
tokenizer = AutoTokenizer.from_pretrained(model_name)
config = AutoConfig.from_pretrained(model_name)

# 파라미터 설정
num_layers = config.num_hidden_layers
num_key_value_heads = config.num_key_value_heads
head_dim = config.head_dim
max_length = 50  # 최대 생성 토큰 수

# 초기 입력 텍스트
input_text = "슈뢰딩거 방정식과 양자역학의 관계를 최대한 자세히 알려줘."

# 토크나이즈 및 초기 텐서 생성
inputs = tokenizer(input_text, return_tensors="np")
input_ids = inputs["input_ids"].astype(np.int64)
attention_mask = inputs["attention_mask"].astype(np.int64)

batch_size = input_ids.shape[0]
seq_len = input_ids.shape[1]

# position_ids 초기 생성
position_ids = np.arange(seq_len).reshape(1, -1).astype(np.int64)

# past_key_values 초기화: 시퀀스 길이는 0으로 시작
past_key_values = {}
for i in range(num_layers):
    past_key_values[f"past_key_values.{i}.key"] = np.zeros((batch_size, num_key_value_heads, 0, head_dim), dtype=np.float32)
    past_key_values[f"past_key_values.{i}.value"] = np.zeros((batch_size, num_key_value_heads, 0, head_dim), dtype=np.float32)

generated_ids = input_ids.copy()

for step in range(max_length):
    # ONNX 입력 딕셔너리 준비
    onnx_inputs = {
        "input_ids": generated_ids,
        "attention_mask": np.ones_like(generated_ids),
        "position_ids": np.arange(generated_ids.shape[1]).reshape(1, -1).astype(np.int64)
    }
    onnx_inputs.update(past_key_values)

    # 추론 실행
    outputs = session.run(None, onnx_inputs)
    logits = outputs[0]

    # 최신 토큰 예측 (마지막 위치)
    next_token_logits = logits[:, -1, :]
    next_token_id = np.argmax(next_token_logits, axis=-1).reshape(-1, 1)

    # 생성된 토큰 추가
    generated_ids = np.concatenate([generated_ids, next_token_id], axis=1)

    # 종료 토큰 확인
    if tokenizer.eos_token_id is not None and next_token_id[0, 0] == tokenizer.eos_token_id:
        break

    # past_key_values 업데이트: 실제 ONNX 모델과 동기화 필요 (생략)

# 디코드하여 출력
decoded_text = tokenizer.batch_decode(generated_ids, skip_special_tokens=True)[0]
print("생성된 텍스트:")
print(decoded_text)
