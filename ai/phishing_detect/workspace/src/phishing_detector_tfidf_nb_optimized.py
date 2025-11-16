import os
import sys
import pickle
import json
import re
import torch
import numpy as np
import psutil
import time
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

MAX_INPUT_LENGTH = 4000
MAX_OUTPUT_LENGTH = 100
TOP_KEYWORDS_COUNT = 5
PROMPT_MAX_LENGTH = 3500
TEXT_IN_PROMPT_LENGTH = 2000

# 가중치 설정
STAGE1_WEIGHT = 0.3  # 1단계: 30%
STAGE2_WEIGHT = 0.7  # 2단계: 70%
PHISHING_THRESHOLD = 50.0  # 50% 이상이면 피싱


# ===========================
# 메모리 및 시간 측정 클래스
# ===========================
class PerformanceMetrics:
    """성능 지표 (메모리, 시간) 측정 클래스"""
    
    def __init__(self):
        self.process = psutil.Process()
        self.device = "cuda" if torch.cuda.is_available() else "cpu"
        
        # 시간 측정
        self.stage1_start_time = None
        self.stage1_end_time = None
        self.stage2_start_time = None
        self.stage2_end_time = None
        self.total_start_time = None
        self.total_end_time = None
        
        # 메모리 측정
        self.memory_at_start = None
        self.memory_at_stage1 = None
        self.memory_at_stage2 = None
        self.memory_at_end = None
        
        # GPU 메모리 (CUDA 사용 시)
        self.gpu_memory_allocated = None
        self.gpu_memory_reserved = None
    
    def get_memory_usage(self):
        """현재 메모리 사용량 (MB) 반환"""
        memory_info = self.process.memory_info()
        memory_mb = memory_info.rss / 1024 / 1024
        return memory_mb
    
    def get_gpu_memory_usage(self):
        """GPU 메모리 사용량 반환"""
        if torch.cuda.is_available():
            return {
                "allocated_mb": torch.cuda.memory_allocated() / 1024 / 1024,
                "reserved_mb": torch.cuda.memory_reserved() / 1024 / 1024,
                "max_allocated_mb": torch.cuda.max_memory_allocated() / 1024 / 1024
            }
        return None
    
    def start_total_measurement(self):
        """전체 판정 시간 측정 시작"""
        torch.cuda.reset_peak_memory_stats() if torch.cuda.is_available() else None
        self.memory_at_start = self.get_memory_usage()
        self.total_start_time = time.time()
    
    def start_stage1_measurement(self):
        """1단계 측정 시작"""
        self.stage1_start_time = time.time()
    
    def end_stage1_measurement(self):
        """1단계 측정 종료"""
        self.stage1_end_time = time.time()
        self.memory_at_stage1 = self.get_memory_usage()
    
    def start_stage2_measurement(self):
        """2단계 측정 시작"""
        self.stage2_start_time = time.time()
    
    def end_stage2_measurement(self):
        """2단계 측정 종료"""
        self.stage2_end_time = time.time()
        self.memory_at_stage2 = self.get_memory_usage()
    
    def end_total_measurement(self):
        """전체 측정 종료"""
        self.total_end_time = time.time()
        self.memory_at_end = self.get_memory_usage()
        self.gpu_memory_allocated = self.get_gpu_memory_usage()
    
    def get_stage1_time(self):
        """1단계 소요 시간 (초)"""
        if self.stage1_start_time and self.stage1_end_time:
            return self.stage1_end_time - self.stage1_start_time
        return 0
    
    def get_stage2_time(self):
        """2단계 소요 시간 (초)"""
        if self.stage2_start_time and self.stage2_end_time:
            return self.stage2_end_time - self.stage2_start_time
        return 0
    
    def get_total_time(self):
        """전체 소요 시간 (초)"""
        if self.total_start_time and self.total_end_time:
            return self.total_end_time - self.total_start_time
        return 0
    
    def get_memory_delta(self):
        """메모리 변화량 (MB)"""
        if self.memory_at_start and self.memory_at_end:
            return self.memory_at_end - self.memory_at_start
        return 0
    
    def get_summary(self):
        """성능 요약"""
        return {
            "device": self.device,
            "stage1_time_sec": round(self.get_stage1_time(), 3),
            "stage2_time_sec": round(self.get_stage2_time(), 3),
            "total_time_sec": round(self.get_total_time(), 3),
            "memory_start_mb": round(self.memory_at_start, 2) if self.memory_at_start else None,
            "memory_end_mb": round(self.memory_at_end, 2) if self.memory_at_end else None,
            "memory_delta_mb": round(self.get_memory_delta(), 2),
            "gpu_allocated_mb": round(self.gpu_memory_allocated["allocated_mb"], 2) if self.gpu_memory_allocated else None,
            "gpu_reserved_mb": round(self.gpu_memory_allocated["reserved_mb"], 2) if self.gpu_memory_allocated else None,
            "gpu_max_allocated_mb": round(self.gpu_memory_allocated["max_allocated_mb"], 2) if self.gpu_memory_allocated else None,
        }


