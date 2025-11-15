import torch
from transformers import AutoModelForCausalLM, AutoTokenizer
import torch.onnx

# 1. 모델 및 토크나이저 다운로드
print("모델 및 토크나이저 다운로드 중...")
model_name = "naver-hyperclovax/HyperCLOVAX-SEED-Text-Instruct-0.5B"
model = AutoModelForCausalLM.from_pretrained(model_name, torch_dtype=torch.float32)
tokenizer = AutoTokenizer.from_pretrained(model_name)

# 모델을 eval 모드로 설정
model.eval()

# 2. 더미 입력 생성 (모델 그래프 추론용)
print("더미 입력 생성 중...")
dummy_input_text = "안녕하세요"
dummy_inputs = tokenizer(dummy_input_text, return_tensors="pt", padding=True, truncation=True, max_length=512)

input_ids = dummy_inputs["input_ids"]
attention_mask = dummy_inputs.get("attention_mask", torch.ones_like(input_ids))

print(f"Input IDs shape: {input_ids.shape}")
print(f"Attention mask shape: {attention_mask.shape}")

# 3. ONNX로 변환
print("ONNX 변환 중...")
onnx_model_path = "./HyperCLOVAX-SEED-0.5B/HyperCLOVAX-SEED-0.5B.onnx"

try:
    with torch.no_grad():
        torch.onnx.export(
            model,
            (input_ids, attention_mask),
            onnx_model_path,
            input_names=["input_ids", "attention_mask"],
            output_names=["logits"],
            opset_version=17,  # ONNX opset 버전 (17 이상 권장)
            dynamic_axes={
                "input_ids": {0: "batch_size", 1: "seq_length"},
                "attention_mask": {0: "batch_size", 1: "seq_length"},
                "logits": {0: "batch_size", 1: "seq_length"}
            },
            verbose=True,
            do_constant_folding=True
        )
    print(f"ONNX 변환 완료: {onnx_model_path}")
except Exception as e:
    print(f"ONNX 변환 중 에러 발생: {e}")
    print("이 모델의 특정 연산이 ONNX에서 지원되지 않을 수 있습니다.")

# 4. 변환된 ONNX 모델 검증 (옵션)
print("\nONNX 모델 검증 중...")
try:
    import onnx
    onnx_model = onnx.load(onnx_model_path)
    onnx.checker.check_model(onnx_model)
    print("ONNX 모델 검증 성공!")
except Exception as e:
    print(f"ONNX 모델 검증 실패: {e}")
