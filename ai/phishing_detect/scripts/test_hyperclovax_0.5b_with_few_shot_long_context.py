import onnxruntime as ort
from transformers import AutoTokenizer, AutoConfig
import numpy as np
import time
import re

tokenizer = None

def build_simple_prompt(phishing_text):
    """
    극단적으로 단순화된 프롬프트
    - 짧은/긴 텍스트 모두 처리 가능
    """
    
    text_to_analyze = phishing_text[:2000]
    
    chat = [
        {
            "role": "system",
            "content": (
                "당신은 문장을 '피싱' 또는 '정상'으로 분류하는 AI입니다.\n\n"
                "### 피싱의 핵심 특징 (하나라도 있으면 피싱):\n"
                "- 기관 사칭 (은행, 검찰, 경찰 등)\n"
                "- 긴급 상황 + 금전/정보 요구\n"
                "- 앱 설치/링크 클릭 유도\n\n"
                "### 필수 응답 형식 (다른 말 금지):\n"
                "판정: [피싱 또는 정상]\n"
                "확률: [0-100 숫자]\n"
                "이유: [한 문장으로]"
            )
        },
        {
            "role": "user",
            "content": f"다음 텍스트를 분석하세요:\n\n{text_to_analyze}"
        }
    ]
    
    prompt = tokenizer.apply_chat_template(chat, tokenize=False, add_generation_prompt=True)
    return prompt

def parse_simple_result(response_text):
    """
    단순화된 결과 파싱
    """
    result = {
        "judgment": "미분류",
        "probability": 50,
        "reason": ""
    }
    
    judgment_match = re.search(r'판정\s*[:\s]*([^\n]+)', response_text)
    if judgment_match:
        judgment_text = judgment_match.group(1).strip()
        if "피싱" in judgment_text:
            result["judgment"] = "피싱"
        elif "정상" in judgment_text:
            result["judgment"] = "정상"
            
    prob_match = re.search(r'확률\s*[:\s]*(\d+)', response_text)
    if prob_match:
        result["probability"] = int(prob_match.group(1))
        
    reason_match = re.search(r'이유\s*[:\s]*([^\n]+)', response_text)
    if reason_match:
        result["reason"] = reason_match.group(1).strip()
        
    return result

def detect_phishing_simple(session, config, input_text, max_new_tokens=150, repetition_penalty=1.2):
    """
    단순화된 피싱 탐지 함수
    """
    prompt = build_simple_prompt(input_text)
    inputs = tokenizer(prompt, return_tensors="np")

    input_ids = inputs["input_ids"].astype(np.int64)
    attention_mask = inputs["attention_mask"].astype(np.int64)
    
    num_layers = config.num_hidden_layers
    past_key_values = None
    total_generated_ids = input_ids.copy()
    
    start_time = time.time()

    for step in range(max_new_tokens):
        current_input_ids = total_generated_ids if step == 0 else next_token_id
        
        if step == 0:
            position_ids = np.arange(current_input_ids.shape[1], dtype=np.int64).reshape(1, -1)
        else:
            previous_seq_len = total_generated_ids.shape[1] - 1
            position_ids = np.array([[previous_seq_len]], dtype=np.int64)

        onnx_inputs = {
            "input_ids": current_input_ids,
            "attention_mask": attention_mask,
            "position_ids": position_ids,
        }
        
        if past_key_values is None:
            batch_size = current_input_ids.shape[0]
            num_key_value_heads = config.num_key_value_heads
            head_dim = config.head_dim
            for i in range(num_layers):
                 onnx_inputs[f'past_key_values.{i}.key'] = np.zeros((batch_size, num_key_value_heads, 0, head_dim), dtype=np.float32)
                 onnx_inputs[f'past_key_values.{i}.value'] = np.zeros((batch_size, num_key_value_heads, 0, head_dim), dtype=np.float32)
        else:
            for i, (key, value) in enumerate(zip(past_key_values[::2], past_key_values[1::2])):
                onnx_inputs[f'past_key_values.{i}.key'] = key
                onnx_inputs[f'past_key_values.{i}.value'] = value

        outputs = session.run(None, onnx_inputs)
        logits = outputs[0]
        next_token_logits = logits[:, -1, :]

        if step > 0:
            for token_id in np.unique(total_generated_ids):
                if next_token_logits[0, token_id] > 0:
                    next_token_logits[0, token_id] /= repetition_penalty
                else:
                    next_token_logits[0, token_id] *= repetition_penalty

        next_token_id = np.argmax(next_token_logits, axis=-1).reshape(-1, 1)
        total_generated_ids = np.concatenate([total_generated_ids, next_token_id], axis=1)
        attention_mask = np.concatenate([attention_mask, np.ones((attention_mask.shape[0], 1), dtype=np.int64)], axis=1)
        past_key_values = outputs[1:]

        if tokenizer.eos_token_id is not None and next_token_id[0, 0] == tokenizer.eos_token_id:
            break

    end_time = time.time()
    full_text = tokenizer.batch_decode(total_generated_ids, skip_special_tokens=True)[0]
    result_text = full_text.split("assistant")[-1].strip()
    
    parsed_result = parse_simple_result(result_text)
    elapsed_time = end_time - start_time

    return parsed_result, elapsed_time

