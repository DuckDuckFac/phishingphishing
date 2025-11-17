import json
import pandas as pd
from gensim.models.doc2vec import Doc2Vec, TaggedDocument
from sklearn.model_selection import train_test_split
from sklearn.naive_bayes import GaussianNB
from sklearn.metrics import confusion_matrix, classification_report
import numpy as np

def train_and_evaluate_nb(file_path):
    """
    주어진 경로의 JSON 데이터를 사용하여 Doc2Vec과 Naive Bayes 모델을 학습하고 평가합니다.
    
    :param file_path: 전처리된 데이터셋의 JSON 파일 경로
    """
    print("--- 1. 데이터 로드 ---")
    try:
        with open(file_path, 'r', encoding='utf-8') as f:
            data = json.load(f)
        df = pd.DataFrame(data)
        print(f"데이터 로드 완료. 총 {len(df)}개의 데이터.")
        print(df['label'].value_counts())
    except FileNotFoundError:
        print(f"🛑 오류: 파일을 찾을 수 없습니다. 경로를 확인해주세요: {file_path}")
        return
    
    print("\n--- 2. Doc2Vec 모델 학습 ---")
    # 텍스트를 TaggedDocument 형식으로 변환 (Doc2Vec 학습용)
    documents = [TaggedDocument(doc.split(), [i]) for i, doc in enumerate(df['transcript'])]
    
    # Doc2Vec 모델 초기화 및 학습
    # vector_size: 임베딩 벡터의 차원, min_count: 최소 등장 횟수, epochs: 학습 반복 횟수
    doc2vec_model = Doc2Vec(vector_size=100, min_count=5, epochs=40, window=5, workers=4)
    doc2vec_model.build_vocab(documents)
    doc2vec_model.train(documents, total_examples=doc2vec_model.corpus_count, epochs=doc2vec_model.epochs)
    
    print("Doc2Vec 모델 학습 완료.")
    
    # 학습된 모델을 사용하여 각 문서를 벡터로 변환
    vectors = np.array([doc2vec_model.infer_vector(doc.split()) for doc in df['transcript']])
    
    print("\n--- 3. 나이브 베이즈 분류기 학습 ---")
    X = vectors
    y = df['label'].values
    
    # 학습 데이터와 테스트 데이터 분리 (80% 학습, 20% 테스트)
    X_train, X_test, y_train, y_test = train_test_split(X, y, test_size=0.2, random_state=42, stratify=y)
    
    # 가우시안 나이브 베이즈 모델 학습
    nb_classifier = GaussianNB()
    nb_classifier.fit(X_train, y_train)
    
    print("나이브 베이즈 분류기 학습 완료.")
    
    print("\n--- 4. 모델 평가 ---")
    # 테스트 데이터로 예측
    y_pred = nb_classifier.predict(X_test)
    
    # 혼돈 행렬(Confusion Matrix) 출력
    print("혼돈 행렬:")
    cm = confusion_matrix(y_test, y_pred)
    print(cm)
    
    # 분류 리포트 출력 (정밀도, 재현율, f1-score)
    print("\n분류 리포트:")
    print(classification_report(y_test, y_pred))

    # 학습된 모델 저장 (추후 사용을 위해)
    doc2vec_model.save("doc2vec_phishing.model")
    # nb_classifier는 pickle 등을 사용해 저장 가능
    import pickle
    with open('nb_classifier.pkl', 'wb') as f:
        pickle.dump(nb_classifier, f)
    print("\n학습된 Doc2Vec 모델('doc2vec_phishing.model')과 NB 분류기('nb_classifier.pkl')가 저장되었습니다.")


if __name__ == '__main__':
    # 사용자님의 데이터 파일 경로를 입력하세요.
    # Windows 경로 사용 시, 역슬래시(\)를 두 번 쓰거나(C:\\Users\\...) 문자열 앞에 r을 붙여야(r"C:\Users\...") 합니다.
    data_file_path = r"C:\Users\SSAFY\Desktop\project\S13P31B104\ai\dataset\processed\processed_phishing_data.json"
    train_and_evaluate_nb(data_file_path)

