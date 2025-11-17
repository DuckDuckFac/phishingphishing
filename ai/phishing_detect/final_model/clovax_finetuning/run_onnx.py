import onnxruntime
from transformers import AutoTokenizer
import numpy as np

# --- 모델 설정 (HyperCLOVAX-SEED-Text-Instruct-0.5B 실제 구성) ---
# 이 부분이 모델의 실제 구조와 일치해야 합니다.
NUM_LAYERS = 24
NUM_HEADS = 8           # ★ 이전 코드의 16에서 8로 수정된 부분입니다.
HEAD_DIM = 128          # ★ 이전 코드의 64에서 128로 수정된 부분입니다.
DTYPE = np.float32

# --- 문장 생성을 위한 설정 ---
MAX_LENGTH = 200 # 생성할 문장의 최대 길이

try:
    # 1. 모델과 토크나이저 경로 설정
    model_dir = "C:/Users/SSAFY/Desktop/clovax_finetuning/onnx"

    # 2. 토크나이저 로드
    tokenizer = AutoTokenizer.from_pretrained(model_dir)
    eos_token_id = tokenizer.eos_token_id

    # 3. ONNX 모델 로드 및 세션 생성
    onnx_model_path = f"{model_dir}/model.onnx"
    providers = ['CUDAExecutionProvider', 'CPUExecutionProvider']
    ort_session = onnxruntime.InferenceSession(onnx_model_path, providers=providers)

    # 4. 프롬프트 준비
    prompt = "클로바X는 어떤 종류의 모델이야?"
    inputs = tokenizer(prompt, return_tensors="np")
    input_ids = inputs['input_ids']
    attention_mask = inputs['attention_mask']
    batch_size, seq_len = input_ids.shape
    position_ids = np.arange(seq_len, dtype=np.int64).reshape(batch_size, -1)

    # 5. 첫 추론을 위한 입력 준비 (빈 past_key_values 포함)
    ort_inputs = {
        'input_ids': input_ids,
        'attention_mask': attention_mask,
        'position_ids': position_ids
    }
    past_shape = (batch_size, NUM_HEADS, 0, HEAD_DIM)
    for i in range(NUM_LAYERS):
        ort_inputs[f'past_key_values.{i}.key'] = np.empty(past_shape, dtype=DTYPE)
        ort_inputs[f'past_key_values.{i}.value'] = np.empty(past_shape, dtype=DTYPE)

    # 6. 문장 생성 루프
    generated_ids = input_ids.tolist()[0]

    print("="*50)
    print(f"입력: {prompt}")
    print("모델 응답 생성 중...")
    print("="*50)

    for _ in range(MAX_LENGTH):
        # 모델 추론
        ort_outs = ort_session.run(None, ort_inputs)
        logits = ort_outs[0]

        # 다음 토큰 결정
        next_token_logits = logits[:, -1, :]
        next_token_id = np.argmax(next_token_logits, axis=-1)[0]
        generated_ids.append(next_token_id)

        if next_token_id == eos_token_id:
            break

        # 다음 루프를 위한 입력 업데이트
        ort_inputs['input_ids'] = np.array([[next_token_id]], dtype=np.int64)
        ort_inputs['position_ids'] = np.array([[seq_len]], dtype=np.int64)
        seq_len += 1
        ort_inputs['attention_mask'] = np.append(ort_inputs['attention_mask'], [[1]], axis=1)

        # past_key_values 업데이트
        for i in range(NUM_LAYERS):
             ort_inputs[f'past_key_values.{i}.key'] = ort_outs[i * 2 + 1]
             ort_inputs[f'past_key_values.{i}.value'] = ort_outs[i * 2 + 2]

    # 7. 최종 결과 디코딩 및 출력
    result_text = tokenizer.decode(generated_ids, skip_special_tokens=True)
    print(result_text)
    print("\n" + "="*50)

except Exception as e:
    print(f"오류가 발생했습니다: {e}")

