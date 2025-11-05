import os
import json
import onnx
import torch
import pickle
from skl2onnx import convert_sklearn
from skl2onnx.common.data_types import StringTensorType, FloatTensorType
from transformers import AutoTokenizer

# Optimum 라이브러리를 사용하여 ONNX 변환 및 양자화를 수행합니다.
from optimum.onnxruntime import ORTModelForCausalLM, ORTQuantizer
from optimum.onnxruntime.configuration import AutoQuantizationConfig


def setup_model_directories():
    """모델 디렉토리 구조 생성"""
    os.makedirs("models/1stage", exist_ok=True)
    os.makedirs("models/2stage_quantized", exist_ok=True) # 양자화된 모델 저장 경로
    os.makedirs("assets", exist_ok=True)
    print("✓ 모델 디렉토리 생성 완료")


def convert_tfidf_nb_to_onnx():
    """
    1단계 모델 (TF-IDF + NB)을 ONNX로 변환
    """
    print("="*70)
    print("1단계 모델 (TF-IDF + NB) → ONNX 변환")
    print("="*70)

    # 이 파일을 실행하기 전에 'tfidf_vectorizer.pkl'와 'nb_classifier_tfidf.pkl' 파일이
    # 스크립트와 동일한 디렉토리에 있어야 합니다.
    if not os.path.exists("tfidf_vectorizer.pkl") or not os.path.exists("nb_classifier_tfidf.pkl"):
        print("⚠️  오류: 'tfidf_vectorizer.pkl' 또는 'nb_classifier_tfidf.pkl' 파일이 없습니다.")
        print("     1단계 모델 학습을 먼저 완료해주세요.")
        return

    # 1. TF-IDF 벡터라이저 로드
    print("\n[1/4] TF-IDF 벡터라이저 로드 중...")
    with open("tfidf_vectorizer.pkl", 'rb') as f:
        tfidf_vectorizer = pickle.load(f)

    # 2. Naive Bayes 분류기 로드
    print("[2/4] Naive Bayes 분류기 로드 중...")
    with open("nb_classifier_tfidf.pkl", 'rb') as f:
        nb_classifier = pickle.load(f)

    # 3. 어휘 사전 추출 및 저장
    print("[3/4] 어휘 사전 저장 중...")
    feature_names = tfidf_vectorizer.get_feature_names_out()
    vocabulary = {name: idx for idx, name in enumerate(feature_names)}

    with open("models/1stage/vocabulary.json", 'w', encoding='utf-8') as f:
        json.dump(vocabulary, f, ensure_ascii=False, indent=2)

    print(f"   - 어휘 크기: {len(vocabulary)} 단어")
    print(f"   - 파일: models/1stage/vocabulary.json")

    # 4. ONNX 변환
    print("[4/4] ONNX 변환 중...")
    try:
        # TF-IDF 벡터라이저 ONNX 변환
        initial_type_tfidf = [('string_input', StringTensorType([None, 1]))]
        onnx_tfidf = convert_sklearn(
            tfidf_vectorizer,
            initial_types=initial_type_tfidf,
            target_opset=12
        )
        onnx.save_model(onnx_tfidf, "models/1stage/tfidf_vectorizer.onnx")
        print("   ✓ TF-IDF ONNX 저장 완료: models/1stage/tfidf_vectorizer.onnx")

        # NB 분류기 ONNX 변환
        initial_type_nb = [('float_input', FloatTensorType([None, len(vocabulary)]))]
        onnx_nb = convert_sklearn(
            nb_classifier,
            initial_types=initial_type_nb,
            target_opset=12
        )
        onnx.save_model(onnx_nb, "models/1stage/nb_classifier.onnx")
        print("   ✓ NB ONNX 저장 완료: models/1stage/nb_classifier.onnx")

    except Exception as e:
        print(f"   ⚠️ ONNX 변환 실패: {e}")
        raise e

    print("\n✅ 1단계 모델 변환 완료!")
    print("-"*70)