# ===========================
# 개선된 Few-Shot 프롬프트 템플릿
# ===========================
PROMPT_TEMPLATE = """당신은 보이스 피싱 탐지 전문가입니다. 아래 정보를 기반으로 피싱 여부를 최종 판정하세요.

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
    TF-IDF + NB에서 입력 텍스트의 피싱 의심 단어를 추출합니다.
    """
    try:
        text_tfidf = tfidf_vectorizer.transform([text])
        nonzero_indices = text_tfidf.nonzero()[1]
        feature_names = tfidf_vectorizer.get_feature_names_out()
        
        phishing_log_prob = nb_classifier.feature_log_prob_[1]
        normal_log_prob = nb_classifier.feature_log_prob_[0]
        phishing_scores = phishing_log_prob - normal_log_prob
        
        word_scores = []
        for idx in nonzero_indices:
            word = feature_names[idx]
            score = phishing_scores[idx]
            tfidf_weight = text_tfidf[0, idx]
            final_score = score * tfidf_weight
            word_scores.append((word, score, final_score))
        
        word_scores.sort(key=lambda x: x[2], reverse=True)
        top_words = [word for word, _, _ in word_scores[:top_k]]
        
        return top_words
    except Exception as e:
        print(f"⚠️ 경고: 주의 단어 추출 중 오류 - {e}")
        return []


def predict_with_tfidf_nb(text, tfidf_vectorizer, nb_classifier):
    """
    1단계: TF-IDF + Naive Bayes를 사용하여 피싱 확률 예측
    """
    try:
        text_tfidf = tfidf_vectorizer.transform([text])
        proba = nb_classifier.predict_proba(text_tfidf)[0]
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


def parse_kanana_output(output_text):
    """
    Kanana의 출력을 파싱하여 결과, 신뢰도, 이유를 추출합니다.
    """
    result_dict = {
        "결과": None,
        "신뢰도": None,
        "이유": None
    }
    
    try:
        result_match = re.search(r'결과\s*:\s*(피싱|정상)', output_text)
        confidence_match = re.search(r'신뢰도\s*:\s*(\d+)\s*%', output_text)
        reason_match = re.search(r'이유\s*:\s*(.+?)(?:\n|$)', output_text)
        
        if result_match:
            result_dict["결과"] = result_match.group(1)
        
        if confidence_match:
            result_dict["신뢰도"] = int(confidence_match.group(1))
        
        if reason_match:
            reason = reason_match.group(1).strip()
            if len(reason) > 50:
                reason = reason[:50] + "..."
            result_dict["이유"] = reason
    except Exception as e:
        print(f"⚠️ 파싱 오류: {e}")
    
    return result_dict


def predict_with_kanana(text, attention_words, model, tokenizer, device):
    """
    2단계: Kanana를 사용하여 피싱 판정
    """
    try:
        if attention_words:
            attention_words_str = ", ".join(attention_words)
        else:
            attention_words_str = "(없음)"
        
        prompt = PROMPT_TEMPLATE.format(
            attention_words=attention_words_str,
            input_text=text[:TEXT_IN_PROMPT_LENGTH]
        )
        
        print(f"[디버그] 프롬프트 길이: {len(prompt)} 문자")
        
        tokenized = tokenizer(
            prompt,
            return_tensors="pt",
            truncation=True,
            max_length=PROMPT_MAX_LENGTH
        )
        input_ids = tokenized["input_ids"].to(device)
        
        prompt_token_count = input_ids.shape[1]
        print(f"[디버그] 프롬프트 토큰 수: {prompt_token_count} / {PROMPT_MAX_LENGTH}")
        
        model.eval()
        with torch.no_grad():
            output = model.generate(
                input_ids,
                max_new_tokens=80,
                do_sample=False,
                temperature=0.3,
                top_k=10,
                eos_token_id=tokenizer.eos_token_id,
                pad_token_id=tokenizer.pad_token_id
            )
        
        full_output = tokenizer.decode(output[0], skip_special_tokens=True)
        
        if "[답변]" in full_output:
            result_text = full_output.split("[답변]")[-1].strip()
        else:
            result_text = full_output[-150:].strip()
        
        print(f"[디버그] 모델 원본 출력: {result_text}")
        
        parsed_result = parse_kanana_output(result_text)
        
        return parsed_result
    except Exception as e:
        print(f"⚠️ 경고: Kanana 예측 중 오류 발생 - {e}")
        return {
            "결과": "오류",
            "신뢰도": 0,
            "이유": "분석 중 오류 발생"
        }


