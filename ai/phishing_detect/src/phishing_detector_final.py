import os
import sys
import pickle
import json
import re
import torch
import numpy as np
from gensim.models.doc2vec import Doc2Vec
from sklearn.naive_bayes import GaussianNB
from transformers import AutoModelForCausalLM, AutoTokenizer, BitsAndBytesConfig
import argparse


# ===========================
# 설정 및 경로
# ===========================
DOC2VEC_MODEL_PATH = "doc2vec_phishing.model"
NB_CLASSIFIER_PATH = "nb_classifier.pkl"
KANANA_MODEL_PATH = r"C:\Users\SSAFY\Desktop\project\S13P31B104\ai\kanana_test\kanana-nano-2.1b-base-local"

MAX_INPUT_LENGTH = 4000  # 입력 텍스트 최대 길이
MIN_OUTPUT_LENGTH = 100   # 출력 최소 길이
MAX_OUTPUT_LENGTH = 200   # 출력 최대 길이


# ===========================
# Few-Shot 프롬프트 템플릿
# ===========================
PROMPT_TEMPLATE = """당신은 보이스 피싱 탐지 전문가입니다. 아래 텍스트가 보이스 피싱인지 최종 판정해주세요.

[보이스 피싱 특징]
- 검찰, 경찰, 금융감독원 등 공신력 있는 기관을 사칭합니다.
- "계좌 범죄 연루", "개인정보 유출" 등 심각한 위기 상황을 연출하여 심리적으로 압박합니다.
- 자금 이체나 금융 정보(비밀번호, 인증번호)를 요구합니다.

[1단계 기계학습 모델 분석 결과]
- 피싱 확률: {stage1_prob:.2f}%

[작업 지시]
위 1단계 분석 결과를 참고하여, 아래 텍스트를 최종적으로 판정하세요.
반드시 다음 형식으로 답변하세요:
"피싱 확률: XX.XX%. 이유: [구체적 이유와 특정 키워드]"

예시 1:
텍스트: "경찰청입니다. 귀하의 계좌가 범죄에 연루되어 조사가 필요합니다. 즉시 연락주세요."
출력: 피싱 확률: 98.50%. 이유: 경찰청 사칭, 계좌 범죄 연루 주장, 긴급 대응 요구 등 전형적인 보이스 피싱 패턴 확인됨.

예시 2:
텍스트: "안녕하세요, 내일 회의 시간 오후 3시로 변경되었습니다."
출력: 피싱 확률: 2.00%. 이유: 일상적인 업무 연락으로 금전 요구나 기관 사칭 없음. 정상 메시지로 판단됨.

예시 3:
텍스트: "금융감독원입니다. 고객님 명의 대출이 신청되었습니다. 본인 아닐 시 앱 설치 필요합니다."
출력: 피싱 확률: 95.75%. 이유: 금융감독원 사칭, 허위 대출 신청 알림, 출처 불명 앱 설치 유도로 피싱 의심 높음.

---
[분석할 텍스트]
{input_text}

[최종 판정]
"""


# ===========================
# 1단계: Doc2Vec + NB 모델 로드
# ===========================
def load_doc2vec_nb_models():
    """
    Doc2Vec 모델과 나이브 베이즈 분류기를 로드합니다.
    """
    try:
        if not os.path.exists(DOC2VEC_MODEL_PATH):
            raise FileNotFoundError(f"Doc2Vec 모델 파일을 찾을 수 없습니다: {DOC2VEC_MODEL_PATH}")
        if not os.path.exists(NB_CLASSIFIER_PATH):
            raise FileNotFoundError(f"NB 분류기 파일을 찾을 수 없습니다: {NB_CLASSIFIER_PATH}")
        
        doc2vec_model = Doc2Vec.load(DOC2VEC_MODEL_PATH)
        with open(NB_CLASSIFIER_PATH, 'rb') as f:
            nb_classifier = pickle.load(f)
        
        print("✅ 1단계 모델 로드 완료: Doc2Vec + Naive Bayes")
        return doc2vec_model, nb_classifier
    except Exception as e:
        print(f"🛑 오류: 1단계 모델 로드 실패 - {e}")
        sys.exit(1)


