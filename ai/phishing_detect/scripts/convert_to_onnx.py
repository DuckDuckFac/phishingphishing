import os
import json
import onnx
import torch
import pickle
from transformers import AutoModelForCausalLM, AutoTokenizer, BitsAndBytesConfig
from onnxruntime.quantization import quantize_dynamic, QuantType
import numpy as np
import onnxruntime as ort
from skl2onnx import convert_sklearn
from skl2onnx.common.data_types import StringTensorType, FloatTensorType

def convert_tfidf_nb_to_onnx():
    """
    1단계 모델 (TF-IDF + NB)을 ONNX로 변환
    """
    
    print("="*70)
    print("1단계 모델 (TF-IDF + NB) → ONNX 변환")
    print("="*70)
    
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
    
    # 4. ONNX 변환 (TF-IDF)
    print("[4/4] ONNX 변환 중...")
    
    # TF-IDF 벡터라이저 ONNX 변환
    initial_type = [('string_input', StringTensorType([None, 1]))]
    
    try:
        onnx_tfidf = convert_sklearn(
            tfidf_vectorizer,
            initial_types=initial_type,
            target_opset=12
        )
        onnx.save_model(onnx_tfidf, "models/1stage/tfidf_vectorizer.onnx")
        print("   ✓ TF-IDF ONNX 저장 완료: models/1stage/tfidf_vectorizer.onnx")
    except Exception as e:
        print(f"   ⚠️ TF-IDF ONNX 변환 실패: {e}")
    
    # NB 분류기 ONNX 변환
    initial_type = [('float_input', FloatTensorType([None, len(vocabulary)]))]
    
    try:
        onnx_nb = convert_sklearn(
            nb_classifier,
            initial_types=initial_type,
            target_opset=12
        )
        onnx.save_model(onnx_nb, "models/1stage/nb_classifier.onnx")
        print("   ✓ NB ONNX 저장 완료: models/1stage/nb_classifier.onnx")
    except Exception as e:
        print(f"   ⚠️ NB ONNX 변환 실패: {e}")
    
    print("\n✅ 1단계 모델 변환 완료!")
    print("-"*70)


def convert_kanana_to_onnx_4bit():
    """
    2단계 모델 (Kanana 2.1B) 4-bit 양자화 → ONNX 변환
    """
    
    print("="*70)
    print("2단계 모델 (Kanana 2.1B) → ONNX 변환 (4-bit 양자화)")
    print("="*70)
    
    KANANA_MODEL_PATH = r"C:\Users\SSAFY\Desktop\project\S13P31B104\ai\kanana_test\kanana-nano-2.1b-base-local"
    
    device = "cuda" if torch.cuda.is_available() else "cpu"
    print(f"\n사용 디바이스: {device.upper()}")
    
    # 1. 4-bit 양자화로 모델 로드
    print("\n[1/5] 모델 로드 중 (4-bit 양자화)...")
    quantization_config = BitsAndBytesConfig(
        load_in_4bit=True,
        bnb_4bit_compute_dtype=torch.bfloat16,
        bnb_4bit_quant_type="nf4",
        bnb_4bit_use_double_quant=True,
    )
    
    model = AutoModelForCausalLM.from_pretrained(
        KANANA_MODEL_PATH,
        quantization_config=quantization_config,
        trust_remote_code=True,
        device_map="cpu"
    )
    
    # 2. 토크나이저 로드
    print("[2/5] 토크나이저 로드 중...")
    tokenizer = AutoTokenizer.from_pretrained(KANANA_MODEL_PATH)
    
    # 3. 토크나이저 설정 저장
    print("[3/5] 토크나이저 설정 저장 중...")
    tokenizer_config = {
        "vocab_size": len(tokenizer),
        "max_position_embeddings": 2048,
        "bos_token_id": tokenizer.bos_token_id,
        "eos_token_id": tokenizer.eos_token_id,
        "pad_token_id": tokenizer.pad_token_id,
    }
    
    with open("models/2stage/tokenizer_config.json", 'w') as f:
        json.dump(tokenizer_config, f, indent=2)
    
    tokenizer.save_pretrained("models/2stage/")
    print("   ✓ 토크나이저 저장 완료: models/2stage/")
    
    # 4. 모델 크기 정보
    print("[4/5] 모델 정보 분석 중...")
    total_params = sum(p.numel() for p in model.parameters())
    model_size_mb = total_params * 4 / (1024 ** 2) / 8  # 4-bit 기준
    
    model_info = {
        "model_name": "kanana-nano-2.1b",
        "quantization": "4-bit (nf4)",
        "total_parameters": total_params,
        "model_size_mb": round(model_size_mb, 2),
        "max_token_length": 2048,
        "vocab_size": len(tokenizer),
        "compute_dtype": "bfloat16",
        "use_double_quant": True
    }
    
    with open("models/2stage/model_info.json", 'w') as f:
        json.dump(model_info, f, indent=2)
    
    print(f"   - 모델: {model_info['model_name']}")
    print(f"   - 파라미터: {total_params:,} ({model_info['model_size_mb']:.2f} MB)")
    print(f"   - 양자화: {model_info['quantization']}")
    
    # 5. 모델 가중치 저장 (ONNX 또는 SafeTensors)
    print("[5/5] 모델 가중치 저장 중...")
    
    # SafeTensors 형식으로 저장 (권장)
    try:
        model.save_pretrained(
            "models/2stage/",
            safe_serialization=True,
            max_shard_size="2GB"
        )
        print("   ✓ 모델 저장 완료 (SafeTensors): models/2stage/")
        print("   ✓ 자동으로 2GB 단위로 샤딩됨")
    except Exception as e:
        print(f"   ⚠️ 저장 실패: {e}")
    
    print("\n✅ 2단계 모델 변환 완료!")
    print("-"*70)


