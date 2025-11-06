import json
import pandas as pd
import pickle
import os
from sklearn.model_selection import train_test_split
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.naive_bayes import MultinomialNB
from sklearn.metrics import confusion_matrix, classification_report, accuracy_score, precision_score, recall_score, f1_score
import numpy as np


def train_and_evaluate_tfidf_nb(file_path):
    """
    주어진 경로의 JSON 데이터를 사용하여 TF-IDF + Naive Bayes 모델을 학습하고 평가합니다.
    
    :param file_path: 전처리된 데이터셋의 JSON 파일 경로
    """
    print("="*70)
    print("TF-IDF + Naive Bayes 모델 학습")
    print("="*70)
    
    # ===========================
    # 1단계: 데이터 로드
    # ===========================
    print("\n--- 1단계: 데이터 로드 ---")
    try:
        with open(file_path, 'r', encoding='utf-8') as f:
            data = json.load(f)
        df = pd.DataFrame(data)
        print(f"✅ 데이터 로드 완료. 총 {len(df)}개의 데이터.")
        print(f"   - 피싱 (1): {(df['label'] == 1).sum()}개")
        print(f"   - 정상 (0): {(df['label'] == 0).sum()}개")
    except FileNotFoundError:
        print(f"🛑 오류: 파일을 찾을 수 없습니다. 경로를 확인해주세요: {file_path}")
        return
    except Exception as e:
        print(f"🛑 오류: 데이터 로드 실패 - {e}")
        return
    
    # ===========================
    # 2단계: 데이터 전처리 및 분리
    # ===========================
    print("\n--- 2단계: 데이터 전처리 및 분리 ---")
    
    X = df['transcript'].values
    y = df['label'].values
    
    # Train/Test split (80% 학습, 20% 테스트)
    X_train, X_test, y_train, y_test = train_test_split(
        X, y, 
        test_size=0.2, 
        random_state=42, 
        stratify=y
    )
    
    print(f"✅ 데이터 분리 완료")
    print(f"   - 학습 데이터: {len(X_train)}개 (80%)")
    print(f"   - 테스트 데이터: {len(X_test)}개 (20%)")
    
    # ===========================
    # 3단계: TF-IDF 벡터화
    # ===========================
    print("\n--- 3단계: TF-IDF 벡터화 ---")
    
    # TF-IDF 벡터라이저 설정
    # max_features: 상위 5000개의 가장 빈번한 단어만 사용
    # max_df: 문서의 85% 이상에 나타나는 단어 제외 (너무 일반적인 단어)
    # min_df: 2개 이상의 문서에 나타나는 단어만 포함
    # ngram_range: (1,2) = 단어와 단어 조합 모두 고려
    tfidf_vectorizer = TfidfVectorizer(
        max_features=5000,
        max_df=0.85,
        min_df=2,
        ngram_range=(1, 2),
        lowercase=True,
        stop_words=None  # 한글 처리이므로 기본 stop_words 미사용
    )
    
    print("TF-IDF 벡터라이저 설정:")
    print(f"   - max_features: 5000")
    print(f"   - max_df: 0.85 (상위 85% 제외)")
    print(f"   - min_df: 2 (최소 2개 문서에 나타남)")
    print(f"   - ngram_range: (1, 2) (단어+2-gram)")
    
    # 학습 데이터로 TF-IDF 학습
    print("\n   학습 데이터로 벡터화 진행 중...")
    X_train_tfidf = tfidf_vectorizer.fit_transform(X_train)
    print(f"✅ 학습 데이터 벡터화 완료")
    print(f"   - 벡터 형태: {X_train_tfidf.shape}")
    print(f"   - 추출된 특성(단어) 수: {len(tfidf_vectorizer.get_feature_names_out())}")
    
    # 테스트 데이터 벡터화
    print("\n   테스트 데이터로 벡터화 진행 중...")
    X_test_tfidf = tfidf_vectorizer.transform(X_test)
    print(f"✅ 테스트 데이터 벡터화 완료")
    print(f"   - 벡터 형태: {X_test_tfidf.shape}")
    
    # ===========================
    # 4단계: Naive Bayes 분류기 학습
    # ===========================
    print("\n--- 4단계: Naive Bayes 분류기 학습 ---")
    
    nb_classifier = MultinomialNB(alpha=1.0)  # alpha: 라플라스 스무딩
    print("   Naive Bayes 분류기 학습 중...")
    nb_classifier.fit(X_train_tfidf, y_train)
    print("✅ Naive Bayes 분류기 학습 완료")
    
    # ===========================
    # 5단계: 모델 평가
    # ===========================
    print("\n--- 5단계: 모델 평가 ---")
    
    # 학습 데이터 성능 평가
    print("\n[학습 데이터 성능]")
    y_train_pred = nb_classifier.predict(X_train_tfidf)
    train_accuracy = accuracy_score(y_train, y_train_pred)
    print(f"   정확도 (Accuracy): {train_accuracy:.4f}")
    
    # 테스트 데이터 성능 평가
    print("\n[테스트 데이터 성능]")
    y_test_pred = nb_classifier.predict(X_test_tfidf)
    
    # 정확도, 정밀도, 재현율, F1-score
    test_accuracy = accuracy_score(y_test, y_test_pred)
    test_precision = precision_score(y_test, y_test_pred, zero_division=0)
    test_recall = recall_score(y_test, y_test_pred, zero_division=0)
    test_f1 = f1_score(y_test, y_test_pred, zero_division=0)
    
    print(f"   정확도 (Accuracy):  {test_accuracy:.4f}")
    print(f"   정밀도 (Precision): {test_precision:.4f}")
    print(f"   재현율 (Recall):    {test_recall:.4f}")
    print(f"   F1-Score:           {test_f1:.4f}")
    
    # 혼돈 행렬 (Confusion Matrix)
    print("\n[혼돈 행렬 (Confusion Matrix)]")
    cm = confusion_matrix(y_test, y_test_pred)
    print(cm)
    print(f"   TN (True Negative):  {cm[0, 0]}")
    print(f"   FP (False Positive): {cm[0, 1]}")
    print(f"   FN (False Negative): {cm[1, 0]}")
    print(f"   TP (True Positive):  {cm[1, 1]}")
    
    # 상세 분류 리포트
    print("\n[분류 리포트]")
    print(classification_report(y_test, y_test_pred, 
                              target_names=['정상 (0)', '피싱 (1)']))
    
    # ===========================
    # 6단계: 모델 저장
    # ===========================
    print("\n--- 6단계: 모델 저장 ---")
    
    try:
        # TF-IDF 벡터라이저 저장
        tfidf_vectorizer_path = "tfidf_vectorizer.pkl"
        with open(tfidf_vectorizer_path, 'wb') as f:
            pickle.dump(tfidf_vectorizer, f)
        print(f"✅ TF-IDF 벡터라이저 저장 완료: {tfidf_vectorizer_path}")
        
        # Naive Bayes 분류기 저장
        nb_classifier_path = "nb_classifier_tfidf.pkl"
        with open(nb_classifier_path, 'wb') as f:
            pickle.dump(nb_classifier, f)
        print(f"✅ Naive Bayes 분류기 저장 완료: {nb_classifier_path}")
        
        # 모델 정보 저장 (JSON)
        model_info = {
            "model_type": "TF-IDF + Naive Bayes",
            "tfidf_vectorizer": tfidf_vectorizer_path,
            "nb_classifier": nb_classifier_path,
            "train_accuracy": float(train_accuracy),
            "test_accuracy": float(test_accuracy),
            "test_precision": float(test_precision),
            "test_recall": float(test_recall),
            "test_f1": float(test_f1),
            "confusion_matrix": cm.tolist(),
            "total_features": len(tfidf_vectorizer.get_feature_names_out()),
            "training_samples": len(X_train),
            "test_samples": len(X_test)
        }
        
        model_info_path = "model_info_tfidf_nb.json"
        with open(model_info_path, 'w', encoding='utf-8') as f:
            json.dump(model_info, f, indent=4, ensure_ascii=False)
        print(f"✅ 모델 정보 저장 완료: {model_info_path}")
        
    except Exception as e:
        print(f"🛑 오류: 모델 저장 실패 - {e}")
        return
    
    print("\n" + "="*70)
    print("✅ 모든 작업 완료!")
    print("="*70)
    print("\n📋 생성된 파일:")
    print(f"   1. {tfidf_vectorizer_path} (TF-IDF 벡터라이저)")
    print(f"   2. {nb_classifier_path} (Naive Bayes 분류기)")
    print(f"   3. {model_info_path} (모델 정보 및 성능 평가 결과)")
    print("\n이 파일들을 'phishing_detector_enhanced.py'에서 사용할 수 있습니다.")


if __name__ == '__main__':
    # 사용자님의 데이터 파일 경로를 입력하세요.
    data_file_path = r"C:\Users\SSAFY\Desktop\project\S13P31B104\ai\dataset\processed\processed_phishing_data.json"
    train_and_evaluate_tfidf_nb(data_file_path)
