# 파일명: 1_convert_exaone_optimum.py
import os
from optimum.exporters.onnx import main_export
import warnings

# 경고 무시
warnings.filterwarnings("ignore")

print("="*70)
print("EXAONE 4.0 1.2B 모델 → ONNX 변환 (Optimum 라이브러리 사용)")
print("이 스크립트는 Reshape 에러를 해결하기 위해 설계되었습니다.")
print("="*70)

# --- 설정 ---
MODEL_NAME = "LGAI-EXAONE/EXAONE-4.0-1.2B"
OUTPUT_DIR = "./exaone-onnx-optimum" # 최종 ONNX 모델이 저장될 디렉토리

# --- Hugging Face 토큰 ---
HF_TOKEN = input("\nHugging Face 액세스 토큰을 입력하세요 (비공개 모델의 경우 필요): ")
if not HF_TOKEN.strip():
    HF_TOKEN = None

# --- 변환 실행 ---
print(f"\n[1단계] ONNX 변환 시작...")
print(f"  - 모델: {MODEL_NAME}")
print(f"  - 출력 디렉토리: {OUTPUT_DIR}")
print("  - 이 과정은 모델 다운로드 및 변환으로 수 분 이상 소요될 수 있습니다.")

try:
    # optimum.exporters.onnx.main_export를 사용하여 변환
    # task="text-generation-with-past"는 LLM의 KV 캐시를 올바르게 처리하여 .generate() 메소드를 지원하게 함
    main_export(
        model_name_or_path=MODEL_NAME,
        output=OUTPUT_DIR,
        task="text-generation-with-past",
        use_auth_token=HF_TOKEN,
        trust_remote_code=True,
        opset=14,
        framework="pt"
    )
    print(f"\n✓ ONNX 변환 성공!")
    print(f"  - 모델이 '{OUTPUT_DIR}'에 성공적으로 저장되었습니다.")

except Exception as e:
    print(f"\n✗ ONNX 변환 실패: {e}")
    print("\n[문제 해결 가이드]")
    print("  1. 인터넷 연결을 확인하세요.")
    print("  2. Hugging Face 액세스 토큰이 올바른지 확인하세요.")
    print("  3. 라이브러리를 최신 버전으로 업그레이드 해보세요:")
    print("     pip install --upgrade optimum[onnxruntime-gpu] transformers")

print("\n" + "="*70)
print("변환 완료! 이제 `2_test_exaone_optimum.py`를 실행하여 모델을 테스트하세요.")
print("="*70)