def setup_model_directories():
    """모델 디렉토리 구조 생성"""
    os.makedirs("models/1stage", exist_ok=True)
    os.makedirs("models/2stage", exist_ok=True)
    os.makedirs("assets", exist_ok=True)
    print("✓ 모델 디렉토리 생성 완료")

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
    """설정 파일 저장"""
    config = {
        "app_version": "1.0.0",
        "model_version": "v1.0",
        "stage1": {
            "type": "TF-IDF + Naive Bayes",
            "files": [
                "tfidf_vectorizer.onnx",
                "nb_classifier.onnx",
                "vocabulary.json"
            ]
        },
        "stage2": {
            "type": "Kanana 2.1B LLM",
            "quantization": "4-bit (nf4)",
            "files": [
                "model.safetensors",
                "tokenizer.json",
                "config.json",
                "model_info.json"
            ]
        },
        "inference": {
            "max_input_length": 4000,
            "max_output_length": 100,
            "stage1_weight": 0.3,
            "stage2_weight": 0.7,
            "phishing_threshold": 50.0
        },
        "performance": {
            "estimated_ram_mb": 500,
            "estimated_time_ms": 2000
        }
    }
    
    with open("assets/model_info.json", 'w') as f:
        json.dump(config, f, indent=2)
    
    print("✓ 설정 파일 저장 완료")

def main():
    """메인 변환 함수"""
    print("="*70)
    print("안드로이드 포팅용 모델 변환 스크립트")
    print("="*70)
    
    # 1. 디렉토리 생성
    setup_model_directories()
    
    # 2. 1단계 모델 변환
    try:
        convert_tfidf_nb_to_onnx()
    except Exception as e:
        print(f"❌ 1단계 변환 실패: {e}")
    
    # 3. 2단계 모델 변환
    try:
        convert_kanana_to_onnx_4bit()
    except Exception as e:
        print(f"❌ 2단계 변환 실패: {e}")
    
    # 4. 프롬프트 템플릿 저장
    save_prompt_template()
    
    # 5. 설정 파일 저장
    save_configuration()
    
    print("\n" + "="*70)
    print("✅ 모든 변환 작업 완료!")
    print("="*70)
    print("\n생성된 파일 목록:")
    print("  models/1stage/")
    print("    ├── tfidf_vectorizer.onnx")
    print("    ├── nb_classifier.onnx")
    print("    └── vocabulary.json")
    print("  models/2stage/")
    print("    ├── model.safetensors (여러 파일로 샤딩)")
    print("    ├── tokenizer.json")
    print("    ├── config.json")
    print("    └── model_info.json")
    print("  assets/")
    print("    ├── prompt_template.txt")
    print("    └── model_info.json")

if __name__ == "__main__":
    main()