def main():
    global tokenizer
    
    onnx_model_path = "./HyperCLOVAX-SEED-onnx/model.onnx"
    print(f"=== ONNX 모델 로드: {onnx_model_path} ===\n")

    session = ort.InferenceSession(onnx_model_path)
    
    model_name = "naver-hyperclovax/HyperCLOVAX-SEED-Text-Instruct-0.5B"
    tokenizer = AutoTokenizer.from_pretrained(model_name)
    config = AutoConfig.from_pretrained(model_name)
    
    # 테스트 케이스: (텍스트, 예상값, 설명)
    test_cases = [
        # 짧은 텍스트
        ("고객님, 신한은행입니다. 계좌에서 이상 거래 감지. 본인 확인이 필요합니다.", "피싱", "짧은-은행사칭"),
        ("주문하신 택배가 금일 오후 3~5시에 방문 예정입니다.", "정상", "짧은-배송안내"),
        
        # 긴 텍스트
        ("""어 네 선생님 저 신한은행 보안팀인데 선생님 계좌에 문제가 생겼어요. 
        지금 뭐 이상 거래가 계속 나타나고 있어서 지금 신속한 조치를 취해야 됩니다. 
        아 네 저도 그런데 어떤 거래가 있었어요? 어제 오전에 해외에서 50만 원 결제 시도가 
        있었는데 다행히 저희가 차단했어요. 근데 문제는 이건 여러 건이 있었다는 거예요. 
        아 그런데 저는 그런 거 안 했는데 그럼 어떻게 해야 되나요? 네 지금 바로 조치를 
        취해야 돼요. 선생님 폰에 신한은행 앱이 있으시죠? 네 있긴 한데... 좋아요 그럼 지금 
        앱을 켜셔서 설정 들어가셔서 보안 부분에 들어가 보세요. 어 네 여기 보이는데 여기 
        긴급 인증이라는 게 있어요. 네 맞아요. 거기 눌러보세요 그럼 QR 코드가 나올 거예요. 
        QR 코드가 나왔어요. 그거 카메라로 스캔해 보세요. 어... 스캔했는데 어떤 앱을 설치하라고 
        나왔어요. 네 맞습니다. 그게 신한은행 공식 보안 앱이에요. 설치를 눌러주세요.""", "피싱", "긴-은행사칭+앱설치"),
        
        ("""어 네 선생님 안녕하세요? 저 쿠팡 배송팀인데 선생님 오더 번호 12345번 배송 상황을 
        알려드리려고 전화했어요. 아 네 배송 받을 예정이었는데요. 네 현재 배송이 진행 중이고 
        오늘 오후 3시에서 5시 사이에 도착할 것 같아요. 아 그래요? 감사합니다. 
        혹시 배송 장소는 등록하신 주소 맞으신가요? 네 강남구 테헤란로 123 맞아요. 
        좋습니다. 그리고 만약에 오늘 못 받으시면 내일 오전 9시부터 다시 배송될 거고""", "정상", "긴-배송안내"),
    ]

    print("="*80)
    print("단순화된 피싱 탐지 시스템")
    print("="*80 + "\n")

    results = []
    for i, (text, expected, description) in enumerate(test_cases, 1):
        print(f"[테스트 {i}] {description}")
        print(f"📝 입력: {text[:50]}...")
        
        parsed_result, elapsed_time = detect_phishing_simple(session, config, text)
        
        is_correct = parsed_result["judgment"] == expected
        match_symbol = "✓" if is_correct else "✗"
        
        print(f"📋 모델 응답:")
        print(f"   판정: {parsed_result['judgment']}")
        print(f"   확률: {parsed_result['probability']}%")
        print(f"   이유: {parsed_result['reason']}")
        print(f"⏱️ 소요시간: {elapsed_time:.1f}초")
        print(f"✅ 예상: {expected} | 결과: {parsed_result['judgment']} {match_symbol}")
        print("-" * 80 + "\n")
        
        results.append({"correct": is_correct})

    correct_count = sum(1 for r in results if r["correct"])
    accuracy = (correct_count / len(results)) * 100
    print(f"📈 최종 정확도: {correct_count}/{len(results)} = {accuracy:.1f}%")

if __name__ == "__main__":
    main()
