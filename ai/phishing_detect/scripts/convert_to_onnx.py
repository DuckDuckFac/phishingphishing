import os
from optimum.onnxruntime import ORTModelForCausalLM
from transformers import AutoTokenizer

def convert_model_to_onnx():
    # 1. 원본 PyTorch 모델이 저장된 상대 경로
    pytorch_model_path = "./kanana-nano-2.1b-base-local"

    # 2. 변환된 ONNX 모델을 저장할 새로운 상대 경로
    onnx_save_path = "./kanana-nano-2.1b-onnx"
    
    print(f"--- 1. 원본 모델 로드 시작: {os.path.abspath(pytorch_model_path)} ---")
    
    try:
        # from_pretrained가 상대 경로를 잘 인식하도록 local_files_only=True 추가
        model = ORTModelForCausalLM.from_pretrained(
            pytorch_model_path, 
            export=True,
            local_files_only=True 
        )
        tokenizer = AutoTokenizer.from_pretrained(
            pytorch_model_path,
            local_files_only=True
        )

        print("--- 2. ONNX 모델 변환 완료 ---")

        model.save_pretrained(onnx_save_path)
        tokenizer.save_pretrained(onnx_save_path)
        
        print(f"✅ ONNX 모델이 성공적으로 저장되었습니다: {os.path.abspath(onnx_save_path)}")

    except Exception as e:
        print(f"\n❌ 오류가 발생했습니다: {e}")

if __name__ == "__main__":
    convert_model_to_onnx()