# ===========================
# 최종 판정 함수 (가중 평균)
# ===========================
def calculate_final_verdict(stage1_prob, stage2_confidence):
    """
    1단계와 2단계의 가중 평균을 계산하여 최종 판정을 결정합니다.
    
    공식: 최종_확률 = (1단계_확률 × 0.3) + (2단계_확률 × 0.7)
    
    :param stage1_prob: 1단계 TF-IDF + NB 피싱 확률
    :param stage2_confidence: 2단계 Kanana 신뢰도
    :return: {최종확률, 최종결과}
    """
    # 가중 평균 계산
    final_prob = (stage1_prob * STAGE1_WEIGHT) + (stage2_confidence * STAGE2_WEIGHT)
    
    # 50% 기준으로 피싱/정상 판정
    final_result = "피싱" if final_prob >= PHISHING_THRESHOLD else "정상"
    
    return {
        "final_prob": round(final_prob, 2),
        "final_result": final_result,
        "calculation": f"({stage1_prob:.1f}% × {STAGE1_WEIGHT}) + ({stage2_confidence}% × {STAGE2_WEIGHT}) = {final_prob:.2f}%"
    }


# ===========================
# 최종 통합 함수
# ===========================
def final_phishing_detection(text, tfidf_vectorizer, nb_classifier, kanana_model, tokenizer, device, metrics):
    """
    1단계(TF-IDF + NB)와 2단계(Kanana)를 순차적으로 실행하여 가중 평균으로 최종 판정합니다.
    """
    # 입력 검증
    if not text or len(text.strip()) == 0:
        return {
            "결과": "오류",
            "신뢰도": 0,
            "이유": "입력 텍스트가 비어있습니다.",
            "최종_확률": 0,
            "최종_결과": "오류",
            "판정_방식": "오류"
        }
    
    if len(text) > MAX_INPUT_LENGTH:
        print(f"⚠️ 경고: 입력 텍스트가 {MAX_INPUT_LENGTH}자를 초과하여 자동으로 잘립니다.")
        text = text[:MAX_INPUT_LENGTH]
    
    # 전체 판정 시간 측정 시작
    metrics.start_total_measurement()
    
    print(f"\n{'='*70}")
    print(f"📝 입력 텍스트 (길이: {len(text)}자): {text[:80]}...")
    print(f"{'='*70}\n")
    
    # === 1단계: TF-IDF + NB 분석 ===
    print("--- 1단계: TF-IDF + Naive Bayes 분석 ---")
    metrics.start_stage1_measurement()
    
    stage1_prob = predict_with_tfidf_nb(text, tfidf_vectorizer, nb_classifier)
    print(f"1단계 피싱 확률: {stage1_prob:.2f}%")
    
    attention_words = extract_attention_words(text, tfidf_vectorizer, nb_classifier, TOP_KEYWORDS_COUNT)
    
    if attention_words:
        print(f"의심 단어: {', '.join(attention_words)}")
    else:
        print("의심 단어: (없음)")
    
    metrics.end_stage1_measurement()
    print()
    
    # === 2단계: Kanana 최종 판정 ===
    print("--- 2단계: Kanana 최종 판정 ---")
    metrics.start_stage2_measurement()
    print("분석 중...\n")
    
    kanana_result = predict_with_kanana(
        text,
        attention_words,
        kanana_model,
        tokenizer,
        device
    )
    
    metrics.end_stage2_measurement()
    
    # 2단계 신뢰도 추출 (기본값 50)
    stage2_confidence = kanana_result.get("신뢰도", 50) if kanana_result.get("신뢰도") is not None else 50
    
    print(f"2단계 신뢰도: {stage2_confidence}%")
    print()
    
    # === 최종 판정: 가중 평균 계산 ===
    print("--- 최종 판정: 가중 평균 계산 ---")
    verdict = calculate_final_verdict(stage1_prob, stage2_confidence)
    
    print(f"계산식: {verdict['calculation']}")
    print(f"최종 피싱 확률: {verdict['final_prob']}%")
    print(f"최종 결과: {verdict['final_result']}")
    
    metrics.end_total_measurement()
    
    print(f"\n{'='*70}")
    print("✅ 최종 판정 완료")
    print(f"{'='*70}\n")
    
    # 최종 결과 구성
    final_result = {
        "결과": verdict['final_result'],
        "신뢰도": verdict['final_prob'],
        "이유": kanana_result.get("이유", "판정 완료"),
        "최종_확률": verdict['final_prob'],
        "최종_결과": verdict['final_result'],
        "판정_방식": f"1단계({stage1_prob:.1f}%) × 30% + 2단계({stage2_confidence}%) × 70% = {verdict['final_prob']}%"
    }
    
    print("📊 최종 결과:")
    print(f"  결과: {final_result['결과']}")
    print(f"  신뢰도: {final_result['신뢰도']}%")
    print(f"  이유: {final_result['이유']}\n")
    
    return final_result


