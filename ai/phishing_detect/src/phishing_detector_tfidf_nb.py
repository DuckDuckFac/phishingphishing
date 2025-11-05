import os
import sys
import pickle
import json
import re
import torch
import numpy as np
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.naive_bayes import MultinomialNB
from transformers import AutoModelForCausalLM, AutoTokenizer, BitsAndBytesConfig
import argparse


# ===========================
# 설정 및 경로
# ===========================
TFIDF_VECTORIZER_PATH = "tfidf_vectorizer.pkl"
NB_CLASSIFIER_PATH = "nb_classifier_tfidf.pkl"
KANANA_MODEL_PATH = r"C:\Users\SSAFY\Desktop\project\S13P31B104\ai\kanana_test\kanana-nano-2.1b-base-local"

MAX_INPUT_LENGTH = 4000  # 입력 텍스트 최대 길이
MAX_OUTPUT_LENGTH = 200  # 출력 최대 길이
TOP_KEYWORDS_COUNT = 5   # 추출할 상위 주의 단어 개수


# ===========================
# Few-Shot 프롬프트 템플릿 (TF-IDF 기반)
# ===========================
PROMPT_TEMPLATE = """당신은 보이스 피싱 탐지 전문가입니다. 아래 정보를 바탕으로 최종 판정을 내리세요.

[보이스 피싱 특징]
- 검찰, 경찰, 금융감독원 등 공신력 있는 기관을 사칭합니다.
- "계좌 범죄 연루", "개인정보 유출" 등 심각한 위기 상황을 연출합니다.
- 자금 이체나 금융 정보(비밀번호, 인증번호)를 요구합니다.

[1단계 기계학습 분석 (TF-IDF + Naive Bayes)]
- 피싱 확률: {stage1_prob:.2f}%
- 탐지된 주의 단어: {attention_words}

[원본 텍스트]
{input_text}

[작업 지시]
위의 1단계 분석 결과와 원본 텍스트를 종합하여 최종 판정하세요.
반드시 다음 형식으로 답변하세요 (100~200자):
"피싱 확률: XX.XX%. 이유: [구체적 이유와 특정 단어]"

예시 1:
분석: "피싱 확률: 95.50%. 주의 단어: 경찰청, 계좌, 범죄, 조사, 즉시"
텍스트: "경찰청입니다. 귀하의 계좌가 범죄에 연루되어 조사가 필요합니다. 즉시 연락주세요."
출력: 피싱 확률: 97.20%. 이유: 경찰청 사칭, 계좌 범죄 연루, 긴급 대응 요구 등 피싱 패턴 확인.

예시 2:
분석: "피싱 확률: 3.10%. 주의 단어: (없음)"
텍스트: "안녕하세요, 내일 회의 시간 오후 3시로 변경되었습니다."
출력: 피싱 확률: 2.50%. 이유: 금전 요구나 기관 사칭 없음. 정상 업무 연락으로 판단됨.

---
[최종 판정]
"""


# ===========================
# 1단계: TF-IDF + NB 모델 로드
# ===========================
def load_tfidf_nb_models():
    """
    TF-IDF 벡터라이저와 Naive Bayes 분류기를 로드합니다.
    """
    try:
        if not os.path.exists(TFIDF_VECTORIZER_PATH):
            raise FileNotFoundError(f"TF-IDF 벡터라이저 파일을 찾을 수 없습니다: {TFIDF_VECTORIZER_PATH}")
        if not os.path.exists(NB_CLASSIFIER_PATH):
            raise FileNotFoundError(f"NB 분류기 파일을 찾을 수 없습니다: {NB_CLASSIFIER_PATH}")
        
        with open(TFIDF_VECTORIZER_PATH, 'rb') as f:
            tfidf_vectorizer = pickle.load(f)
        with open(NB_CLASSIFIER_PATH, 'rb') as f:
            nb_classifier = pickle.load(f)
        
        print("✅ 1단계 모델 로드 완료: TF-IDF + Naive Bayes")
        return tfidf_vectorizer, nb_classifier
    except Exception as e:
        print(f"🛑 오류: 1단계 모델 로드 실패 - {e}")
        sys.exit(1)


