import onnxruntime
from transformers import AutoTokenizer
import numpy as np

# --- 모델 설정 (고정값) ---
NUM_LAYERS = 24
NUM_HEADS = 8
HEAD_DIM = 128
DTYPE = np.float32

# --- 문장 생성을 위한 샘플링 파라미터 ---
MAX_LENGTH = 150
TEMPERATURE = 0.1
REPETITION_PENALTY = 1.2

# --- ★★★ 프롬프트 생성 함수 (핵심 수정) ★★★ ---
# 파인튜닝 시 사용된 것과 동일한, 특수 토큰이 포함된 프롬프트 형식
def create_prompt(instruction, input_text):
    return f"""<|user|>
{instruction}
{input_text}<|endofturn|>
<|assistant|>
판정: """

# --- 모델 추론 함수 ---
def run_inference(session, tokenizer, prompt):
    eos_token_id = tokenizer.eos_token_id
    
    # 텍스트 토큰화
    inputs = tokenizer(prompt, return_tensors="np")
    input_ids = inputs['input_ids']
    
    # 초기 입력값 준비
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

    # 문장 생성 루프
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

        # 다음 루프를 위한 입력값 업데이트
        ort_inputs['input_ids'] = np.array([[next_token_id]], dtype=np.int64)
        ort_inputs['position_ids'] = np.array([[seq_len]], dtype=np.int64)
        seq_len += 1
        ort_inputs['attention_mask'] = np.append(ort_inputs['attention_mask'], [[1]], axis=1)

        for i in range(NUM_LAYERS):
             ort_inputs[f'past_key_values.{i}.key'] = ort_outs[i * 2 + 1]
             ort_inputs[f'past_key_values.{i}.value'] = ort_outs[i * 2 + 2]

    # 최종 결과 디코딩 및 반환
    output_ids = generated_ids[len(inputs['input_ids'][0]):]
    return tokenizer.decode(output_ids, skip_special_tokens=True)

# --- 메인 실행 로직 ---
if __name__ == "__main__":
    try:
        # 1. 모델/토크나이저 로드 (한 번만 실행)
        model_dir = "C:/Users/SSAFY/Desktop/clovax_finetuning/onnx"
        tokenizer = AutoTokenizer.from_pretrained(model_dir)
        
        onnx_model_path = f"{model_dir}/model.onnx"
        providers = ['CUDAExecutionProvider', 'CPUExecutionProvider']
        ort_session = onnxruntime.InferenceSession(onnx_model_path, providers=providers)

        # 2. 테스트할 데이터 목록
        test_cases = [
            {"id": 1, "type": "정상", "text": "저는 여행 다니는 것을 굉장히 좋아하는데요 그래가지고 스페인이나 뭐 영국 유럽 아니면 국내에서도 뭐 강릉이나 전주 같은 데를 많이 다녔어요"},
            {"id": 2, "type": "피싱", "text": "안녕하세요 금융감독원입니다. 고객님 계좌에 이상거래가 감지되어 긴급히 연락드렸습니다. 지금 즉시 본인인증을 하셔야 합니다"},
            {"id": 3, "type": "피싱", "text": "여기는 서울중앙지검입니다. 고객님 명의로 개설된 대포통장이 범죄에 이용되어 검찰 요주의 대상으로 선정됐습니다. 이번 건은 특급사건이므로 보안유지가 안 되면 체포영장을 발부하겠습니다"},
            {"id": 4, "type": "정상", "text": "주문하신 상품 배송 관련해서 연락드렸습니다. 현재 택배가 집배송센터에 도착했는데 주소가 불명확해서요. 주소 확인 부탁드립니다"},
            {"id": 5, "type": "피싱", "text": "고객님의 카드가 잘못 발급되어 통장에서 돈이 빠져나가고 있으니 안전한 계좌로 이체해야 합니다. 빨리 조치 안 하시면 더 큰 피해를 보실 수 있습니다"},
            {"id": 6, "type": "정상", "text": "안녕하세요 저는 오늘 점심으로 김치찌개를 먹었는데요 정말 맛있더라고요. 요즘 날씨가 추워서 따뜻한 국물이 딱 좋았어요"},
            {"id": 7, "type": "피싱", "text": "엄마 나 큰일났어! 친구 보증을 잘못 섰는데 지금 당장 2천만원이 필요해. 빨리 이 계좌로 보내줘. 통장은 친구 거야"},
            {"id": 8, "type": "피싱", "text": "OO경찰 수사과입니다. OO은행 직원이 고객의 개인 정보를 팔아 넘겨 선생님의 정보가 도용되고 있습니다. 협조하시면 약식조사로 해드릴테니 절차에 따라주세요"},
            {"id": 9, "type": "정상", "text": "요즘 운동을 열심히 하고 있어요. 매일 아침 조깅을 30분 정도 하는데 건강이 많이 좋아진 것 같아요. 여러분도 운동 추천드려요"},
            {"id": 10, "type": "피싱", "text": "당신 계좌가 범행에 이용되어 모든 금융거래를 정지시켰는데, OO카드에서 대출이 가능한 것으로 확인됩니다. 범인들이 불법자금을 승인한 내역을 차단해드리겠습니다"}
        ]

        instruction_text = "다음 통화 내용을 분석하고 피싱 여부를 판정하세요."

        # 3. 각 테스트 케이스에 대해 추론 실행 및 결과 출력
        for case in test_cases:
            print("="*70)
            print(f"🔬 ONNX 테스트 시작 (케이스 {case['id']}): 실제 ({case['type']})")
            print("="*70)
            
            # ★ 수정된 프롬프트 함수 사용 ★
            prompt = create_prompt(instruction_text, case['text'])
            result_text = run_inference(ort_session, tokenizer, prompt)
            
            print(f"입력 내용:\n{case['text']}\n")
            print("----- 모델 최종 판정 -----")
            print(result_text)
            print("="*27 + "\n")

    except Exception as e:
        print(f"오류가 발생했습니다: {e}")
