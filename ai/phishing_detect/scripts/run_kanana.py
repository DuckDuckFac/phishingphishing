import torch
from transformers import AutoModelForCausalLM, AutoTokenizer, BitsAndBytesConfig
import time
import argparse
import os
from dotenv import load_dotenv

# 실행 스크립트
# python run_kanana.py
# python run_kanana.py --quantize 8bit
# python run_kanana.py --quantize 4bit

# --- .env 파일에서 환경 변수 로드 ---
load_dotenv() # 2. .env 파일을 읽어 환경 변수로 설정

# --- 환경 변수에서 토큰 가져오기 ---
HF_TOKEN = os.getenv("HF_TOKEN") # 3. os.getenv를 사용해 토큰을 변수에 할당


def run_kanana_model(quantize_mode: str = None):
    """
    Kanana 모델을 로드하고, 선택적으로 양자화를 적용하여 텍스트를 생성하는 함수
    :param quantize_mode: '8bit', '4bit' 또는 None
    """
    if HF_TOKEN == "your_huggingface_token_here":
        print("🛑 오류: 코드를 실행하기 전에 HF_TOKEN 변수에 자신의 Hugging Face 액세스 토큰을 입력해주세요.")
        return

    print("--- 1. 환경 및 디바이스 확인 ---")
    
    if torch.cuda.is_available():
        device = "cuda"
        print(f"✅ CUDA를 사용할 수 있습니다. GPU: {torch.cuda.get_device_name(0)}\n")
    else:
        device = "cpu"
        if quantize_mode:
            print(f"⚠️ 경고: 양자화는 CUDA가 필요하지만, 현재 CPU로 실행됩니다. 양자화를 비활성화합니다.")
            quantize_mode = None
        print("CPU로 실행합니다.\n")


    # model_name = "kakaocorp/kanana-nano-2.1b-base"
    model_name = "./kanana-nano-2.1b-base-local"  # 로컬 경로로 변경
    
    quantization_config = None
    torch_dtype = torch.bfloat16
    
    if quantize_mode == '8bit':
        print("🔥 8-bit 양자화 모드를 활성화합니다.")
        quantization_config = BitsAndBytesConfig(load_in_8bit=True)
        torch_dtype = torch.float16
        
    elif quantize_mode == '4bit':
        print("🔥 4-bit 양자화 모드를 활성화합니다.")
        quantization_config = BitsAndBytesConfig(
            load_in_4bit=True,
            bnb_4bit_compute_dtype=torch.bfloat16,
            bnb_4bit_quant_type="nf4",
            bnb_4bit_use_double_quant=True,
        )

    try:
        print("--- 2. 모델 및 토크나이저 다운로드 (인증 시도) ---")
        
        # --- 2단계: from_pretrained 호출 시 token 인자 추가 ---
        model = AutoModelForCausalLM.from_pretrained(
            model_name,
            quantization_config=quantization_config,
            torch_dtype=torch_dtype,
            trust_remote_code=True,
            device_map="auto",
            token=HF_TOKEN  # 인증 토큰 사용
        )

        tokenizer = AutoTokenizer.from_pretrained(
            model_name, 
            padding_side="left", 
            token=HF_TOKEN # 인증 토큰 사용
        )
        tokenizer.pad_token = tokenizer.eos_token
        print("✅ 모델 및 토크나이저 로드 완료!\n")
        
        # 이하 코드는 이전과 동일합니다.
        print("--- 3. 텍스트 생성 시작 ---")
        prompt = "대한민국의 수도는 어디인가요? 그리고 그곳의 특징은 "
        
        input_ids = tokenizer(prompt, return_tensors="pt")["input_ids"].to(model.device)

        model.eval()
        start_time = time.time()
        with torch.no_grad():
            output = model.generate(input_ids, max_new_tokens=50, do_sample=True, top_k=50)
        end_time = time.time()
        print(f"✅ 텍스트 생성 완료! (소요 시간: {end_time - start_time:.2f}초)\n")
        
        print("--- 4. 생성된 결과 ---")
        decoded = tokenizer.decode(output[0], skip_special_tokens=True)
        print(f"결과: {decoded}")

    except Exception as e:
        print(f"\n오류가 발생했습니다: {e}")

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Kanana 모델을 양자화 옵션과 함께 실행합니다.")
    parser.add_argument("--quantize", type=str, choices=['8bit', '4bit'], default=None,
                        help="양자화 모드를 선택합니다: '8bit' 또는 '4bit'")
    args = parser.parse_args()
    
    run_kanana_model(quantize_mode=args.quantize)