def extract_attention_words(text, tfidf_vectorizer, nb_classifier, top_k=TOP_KEYWORDS_COUNT):
    """
    TF-IDF + NB에서 입력 텍스트의 피싱 주의 단어를 추출합니다.
    
    :param text: 입력 텍스트
    :param tfidf_vectorizer: TF-IDF 벡터라이저
    :param nb_classifier: Naive Bayes 분류기
    :param top_k: 추출할 상위 주의 단어 개수
    :return: 주의 단어 리스트, 단어별 피싱 점수 딕셔너리
    """
    try:
        # 텍스트를 TF-IDF 벡터로 변환
        text_tfidf = tfidf_vectorizer.transform([text])
        
        # 벡터의 비영 인덱스(등장한 단어들) 가져오기
        nonzero_indices = text_tfidf.nonzero()[1]
        
        # 학습된 모든 단어 가져오기
        feature_names = tfidf_vectorizer.get_feature_names_out()
        
        # Naive Bayes의 각 클래스별 로그 확률
        # feature_log_prob_: shape = (n_classes, n_features)
        # [0]: 정상(0), [1]: 피싱(1)
        phishing_log_prob = nb_classifier.feature_log_prob_[1]
        normal_log_prob = nb_classifier.feature_log_prob_[0]
        
        # 각 단어의 피싱 점수 계산 (피싱 확률 - 정상 확률)
        # 높을수록 피싱일 때 더 많이 나타나는 단어
        phishing_scores = phishing_log_prob - normal_log_prob
        
        # 텍스트에 등장한 단어 중 피싱 점수가 높은 단어들 추출
        word_scores = []
        for idx in nonzero_indices:
            word = feature_names[idx]
            score = phishing_scores[idx]
            # TF-IDF 가중치도 고려 (등장 빈도/중요도)
            tfidf_weight = text_tfidf[0, idx]
            # 최종 점수 = 피싱 특성 점수 * TF-IDF 가중치
            final_score = score * tfidf_weight
            word_scores.append((word, score, final_score))
        
        # 최종 점수 기준으로 정렬 (내림차순)
        word_scores.sort(key=lambda x: x[2], reverse=True)
        
        # 상위 top_k개 추출
        top_words = [word for word, _, _ in word_scores[:top_k]]
        word_score_dict = {word: score for word, score, _ in word_scores}
        
        return top_words, word_score_dict
    except Exception as e:
        print(f"⚠️ 경고: 주의 단어 추출 중 오류 - {e}")
        return [], {}


def predict_with_tfidf_nb(text, tfidf_vectorizer, nb_classifier):
    """
    1단계: TF-IDF + Naive Bayes를 사용하여 피싱 확률 예측
    
    :param text: 입력 텍스트
    :return: 피싱 확률 (0~100%)
    """
    try:
        # 텍스트를 TF-IDF 벡터로 변환
        text_tfidf = tfidf_vectorizer.transform([text])
        
        # 예측 확률
        proba = nb_classifier.predict_proba(text_tfidf)[0]
        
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


def predict_with_kanana(text, stage1_prob, attention_words, model, tokenizer, device):
    """
    2단계: Kanana를 사용하여 최종 피싱 판정
    (1단계에서 추출한 주의 단어와 피싱 확률 기반)
    
    :param text: 원본 입력 텍스트
    :param stage1_prob: 1단계 예측 확률
    :param attention_words: 추출된 주의 단어 리스트
    :return: 최종 판정 문자열
    """
    try:
        # 주의 단어 포맷팅
        if attention_words:
            attention_words_str = ", ".join(attention_words)
        else:
            attention_words_str = "(없음)"
        
        # Few-shot 프롬프트 생성
        prompt = PROMPT_TEMPLATE.format(
            stage1_prob=stage1_prob,
            attention_words=attention_words_str,
            input_text=text[:1500]  # 프롬프트 길이 제한
        )
        
        # 토크나이징
        input_ids = tokenizer(
            prompt,
            return_tensors="pt",
            truncation=True,
            max_length=2048
        )["input_ids"].to(device)
        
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
            result = full_output[-250:].strip()
        
        # 출력 길이 제한 (100~200자)
        if len(result) > MAX_OUTPUT_LENGTH:
            result = result[:MAX_OUTPUT_LENGTH].rsplit(' ', 1)[0] + "."
        
        return result
    except Exception as e:
        print(f"⚠️ 경고: Kanana 예측 중 오류 발생 - {e}")
        return f"피싱 확률: {stage1_prob:.2f}%. 이유: 분석 중 오류 발생으로 1단계 결과 반영."