def convert_kanana_to_onnx_and_quantize():
    """
    2단계 모델 (Kanana 2.1B)을 ONNX로 변환하고 8-bit 양자화 수행
    """
    print("="*70)
    print("2단계 모델 (Kanana 2.1B) → ONNX 변환 및 양자화 (by Optimum)")
    print("="*70)

    KANANA_MODEL_PATH = r"C:\Users\SSAFY\Desktop\project\S13P31B104\ai\kanana_test\kanana-nano-2.1b-base-local"
    ONNX_TEMP_DIR = "models/2stage_onnx_temp" # 변환 중간 파일을 저장할 임시 디렉토리
    QUANTIZED_OUTPUT_DIR = "models/2stage_quantized"

    os.makedirs(ONNX_TEMP_DIR, exist_ok=True)
    os.makedirs(QUANTIZED_OUTPUT_DIR, exist_ok=True)

    # 1. Optimum을 사용하여 모델을 ONNX 형식으로 변환
    print("\n[1/3] Optimum을 사용하여 모델을 ONNX 형식으로 변환 중...")
    try:
        # export=True 옵션으로 ONNX 변환을 수행합니다.
        # 이 과정에서 use_cache=False가 자동으로 처리되어 DynamicCache 오류를 방지합니다.
        model = ORTModelForCausalLM.from_pretrained(
            KANANA_MODEL_PATH,
            export=True,
            trust_remote_code=True,
        )
        model.save_pretrained(ONNX_TEMP_DIR)
        
        tokenizer = AutoTokenizer.from_pretrained(KANANA_MODEL_PATH)
        tokenizer.save_pretrained(QUANTIZED_OUTPUT_DIR) # 최종 경로에 토크나이저 저장

        print(f"   ✓ ONNX 임시 모델 저장 완료: {ONNX_TEMP_DIR}")

    except Exception as e:
        print(f"   ⚠️ ONNX 변환 실패: {e}")
        raise e

    # 2. ONNX 모델 8-bit 동적 양자화
    print("\n[2/3] ONNX 모델을 8-bit로 양자화 중...")
    try:
        quantizer = ORTQuantizer.from_pretrained(ONNX_TEMP_DIR)
        
        # 8-bit 동적 양자화 설정 (ARM64 CPU에 최적화된 옵션 사용)
        dqconfig = AutoQuantizationConfig.arm64(is_static=False, per_channel=False)
        
        # 양자화 수행 및 최종 경로에 저장
        quantizer.quantize(
            save_dir=QUANTIZED_OUTPUT_DIR,
            quantization_config=dqconfig,
        )
        print(f"   ✓ 양자화된 모델 저장 완료: {QUANTIZED_OUTPUT_DIR}")

    except Exception as e:
        print(f"   ⚠️ ONNX 양자화 실패: {e}")
        raise e
    
    # 3. 임시 파일 정리 및 정보 저장
    print("\n[3/3] 최종 정리 및 정보 파일 저장 중...")
    # 임시 ONNX 모델 디렉토리 삭제
    import shutil
    shutil.rmtree(ONNX_TEMP_DIR)
    print(f"   ✓ 임시 디렉토리 삭제 완료: {ONNX_TEMP_DIR}")

    # 모델 정보 파일 저장
    model_info = {
        "model_name": "kanana-nano-2.1b",
        "framework": "ONNX",
        "quantization": "8-bit dynamic (arm64)",
    }
    with open(os.path.join(QUANTIZED_OUTPUT_DIR, "model_info.json"), 'w') as f:
        json.dump(model_info, f, indent=2)
    print(f"   ✓ 모델 정보 저장 완료: {os.path.join(QUANTIZED_OUTPUT_DIR, 'model_info.json')}")

    print("\n✅ 2단계 모델 변환 및 양자화 완료!")
    print("-"*70)