def predict_with_doc2vec_nb(text, doc2vec_model, nb_classifier):
    """
    1단계: Doc2Vec + Naive Bayes를 사용하여 피싱 확률 예측
    
    :param text: 입력 텍스트
    :return: 피싱 확률 (0~100%)
    """
    try:
        # 텍스트를 벡터로 변환
        vector = doc2vec_model.infer_vector(text.split())
        vector = vector.reshape(1, -1)
        
        # 예측 확률 (클래스 1이 피싱인 경우)
        proba = nb_classifier.predict_proba(vector)[0]
        
        # 클래스 1(피싱)의 확률을 퍼센트로 반환
        phishing_prob = proba[1] * 100 if len(proba) > 1 else proba[0] * 100
        
        return phishing_prob
    except Exception as e:
        print(f"⚠️ 경고: 1단계 예측 중 오류 발생 - {e}. 기본값 50% 사용.")
        return 50.0


# ===========================
# 2단계: Kanana 모델 로드
# ===========================
def load_kanana_model(quantize_mode=None):
    """
    Kanana 모델과 토크나이저를 로드합니다.
    
    :param quantize_mode: '4bit' 또는 '8bit' 또는 None
    :return: model, tokenizer, device
    """
    try:
        if not os.path.exists(KANANA_MODEL_PATH):
            raise FileNotFoundError(f"Kanana 모델 폴더를 찾을 수 없습니다: {KANANA_MODEL_PATH}")
        
        device = "cuda" if torch.cuda.is_available() else "cpu"
        print(f"사용 디바이스: {device}")
        
        quantization_config = None
        dtype = torch.bfloat16
        
        if quantize_mode == '8bit':
            print("🔥 8-bit 양자화 활성화")
            quantization_config = BitsAndBytesConfig(load_in_8bit=True)
            dtype = torch.float16
        elif quantize_mode == '4bit':
            print("🔥 4-bit 양자화 활성화")
            quantization_config = BitsAndBytesConfig(
                load_in_4bit=True,
                bnb_4bit_compute_dtype=torch.bfloat16,
                bnb_4bit_quant_type="nf4",
                bnb_4bit_use_double_quant=True,
            )
        
        model = AutoModelForCausalLM.from_pretrained(
            KANANA_MODEL_PATH,
            quantization_config=quantization_config,
            dtype=dtype,
            trust_remote_code=True,
            device_map="auto",
        )
        
        tokenizer = AutoTokenizer.from_pretrained(KANANA_MODEL_PATH)
        if tokenizer.pad_token is None:
            tokenizer.pad_token = tokenizer.eos_token
        
        print("✅ 2단계 모델 로드 완료: Kanana")
        return model, tokenizer, device
    except Exception as e:
        print(f"🛑 오류: Kanana 모델 로드 실패 - {e}")
        sys.exit(1)


def predict_with_kanana(text, stage1_prob, model, tokenizer, device):
    """
    2단계: Kanana를 사용하여 최종 피싱 판정
    
    :param text: 입력 텍스트
    :param stage1_prob: 1단계 예측 확률
    :return: 최종 판정 문자열 (확률 + 이유)
    """
    try:
        # Few-shot 프롬프트 생성
        prompt = PROMPT_TEMPLATE.format(stage1_prob=stage1_prob, input_text=text[:3500])  # 안전 여유분
        
        # 토크나이징
        input_ids = tokenizer(prompt, return_tensors="pt", truncation=True, max_length=2048)["input_ids"].to(device)
        
        # 생성
        model.eval()
        with torch.no_grad():
            output = model.generate(
                input_ids,
                max_new_tokens=150,
                do_sample=True,
                top_k=50,
                temperature=0.7,
                eos_token_id=tokenizer.eos_token_id,
                pad_token_id=tokenizer.pad_token_id
            )
        
        # 디코딩
        full_output = tokenizer.decode(output[0], skip_special_tokens=True)
        
        # "[최종 판정]" 이후 텍스트 추출
        if "[최종 판정]" in full_output:
            result = full_output.split("[최종 판정]")[-1].strip()
        else:
            result = full_output.split("[분석할 텍스트]")[-1].strip()
        
        # 출력 길이 제한 (100~200자)
        result = result[:MAX_OUTPUT_LENGTH] if len(result) > MAX_OUTPUT_LENGTH else result
        
        return result
    except Exception as e:
        print(f"⚠️ 경고: Kanana 예측 중 오류 발생 - {e}")
        return f"피싱 확률: {stage1_prob:.2f}%. 이유: 분석 중 오류 발생."


