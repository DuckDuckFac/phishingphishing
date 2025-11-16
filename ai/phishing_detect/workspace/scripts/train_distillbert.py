import json
import torch
from torch.utils.data import Dataset, DataLoader
from transformers import (
    AutoTokenizer, 
    AutoModelForSequenceClassification,
    TrainingArguments,
    Trainer
)
from sklearn.model_selection import train_test_split
from sklearn.metrics import accuracy_score, precision_recall_fscore_support
import numpy as np

# 1. 데이터 로드 및 전처리
def load_data(file_path):
    with open(file_path, 'r', encoding='utf-8') as f:
        data = json.load(f)
    
    texts = []
    labels = []
    
    for item in data:
        # 텍스트 필드 통일 (transcript 또는 original_text)
        if 'transcript' in item:
            texts.append(item['transcript'])
            labels.append(item['label'])
        elif 'original_text' in item:
            texts.append(item['original_text'])
            labels.append(item['true_label'])
    
    return texts, labels

# 2. Dataset 클래스 정의
class PhishingDataset(Dataset):
    def __init__(self, texts, labels, tokenizer, max_length=512):
        self.texts = texts
        self.labels = labels
        self.tokenizer = tokenizer
        self.max_length = max_length
    
    def __len__(self):
        return len(self.texts)
    
    def __getitem__(self, idx):
        text = str(self.texts[idx])
        label = self.labels[idx]
        
        encoding = self.tokenizer(
            text,
            truncation=True,
            padding='max_length',
            max_length=self.max_length,
            return_tensors='pt'
        )
        
        return {
            'input_ids': encoding['input_ids'].flatten(),
            'attention_mask': encoding['attention_mask'].flatten(),
            'labels': torch.tensor(label, dtype=torch.long)
        }

# 3. 평가 메트릭 정의
def compute_metrics(pred):
    labels = pred.label_ids
    preds = pred.predictions.argmax(-1)
    
    precision, recall, f1, _ = precision_recall_fscore_support(
        labels, preds, average='binary'
    )
    acc = accuracy_score(labels, preds)
    
    return {
        'accuracy': acc,
        'f1': f1,
        'precision': precision,
        'recall': recall
    }

# 4. 메인 학습 함수
def train_phishing_detector(data_path, output_dir='./phishing_model'):
    # 데이터 로드
    texts, labels = load_data(data_path)
    print(f"총 데이터 개수: {len(texts)}")
    print(f"피싱(1): {sum(labels)}, 정상(0): {len(labels) - sum(labels)}")
    
    # 데이터 분할 (80% 학습, 20% 검증)
    train_texts, val_texts, train_labels, val_labels = train_test_split(
        texts, labels, test_size=0.2, random_state=42, stratify=labels
    )
    
    # 한국어 DistilBERT 토크나이저 및 모델 로드
    model_name = "distilbert-base-multilingual-cased"
    tokenizer = AutoTokenizer.from_pretrained(model_name)
    
    model = AutoModelForSequenceClassification.from_pretrained(
        model_name,
        num_labels=2,  # 이진 분류 (0: 정상, 1: 피싱)
        id2label={0: "정상", 1: "피싱"},
        label2id={"정상": 0, "피싱": 1}
    )
    
    # Dataset 생성
    train_dataset = PhishingDataset(train_texts, train_labels, tokenizer)
    val_dataset = PhishingDataset(val_texts, val_labels, tokenizer)
    
    # 학습 설정
    training_args = TrainingArguments(
        output_dir=output_dir,
        num_train_epochs=3,
        per_device_train_batch_size=8,
        per_device_eval_batch_size=8,
        warmup_steps=100,
        weight_decay=0.01,
        logging_dir='./logs',
        logging_steps=10,
        eval_strategy="epoch",
        save_strategy="epoch",
        load_best_model_at_end=True,
        metric_for_best_model="f1",
        learning_rate=5e-5,
        fp16=torch.cuda.is_available(),  # GPU 사용 시 mixed precision
    )
    
    # Trainer 초기화
    trainer = Trainer(
        model=model,
        args=training_args,
        train_dataset=train_dataset,
        eval_dataset=val_dataset,
        compute_metrics=compute_metrics,
    )
    
    # 학습 시작
    print("\n학습 시작...")
    trainer.train()
    
    # 최종 평가
    print("\n최종 평가...")
    eval_results = trainer.evaluate()
    print(f"평가 결과: {eval_results}")
    
    # 모델 저장
    trainer.save_model(output_dir)
    tokenizer.save_pretrained(output_dir)
    print(f"\n모델이 {output_dir}에 저장되었습니다.")
    
    return trainer, model, tokenizer

# 5. 실행
if __name__ == "__main__":
    # 학습 실행
    trainer, model, tokenizer = train_phishing_detector(
        data_path='dataset.json',
        output_dir='./phishing_distilbert_model'
    )
