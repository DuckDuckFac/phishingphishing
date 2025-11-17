from optimum.onnxruntime import ORTQuantizer
from optimum.onnxruntime.configuration import AutoQuantizationConfig
import os

# 원본 ONNX 모델이 있는 디렉터리
model_dir = "C:/Users/SSAFY/Desktop/clovax_finetuning/onnx/float32"

# ★★★ 양자화된 모델을 저장할 '새로운 폴더' 경로 ★★★
quantized_model_dir = f"{model_dir}/onnx_quantized"

# 폴더가 없으면 생성
os.makedirs(quantized_model_dir, exist_ok=True)

print(f"ONNX 모델 양자화를 시작합니다...\n결과 저장 폴더: {quantized_model_dir}")

try:
    # 1. ORTQuantizer 생성
    quantizer = ORTQuantizer.from_pretrained(model_dir)

    # 2. 양자화 설정 정의
    qconfig = AutoQuantizationConfig.avx512_vnni(is_static=False, per_channel=False)

    # 3. 양자화 실행 (저장 경로를 '파일'이 아닌 '폴더'로 지정)
    quantizer.quantize(
        save_dir=quantized_model_dir,
        quantization_config=qconfig,
    )
    
    print(f"\n✅ 양자화 성공! 결과가 '{quantized_model_dir}' 폴더에 저장되었습니다.")
    print("이제 'test_onnx_8bit.py' 파일을 실행하여 성능을 테스트하세요.")

except Exception as e:
    print(f"\n❌ 양자화 중 오류 발생: {e}")