# ===========================
# 최종 통합 함수
# ===========================
def final_phishing_detection(text, doc2vec_model, nb_classifier, kanana_model, tokenizer, device):
    """
    1단계와 2단계를 순차적으로 실행하여 최종 피싱 판정을 수행합니다.
    
    :param text: 입력 텍스트 (최대 4000자)
    :return: 최종 판정 결과 문자열
    """
    # 입력 검증
    if not text or len(text.strip()) == 0:
        return "오류: 입력 텍스트가 비어있습니다."
    
    if len(text) > MAX_INPUT_LENGTH:
        print(f"⚠️ 경고: 입력 텍스트가 {MAX_INPUT_LENGTH}자를 초과하여 자동으로 잘립니다.")
        text = text[:MAX_INPUT_LENGTH]
    
    print(f"\n{'='*60}")
    print(f"입력 텍스트: {text[:100]}...")
    print(f"{'='*60}\n")
    
    # 1단계: Doc2Vec + NB 예측
    print("--- 1단계: Doc2Vec + Naive Bayes 분석 시작 ---")
    stage1_prob = predict_with_doc2vec_nb(text, doc2vec_model, nb_classifier)
    print(f"1단계 결과: 피싱 확률 {stage1_prob:.2f}%\n")
    
    # 2단계: Kanana 최종 판정
    print("--- 2단계: Kanana 모델 최종 판정 시작 ---")
    final_result = predict_with_kanana(text, stage1_prob, kanana_model, tokenizer, device)
    print(f"2단계 결과:\n{final_result}\n")
    
    print(f"{'='*60}")
    print("✅ 최종 판정 완료")
    print(f"{'='*60}\n")
    
    return final_result


# ===========================
# 메인 실행 부분
# ===========================
def main(quantize_mode=None):
    """
    메인 함수: 모델 로드 후 테스트 수행
    """
    print("="*60)
    print("보이스 피싱 탐지 시스템 (2단계 통합)")
    print("="*60)
    
    # 모델 로드
    doc2vec_model, nb_classifier = load_doc2vec_nb_models()
    kanana_model, tokenizer, device = load_kanana_model(quantize_mode)
    
    # 테스트 케이스
    test_texts = [
        "고객님, 신한은행입니다. 고객님의 계좌에서 이상 해외 거래가 감지되어 본인 확인이 필요합니다. 아래 링크를 클릭하여 인증을 완료해주세요.",
        "엄마, 나 폰 액정 깨져서 수리 맡겼어. 보험 처리 때문에 그런데 100만원만 이쪽으로 먼저 보내줄 수 있어?",
        "오늘 저녁 7시에 스터디룸 예약했습니다. 잊지 말고 시간 맞춰서 오세요!",
    ]
    
    for i, text in enumerate(test_texts, 1):
        print(f"\n\n[테스트 케이스 {i}]")
        result = final_phishing_detection(text, doc2vec_model, nb_classifier, kanana_model, tokenizer, device)
        print(f"\n최종 출력:\n{result}\n")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="보이스 피싱 탐지 시스템 (Doc2Vec+NB → Kanana)")
    parser.add_argument("--quantize", type=str, choices=['8bit', '4bit'], default=None,
                        help="Kanana 모델 양자화 모드")
    args = parser.parse_args()
    
    main(quantize_mode=args.quantize)
