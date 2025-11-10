from transformers import AutoTokenizer, AutoModelForCausalLM, TrainingArguments, Trainer
from datasets import Dataset
import json

# 데이터 경로
data_path = r'C:\Users\SSAFY\Desktop\project\S13P31B104\ai\phishing_detect\data\cleaned_data.json'

# JSON 파일 로드
with open(data_path, "r", encoding="utf-8") as f:
    data = json.load(f)

# instruction 추가
instruction = "보이스 피싱 판별 (피싱/정상만 답변):"
for item in data:
    item["instruction"] = instruction

# Dataset 생성
dataset = Dataset.from_list(data)

# 토크나이저 및 모델 로드
tokenizer = AutoTokenizer.from_pretrained("google/gemma-3-270m-it")
model = AutoModelForCausalLM.from_pretrained("google/gemma-3-270m-it")

# 데이터 전처리
def preprocess_function(examples):
    # 입력: instruction + transcript
    inputs = [f"{inst}\n입력: {trans}\n답:" for inst, trans in zip(examples["instruction"], examples["transcript"])]
    targets = examples["label"]
    
    # 입력 토큰화
    model_inputs = tokenizer(inputs, max_length=512, truncation=True, padding="max_length")
    
    # 출력 토큰화 (targets를 리스트로 변환)
    labels = tokenizer(targets, max_length=10, truncation=True, padding="max_length").input_ids
    model_inputs["labels"] = labels
    
    return model_inputs

# batched=True로 map 실행
tokenized_dataset = dataset.map(preprocess_function, batched=True)

# 훈련 설정
training_args = TrainingArguments(
    output_dir="./gemma-3-270m-finetuned",
    per_device_train_batch_size=4,
    num_train_epochs=3,
    save_steps=100,
    logging_steps=10,
    learning_rate=2e-5,
    save_total_limit=2,
    evaluation_strategy="steps",
    eval_steps=100,
    load_best_model_at_end=True,
)

# Trainer 생성 및 훈련
trainer = Trainer(
    model=model,
    args=training_args,
    train_dataset=tokenized_dataset,
    eval_dataset=tokenized_dataset
)

trainer.train()
