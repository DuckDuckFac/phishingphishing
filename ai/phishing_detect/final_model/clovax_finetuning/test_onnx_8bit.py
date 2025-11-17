import onnxruntime
from transformers import AutoTokenizer
import numpy as np
import time

# --- 모델 설정 (고정값) ---
NUM_LAYERS = 24
NUM_HEADS = 8
HEAD_DIM = 128
DTYPE = np.float32

# --- 문장 생성을 위한 샘플링 파라미터 ---
MAX_LENGTH = 150
TEMPERATURE = 0.1
REPETITION_PENALTY = 1.2

# --- 프롬프트 생성 함수 ---
def create_prompt(instruction, input_text):
    return f"""<|user|>
{instruction}
{input_text}<|endofturn|>
<|assistant|>
판정: """

# --- 모델 추론 함수 ---
def run_inference(session, tokenizer, prompt):
    eos_token_id = tokenizer.eos_token_id
    
    inputs = tokenizer(prompt, return_tensors="np")
    input_ids = inputs['input_ids']
    
    attention_mask = inputs['attention_mask']
    batch_size, seq_len = input_ids.shape
    position_ids = np.arange(seq_len, dtype=np.int64).reshape(batch_size, -1)
    
    ort_inputs = {
        'input_ids': input_ids,
        'attention_mask': attention_mask,
        'position_ids': position_ids
    }
    past_shape = (batch_size, NUM_HEADS, 0, HEAD_DIM)
    for i in range(NUM_LAYERS):
        ort_inputs[f'past_key_values.{i}.key'] = np.empty(past_shape, dtype=DTYPE)
        ort_inputs[f'past_key_values.{i}.value'] = np.empty(past_shape, dtype=DTYPE)

    generated_ids = input_ids.tolist()[0]

    start_time = time.time()
    for _ in range(MAX_LENGTH):
        ort_outs = session.run(None, ort_inputs)
        logits = ort_outs[0][0, -1, :]

        for token_id in set(generated_ids):
            logits[token_id] /= REPETITION_PENALTY

        if TEMPERATURE > 0:
            logits /= TEMPERATURE

        next_token_id = np.argmax(logits)
        generated_ids.append(int(next_token_id))

        if next_token_id == eos_token_id:
            break

        ort_inputs['input_ids'] = np.array([[next_token_id]], dtype=np.int64)
        ort_inputs['position_ids'] = np.array([[seq_len]], dtype=np.int64)
        seq_len += 1
        ort_inputs['attention_mask'] = np.append(ort_inputs['attention_mask'], [[1]], axis=1)

        for i in range(NUM_LAYERS):
             ort_inputs[f'past_key_values.{i}.key'] = ort_outs[i * 2 + 1]
             ort_inputs[f'past_key_values.{i}.value'] = ort_outs[i * 2 + 2]
    
    inference_time = time.time() - start_time
    output_ids = generated_ids[len(inputs['input_ids'][0]):]
    result_text = tokenizer.decode(output_ids, skip_special_tokens=True)
    
    return result_text, inference_time * 1000

# --- 메인 실행 로직 ---
if __name__ == "__main__":
    try:
        onnx_base_dir = "C:/Users/SSAFY/Desktop/clovax_finetuning/onnx/8bit"
        tokenizer = AutoTokenizer.from_pretrained(onnx_base_dir)
        
        # ★★★ 양자화된 모델이 있는 '폴더' 안의 onnx 파일 경로로 수정 ★★★
        onnx_model_path = f"{onnx_base_dir}/model.onnx"
        
        print(f"8비트 양자화된 ONNX 모델을 로드합니다: {onnx_model_path}")
        
        providers = ['CUDAExecutionProvider', 'CPUExecutionProvider']
        ort_session = onnxruntime.InferenceSession(onnx_model_path, providers=providers)
        print("모델 로드 완료!")

        test_cases = [
            {"id": 1, "type": "정상", "text": "저는 여행 다니는 것을 굉장히 좋아하는데요 그래가지고 스페인이나 뭐 영국 유럽 아니면 국내에서도 뭐 강릉이나 전주 같은 데를 많이 다녔어요"},
            {"id": 2, "type": "피싱", "text": "안녕하세요 금융감독원입니다. 고객님 계좌에 이상거래가 감지되어 긴급히 연락드렸습니다. 지금 즉시 본인인증을 하셔야 합니다"},
            {"id": 3, "type": "피싱", "text": "여기는 서울중앙지검입니다. 고객님 명의로 개설된 대포통장이 범죄에 이용되어 검찰 요주의 대상으로 선정됐습니다. 이번 건은 특급사건이므로 보안유지가 안 되면 체포영장을 발부하겠습니다"},
        ]
        
        instruction_text = "다음 통화 내용을 분석하고 피싱 여부를 판정하세요."
        total_time = 0

        for case in test_cases:
            print("="*70)
            print(f"🔬 8-bit ONNX 테스트 시작 (케이스 {case['id']}): 실제 ({case['type']})")
            print("="*70)
            
            prompt = create_prompt(instruction_text, case['text'])
            result_text, inference_time = run_inference(ort_session, tokenizer, prompt)
            total_time += inference_time
            
            print(f"입력 내용:\n{case['text']}\n")
            print("----- 모델 최종 판정 -----")
            print(result_text)
            print(f"추론 시간: {inference_time:.2f}ms")
            print("="*27 + "\n")

        print("\n===== 최종 결과 =====")
        print(f"총 추론 시간: {total_time:.2f}ms")
        print(f"평균 추론 시간: {total_time / len(test_cases):.2f}ms")

    except Exception as e:
        print(f"오류가 발생했습니다: {e}")