# ===========================
# 최종 통합 함수
# ===========================
def final_phishing_detection(text, tfidf_vectorizer, nb_classifier, kanana_model, tokenizer, device):
    """
    1단계(TF-IDF + NB)와 2단계(Kanana)를 순차적으로 실행합니다.
    
    :param text: 입력 텍스트 (최대 4000자)
    :return: 최종 판정 결과 문자열
    """
    # 입력 검증
    if not text or len(text.strip()) == 0:
        return "오류: 입력 텍스트가 비어있습니다."
    
    if len(text) > MAX_INPUT_LENGTH:
        print(f"⚠️ 경고: 입력 텍스트가 {MAX_INPUT_LENGTH}자를 초과하여 자동으로 잘립니다.")
        text = text[:MAX_INPUT_LENGTH]
    
    print(f"\n{'='*70}")
    print(f"📝 입력 텍스트: {text[:80]}...")
    print(f"{'='*70}\n")
    
    # === 1단계: TF-IDF + NB 분석 ===
    print("--- 1단계: TF-IDF + Naive Bayes 분석 ---")
    
    # 피싱 확률 예측
    stage1_prob = predict_with_tfidf_nb(text, tfidf_vectorizer, nb_classifier)
    print(f"피싱 확률: {stage1_prob:.2f}%")
    
    # 주의 단어 추출
    attention_words, word_scores = extract_attention_words(text, tfidf_vectorizer, nb_classifier, TOP_KEYWORDS_COUNT)
    
    if attention_words:
        print(f"탐지된 주의 단어: {', '.join(attention_words)}")
    else:
        print("탐지된 주의 단어: (없음)")
    
    print()
    
    # === 2단계: Kanana 최종 판정 ===
    print("--- 2단계: Kanana 최종 판정 (1단계 결과 기반) ---")
    print("분석 중...\n")
    
    final_result = predict_with_kanana(
        text,
        stage1_prob,
        attention_words,
        kanana_model,
        tokenizer,
        device
    )
    
    print(f"{'='*70}")
    print("✅ 최종 판정 완료")
    print(f"{'='*70}\n")
    print("📊 최종 결과:")
    print(f"{final_result}\n")
    
    return final_result


# ===========================
# 메인 실행 부분
# ===========================
def main(quantize_mode=None):
    """
    메인 함수: 모델 로드 후 테스트 수행
    """
    print("="*70)
    print("🔍 보이스 피싱 탐지 시스템 (TF-IDF + NB → Kanana)")
    print("="*70)
    print("1단계: TF-IDF + Naive Bayes (데이터 기반 주의 단어 추출)")
    print("2단계: Kanana Few-shot (1단계 결과 + 원본 텍스트 기반)\n")
    
    # 모델 로드
    tfidf_vectorizer, nb_classifier = load_tfidf_nb_models()
    kanana_model, tokenizer, device = load_kanana_model(quantize_mode)
    
    print("\n" + "="*70 + "\n")
    
    # 테스트 케이스
    test_texts = [
        "고객님, 신한은행입니다. 고객님의 계좌에서 이상 해외 거래가 감지되어 본인 확인이 필요합니다. 즉시 비밀번호를 확인해 주세요.",
        "엄마, 나 폰 액정 깨져서 수리 맡겼어. 보험 처리 때문에 그런데 100만원만 이쪽으로 먼저 보내줄 수 있어? 확인하고 바로 줄게.",
        "오늘 저녁 7시에 스터디룸 예약했습니다. 잊지 말고 시간 맞춰서 오세요!",
        "경찰청 사이버 수사팀입니다. 귀하의 명의 대포통장이 금융사기 범죄에 사용된 정황이 포착되었습니다. 조속한 대응을 위해 앱을 설치해 주세요.",
    ]
    
    for i, text in enumerate(test_texts, 1):
        print(f"\n{'#'*70}")
        print(f"테스트 케이스 {i}")
        print(f"{'#'*70}")
        result = final_phishing_detection(
            text,
            tfidf_vectorizer,
            nb_classifier,
            kanana_model,
            tokenizer,
            device
        )


if __name__ == "__main__":
    parser = argparse.ArgumentParser(
        description="보이스 피싱 탐지 시스템 (TF-IDF + NB 기반)"
    )
    parser.add_argument(
        "--quantize",
        type=str,
        choices=['8bit', '4bit'],
        default=None,
        help="Kanana 모델 양자화 모드"
    )
    args = parser.parse_args()
    
    main(quantize_mode=args.quantize)