def save_prompt_template():
    """프롬프트 템플릿 저장"""
    prompt_template = """당신은 보이스 피싱 탐지 전문가입니다. 아래 정보를 기반으로 피싱 여부를 최종 판정하세요.

[보이스 피싱 특징]
- 공신력 있는 기관(경찰, 검찰, 금융감독원 등) 사칭
- 위기 상황 연출(계좌 범죄 연루, 개인정보 유출 등)
- 자금 이체 또는 금융 정보 요구

[1단계 의심 단어]
{attention_words}

[텍스트]
{input_text}

[작업 지시]
정확히 다음 형식으로만 답변하세요:
결과: [피싱/정상]
신뢰도: [0~100의 숫자]%
이유: [구체적 이유 (50자 이내)]

[답변]
"""
    with open("assets/prompt_template.txt", 'w', encoding='utf-8') as f:
        f.write(prompt_template)
    print("✓ 프롬프트 템플릿 저장 완료")


def save_configuration():
    """최종 설정 파일 저장"""
    config = {
        "app_version": "1.0.0",
        "model_version": "v1.1-onnx",
        "stage1": {
            "type": "TF-IDF + Naive Bayes (ONNX)",
            "files": [
                "models/1stage/tfidf_vectorizer.onnx",
                "models/1stage/nb_classifier.onnx",
                "models/1stage/vocabulary.json"
            ]
        },
        "stage2": {
            "type": "Kanana 2.1B LLM (ONNX)",
            "quantization": "8-bit dynamic",
            "path": "models/2stage_quantized",
            "files": [
                "model_quantized.onnx",
                "config.json",
                "tokenizer.json",
                "special_tokens_map.json",
                "tokenizer_config.json",
                "model_info.json"
            ]
        },
        "inference": {
            "max_input_length": 4000,
            "max_output_length": 100,
            "stage1_weight": 0.3,
            "stage2_weight": 0.7,
            "phishing_threshold": 50.0
        }
    }
    with open("assets/model_config.json", 'w', encoding='utf-8') as f:
        json.dump(config, f, indent=2, ensure_ascii=False)
    print("✓ 설정 파일 저장 완료: assets/model_config.json")


def main():
    """메인 변환 함수"""
    print("="*70)
    print("안드로이드 포팅용 모델 변환 및 양자화 스크립트")
    print("="*70)

    # 1. 디렉토리 생성
    setup_model_directories()

    # 2. 1단계 모델 변환 (Scikit-learn -> ONNX)
    try:
        convert_tfidf_nb_to_onnx()
    except Exception as e:
        print(f"\n❌ 1단계 변환 중 심각한 오류 발생: {e}")

    # 3. 2단계 모델 변환 (PyTorch -> ONNX -> Quantized ONNX)
    try:
        convert_kanana_to_onnx_and_quantize()
    except Exception as e:
        print(f"\n❌ 2단계 변환 중 심각한 오류 발생: {e}")

    # 4. 프롬프트 템플릿 저장
    save_prompt_template()

    # 5. 최종 설정 파일 저장
    save_configuration()

    print("\n" + "="*70)
    print("✅ 모든 변환 작업 완료!")
    print("="*70)
    print("\n생성된 최종 파일 구조:")
    print(" 📂 models")
    print(" ┃ 📂 1stage")
    print(" ┃ ┃ ┣ 📜 tfidf_vectorizer.onnx")
    print(" ┃ ┃ ┣ 📜 nb_classifier.onnx")
    print(" ┃ ┃ ┗ 📜 vocabulary.json")
    print(" ┗ 📂 2stage_quantized")
    print(" ┃ ┣ 📜 model_quantized.onnx  (핵심 모델 파일)")
    print(" ┃ ┣ 📜 config.json")
    print(" ┃ ┣ 📜 tokenizer.json")
    print(" ┃ ┗ ... (기타 토크나이저 및 정보 파일)")
    print(" 📂 assets")
    print(" ┃ ┣ 📜 prompt_template.txt")
    print(" ┗ ┗ 📜 model_config.json")


if __name__ == "__main__":
    main()
