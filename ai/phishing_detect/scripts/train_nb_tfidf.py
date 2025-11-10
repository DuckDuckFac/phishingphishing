import json
from sklearn.model_selection import train_test_split
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.naive_bayes import MultinomialNB
from skl2onnx import convert_sklearn
from skl2onnx.common.data_types import StringTensorType, FloatTensorType
import os

# 1. 데이터 경로
data_path = r"C:\Users\SSAFY\Desktop\project\S13P31B104\ai\phishing_detect\data\processed\processed_phishing_data.json"

# 2. 데이터 로드 및 전처리
with open(data_path, 'r', encoding='utf-8') as f:
    data = json.load(f)

texts = []
labels = []
for item in data:
    text = item.get("original_text") or item.get("transcript")
    label = item.get("true_label") if "true_label" in item else item.get("label")
    if text and label is not None:
        texts.append(text.replace("\r\n", " ").strip())
        labels.append(label)

# 3. 학습/검증 데이터 분리
X_train, X_val, y_train, y_val = train_test_split(texts, labels, test_size=0.2, random_state=42)

# 4. TF-IDF 학습
vectorizer = TfidfVectorizer(max_features=5000)
X_train_tfidf = vectorizer.fit_transform(X_train)
X_val_tfidf = vectorizer.transform(X_val)

# 5. 나이브 베이즈 학습
nb_clf = MultinomialNB()
nb_clf.fit(X_train_tfidf, y_train)

# 검증 정확도 출력
val_acc = nb_clf.score(X_val_tfidf, y_val)
print(f"Validation Accuracy: {val_acc:.4f}")

# 6. 저장할 디렉토리 생성
save_dir = "./tfidf_nb_onnx_model"
os.makedirs(save_dir, exist_ok=True)

# 7. TF-IDF ONNX 변환 (문자열 입력)
initial_type_vect = [('string_input', StringTensorType([None, 1]))]
onnx_vect = convert_sklearn(vectorizer, initial_types=initial_type_vect)
onnx_vect_path = os.path.join(save_dir, "tfidf_vectorizer.onnx")
with open(onnx_vect_path, "wb") as f:
    f.write(onnx_vect.SerializeToString())
print(f"TF-IDF Vectorizer ONNX model saved to {onnx_vect_path}")

# 8. NB 분류기 ONNX 변환 (floats 배열 입력)
initial_type_nb = [('float_input', FloatTensorType([None, X_train_tfidf.shape[1]]))]
onnx_nb = convert_sklearn(nb_clf, initial_types=initial_type_nb)
onnx_nb_path = os.path.join(save_dir, "nb_classifier.onnx")
with open(onnx_nb_path, "wb") as f:
    f.write(onnx_nb.SerializeToString())
print(f"NB Classifier ONNX model saved to {onnx_nb_path}")
