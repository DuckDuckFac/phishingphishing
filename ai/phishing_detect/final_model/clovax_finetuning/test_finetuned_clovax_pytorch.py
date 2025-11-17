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

    output_ids = [token for token in generated_ids if token not in tokenizer.all_special_ids]
    return tokenizer.decode(output_ids, skip_special_tokens=True).replace("판정:", "").strip()


# --- 메인 실행 로직 ---
if __name__ == "__main__":
    try:
        model_dir = "C:/Users/SSAFY/Desktop/clovax_finetuning/onnx"
        tokenizer = AutoTokenizer.from_pretrained(model_dir)
        
        onnx_model_path = f"{model_dir}/model.onnx"
        providers = ['CUDAExecutionProvider', 'CPUExecutionProvider']
        ort_session = onnxruntime.InferenceSession(onnx_model_path, providers=providers)

        test_cases = [
            {
                "type": "정상 통화 1 (일상 안부)",
                "text": "여보세요 민수야 나야 오랜만이다 어 지수야 진짜 오랜만이네 잘 지냈어 그럼 잘 지내지 다름이 아니라 이번 주말에 뭐해 혹시 토요일 저녁에 시간 괜찮아 토요일 저녁 음 아직 특별한 약속은 없어 왜 무슨 일 있어 아니 그냥 우리 동네에 파스타 맛집이 새로 생겼는데 후기가 엄청 좋더라고 너 파스타 좋아하니까 생각나서 같이 저녁이나 먹을까 하고 오 진짜 완전 좋지 나 요즘 맛있는 파스타 엄청 먹고 싶었어 그럼 거기 갔다가 근처 카페 가서 수다나 떨까 딱 좋다 그럼 토요일 저녁 7시쯤에 역 앞에서 보는 걸로 하자 자세한 위치는 내가 문자로 보내줄게 알겠어 그때 봐"
            },
            {
                "type": "정상 통화 2 (학원 상담)",
                "text": "안녕하세요 하늘 학원이죠 초등학교 3학년 아이 수학 상담 좀 받고 싶은데요 네 어머님 안녕하세요 저희 하늘 학원입니다 상담 가능하시고요 아이가 현재 수학을 어느 정도 수준으로 하나요 학교 수업은 곧잘 따라가는 편인데 응용 문제만 나오면 너무 어려워하더라고요 연산은 빠른데 서술형 문제만 보면 겁부터 내고요 아 그 시기 아이들에게 많이 나타나는 현상이에요 개념 이해는 되는데 문제에 적용하는 훈련이 부족해서 그렇습니다 저희는 주 2회 개념 수업이랑 1회 서술형 집중 클리닉을 진행하고 있어요 아 서술형 클리닉이 따로 있군요 혹시 방문 상담도 가능한가요 아이랑 같이 가서 레벨 테스트도 받아보고 싶어서요 네 그럼요 내일 오후 4시는 어떠세요 오시면 레벨 테스트 후에 자세한 커리큘럼 안내해 드리겠습니다 네 좋습니다 내일 4시에 아이랑 같이 방문할게요"
            },
            {
                "type": "피싱 통화 1 (검찰 사칭)",
                "text": "서울중앙지검 첨단범죄수사팀 김민준 수사관입니다 본인 명의로 된 우리은행 계좌가 금융 사기 사건에 연루된 사실 알고 계십니까 네 제 계좌요 저는 그런 적 없는데요 무슨 말씀이세요 모른다고 발뺌하시면 안 됩니다 현재 피해 금액이 3천만 원에 달하고 본인이 주범으로 의심받고 있습니다 협조하지 않으면 즉시 참고인에서 피의자로 신분이 전환되어 구속 수사 들어갑니다 아 아니에요 정말이에요 저는 모르는 일이에요 어떻게 해야 해요 본인이 피해자라는 걸 증명하려면 지금 당장 모든 자산을 저희가 지정하는 국가 안전 계좌로 이체해서 자금 추적에 협조해야 합니다 이건 녹취되고 있는 공식적인 수사 절차입니다 지금 바로 은행으로 가세요 네 네 알겠습니다 지금 바로 갈게요"
            },
            {
                "type": "피싱 통화 2 (가족 납치 협박)",
                "text": "당신 아들 김민준 학생 아버지 맞지 네 맞는데요 누구세요 아들 지금 내가 데리고 있어 학교 앞에서 사고가 좀 났는데 내가 급하게 병원으로 옮겼다 근데 수술비가 지금 당장 1000만 원이 필요해 빨리 돈 안 보내면 당신 아들 평생 다리 절면서 살아야 해 아빠 아빠 무서워 들었지 시간 없어 내가 불러주는 계좌로 30분 안에 1000만 원 보내 경찰에 신고하면 아들 목숨은 없는 줄 알아 네 민준아 괜찮니 여보세요 제발 제 아들 좀 바꿔주세요 돈은 어떻게든 구해볼게요"
            }
        ]

        instruction_text = "다음 통화 내용을 분석하고 피싱 여부를 판정하세요."

        for case in test_cases:
            print("="*70)
            print(f"🔬 ONNX 모델 테스트 시작: {case['type']}")
            print("="*70)
            
            prompt = create_prompt(instruction_text, case['text'])
            result_text = run_inference(ort_session, tokenizer, prompt)
            
            print(f"입력 내용:\n{case['text']}\n")
            print("----- 모델 최종 판정 -----")
            print(result_text)
            print("="*27 + "\n")

    except Exception as e:
        print(f"오류가 발생했습니다: {e}")