# ===========================
# 메인 실행 부분
# ===========================
def main(quantize_mode=None):
    """
    메인 함수: 모델 로드 후 테스트 수행
    """
    print("="*70)
    print("🔍 보이스 피싱 탐지 시스템 (가중 평균 최종 판정)")
    print("="*70)
    print(f"판정 방식: 1단계(30%) + 2단계(70%) → 50% 이상 피싱")
    print("1단계: TF-IDF + Naive Bayes (의심 단어 추출)")
    print("2단계: Kanana Few-shot (의심 단어 기반 판정)\n")
    
    # 모델 로드
    tfidf_vectorizer, nb_classifier = load_tfidf_nb_models()
    kanana_model, tokenizer, device = load_kanana_model(quantize_mode)
    
    print("\n" + "="*70 + "\n")
    
    # 성능 측정 객체 생성
    metrics = PerformanceMetrics()
    
    # 테스트 케이스
    test_texts = [
        "고객님, 신한은행입니다. 고객님의 계좌에서 이상 해외 거래가 감지되어 본인 확인이 필요합니다. 즉시 비밀번호를 확인해 주세요.",
        "엄마, 나 폰 액정 깨져서 수리 맡겼어. 보험 처리 때문에 그런데 100만원만 이쪽으로 먼저 보내줄 수 있어? 확인하고 바로 줄게.",
        "오늘 저녁 7시에 스터디룸 예약했습니다. 잊지 말고 시간 맞춰서 오세요!",
        "경찰청 사이버 수사팀입니다. 귀하의 명의 대포통장이 금융사기 범죄에 사용된 정황이 포착되었습니다. 조속한 대응을 위해 앱을 설치해 주세요.",
    ]
    
    results = []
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
            device,
            metrics
        )
        results.append({
            "테스트 번호": i,
            "입력": text[:50] + "...",
            "결과": result
        })
    
    # === 최종 요약 ===
    print("\n" + "="*70)
    print("📋 최종 요약 (가중 평균 판정 기준)")
    print("="*70)
    
    for r in results:
        print(f"\n[테스트 {r['테스트 번호']}]")
        print(f"  입력: {r['입력']}")
        print(f"  최종 결과: {r['결과']['최종_결과']}")
        print(f"  최종 확률: {r['결과']['최종_확률']}%")
        print(f"  이유: {r['결과']['이유']}")
        print(f"  판정 방식: {r['결과']['판정_방식']}")
    
    # === 성능 메트릭 ===
    print(f"\n{'-'*70}")
    print("⚙️ 성능 메트릭 (마지막 판정 기준)")
    print(f"{'-'*70}")
    
    summary = metrics.get_summary()
    
    print(f"\n📊 소요 시간:")
    print(f"  1단계 (TF-IDF + NB): {summary['stage1_time_sec']:.3f}초")
    print(f"  2단계 (Kanana):     {summary['stage2_time_sec']:.3f}초")
    print(f"  총 소요 시간:       {summary['total_time_sec']:.3f}초")
    
    print(f"\n💾 메모리 사용량 (RAM):")
    print(f"  시작 시:            {summary['memory_start_mb']:.2f} MB")
    print(f"  종료 시:            {summary['memory_end_mb']:.2f} MB")
    print(f"  메모리 변화:        {summary['memory_delta_mb']:+.2f} MB")
    
    if summary['gpu_allocated_mb'] is not None:
        print(f"\n🎮 메모리 사용량 (GPU):")
        print(f"  할당됨 (Allocated): {summary['gpu_allocated_mb']:.2f} MB")
        print(f"  예약됨 (Reserved):  {summary['gpu_reserved_mb']:.2f} MB")
        print(f"  최대 사용량:        {summary['gpu_max_allocated_mb']:.2f} MB")
    
    print(f"\n🖥️ 실행 환경:")
    print(f"  Device: {summary['device'].upper()}")
    print(f"  Quantization: {'4-bit' if quantize_mode == '4bit' else '8-bit' if quantize_mode == '8bit' else 'None'}")
    
    print(f"\n🎯 판정 기준:")
    print(f"  1단계 가중치: {STAGE1_WEIGHT * 100}%")
    print(f"  2단계 가중치: {STAGE2_WEIGHT * 100}%")
    print(f"  피싱 판정 임계값: {PHISHING_THRESHOLD}%")
    
    print(f"\n{'='*70}")
    print("✅ 분석 완료")
    print(f"{'='*70}\n")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(
        description="보이스 피싱 탐지 시스템 (가중 평균 최종 판정)"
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
