import os
import torch
from datasets import load_dataset
from transformers import (
    AutoModelForCausalLM,
    AutoTokenizer,
    BitsAndBytesConfig,
)
from peft import LoraConfig, PeftModel, get_peft_model
from trl import SFTTrainer, SFTConfig

# 2. 모델 및 토크나이저 로드
base_model_id = "naver-hyperclovax/HyperCLOVAX-SEED-Text-Instruct-0.5B"
bnb_config = BitsAndBytesConfig(
    load_in_4bit=True,
    bnb_4bit_quant_type="nf4",
    bnb_4bit_compute_dtype=torch.bfloat16,
    bnb_4bit_use_double_quant=False,
)

print(f"'{base_model_id}' 모델을 로드합니다...")
model = AutoModelForCausalLM.from_pretrained(
    base_model_id,
    quantization_config=bnb_config,
    device_map="auto"
)

tokenizer = AutoTokenizer.from_pretrained(base_model_id, trust_remote_code=True)
tokenizer.pad_token = tokenizer.eos_token

# 3. 데이터셋 준비
dataset_file = "finetuning_dataset_gpt4_1_mini.jsonl"
print(f"'{dataset_file}' 데이터셋을 로드합니다...")
dataset = load_dataset("json", data_files=dataset_file, split="train")

def create_full_prompt(example):
    example["text"] = f"### Instruction:\n{example['instruction']}\n\n### Input:\n{example['input']}\n\n### Response:\n{example['output']}"
    return example

print("데이터셋을 학습 형식으로 변환합니다...")
dataset = dataset.map(create_full_prompt)

# 4. LoRA 설정 및 모델 준비
lora_config = LoraConfig(
    r=8,
    lora_alpha=16,
    target_modules=["q_proj", "v_proj"],
    lora_dropout=0.05,
    bias="none",
    task_type="CAUSAL_LM"
)

print("PEFT 모델을 생성합니다 (LoRA 적용)...")
peft_model = get_peft_model(model, lora_config)
peft_model.print_trainable_parameters()

# 5. 파인튜닝 실행 (SFTConfig 설정)
# 최신 trl에서는 SFTConfig에 dataset_text_field만 설정합니다
training_args = SFTConfig(
    output_dir="./phishing-finetune-results",
    num_train_epochs=3,
    per_device_train_batch_size=1,
    gradient_accumulation_steps=8,
    optim="paged_adamw_32bit",
    save_steps=100,
    logging_steps=10,
    learning_rate=2e-4,
    weight_decay=0.001,
    fp16=False,
    bf16=True,
    max_grad_norm=0.3,
    max_steps=-1,
    warmup_ratio=0.03,
    group_by_length=True,
    lr_scheduler_type="constant",
    dataset_text_field="text",  # SFTConfig에는 이것만 설정
)

print("파인튜닝을 시작합니다...")
trainer = SFTTrainer(
    model=peft_model,
    train_dataset=dataset,
    peft_config=lora_config,
    args=training_args,
    processing_class=tokenizer,
)

# --- 학습 시작 ---
trainer.train()
print("파인튜닝이 완료되었습니다!")

# 6. 모델 병합 및 저장
adapter_save_path = "./phishing-adapter"
trainer.model.save_pretrained(adapter_save_path)
print(f"학습된 LoRA 어댑터가 '{adapter_save_path}'에 저장되었습니다.")

print("기본 모델과 어댑터를 병합합니다...")
base_model = AutoModelForCausalLM.from_pretrained(
    base_model_id,
    low_cpu_mem_usage=True,
    return_dict=True,
    torch_dtype=torch.float16,
    device_map="auto",
)
merged_model = PeftModel.from_pretrained(base_model, adapter_save_path)
merged_model = merged_model.merge_and_unload()

merged_model_save_path = "./merged_finetuned_model"
merged_model.save_pretrained(merged_model_save_path, safe_serialization=True)
tokenizer.save_pretrained(merged_model_save_path)
print(f"파인튜닝 및 병합이 완료된 최종 모델이 '{merged_model_save_path}'에 저장되었습니다.")
