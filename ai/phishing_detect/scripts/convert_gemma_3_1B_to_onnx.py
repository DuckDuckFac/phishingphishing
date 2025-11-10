"""
Gemma 3 1B ONNX 변환 스크립트 (HuggingFace 토큰 지원, 커스텀 ONNX Configuration 포함)
"""

import os
import sys
from huggingface_hub import login
from transformers import AutoTokenizer, AutoModelForCausalLM
from optimum.exporters.onnx import main_export
from optimum.exporters.onnx.config import OnnxConfig

MODEL_ID = "google/gemma-3-1b-it"
ONNX_DIR = "./gemma-3-1b-onnx"

def install_libs():
    import subprocess
    for p in ["transformers", "optimum[onnxruntime]", "onnxruntime", "torch"]:
        try:
            __import__(p.split("[")[0])
        except ImportError:
            subprocess.check_call([sys.executable, "-m", "pip", "install", p])

def get_hf_token():
    # 1순위: 코드에 직접 입력
    HF_TOKEN = ""  # <--- 여기에 직접 토큰을 입력하세요 (강력 추천, ""면 다음 단계로)
    # 2순위: 환경변수
    if not HF_TOKEN:
        HF_TOKEN = os.environ.get("HF_TOKEN", "")
    # 3순위: 명령줄 입력
    if not HF_TOKEN:
        try:
            HF_TOKEN = input("HuggingFace 토큰(HF_TOKEN)을 입력하세요: ").strip()
        except Exception:
            HF_TOKEN = ""
    if not HF_TOKEN:
        print("[ERROR] HuggingFace 토큰이 필요합니다. https://huggingface.co/settings/tokens 에서 발급 후 입력!")
        sys.exit(1)
    os.environ["HF_TOKEN"] = HF_TOKEN
    return HF_TOKEN

# 커스텀 ONNX Configuration
class Gemma3OnnxConfig(OnnxConfig):
    def __init__(self, config, task, patching_specs=None):
        super().__init__(config, task, patching_specs)
        self._config = config
        self._task = task
        self._patching_specs = patching_specs

    @property
    def inputs(self):
        return {
            "input_ids": {0: "batch_size", 1: "sequence_length"},
            "attention_mask": {0: "batch_size", 1: "sequence_length"},
        }

    @property
    def outputs(self):
        return {
            "logits": {0: "batch_size", 1: "sequence_length"},
        }

    def generate_dummy_inputs(self, tokenizer, batch_size=1, seq_length=128):
        inputs = tokenizer(
            "Hello, this is a test.",
            return_tensors="pt",
            padding="max_length",
            max_length=seq_length
        )
        return {
            "input_ids": inputs["input_ids"],
            "attention_mask": inputs["attention_mask"],
        }

def fn_get_submodels(model):
    return {"model": model}

def convert_onnx_optimum(token):
    from huggingface_hub import login
    from optimum.exporters.onnx import main_export
    login(token)
    print("[INFO] ONNX 변환 시작 (optimum)...")
    os.makedirs(ONNX_DIR, exist_ok=True)
    # 커스텀 ONNX Configuration 적용
    custom_onnx_configs = {
        "model": Gemma3OnnxConfig
    }
    main_export(
        MODEL_ID,
        ONNX_DIR,
        task="text-generation-with-past",
        library_name="transformers",
        opset=18,  # opset 버전을 18로 변경
        optimize="O3",
        do_validation=True,
        token=token,
        custom_onnx_configs=custom_onnx_configs,
        fn_get_submodels=fn_get_submodels
    )
    print("[SUCCESS] ONNX 변환 완료")

def test_onnx_inference(test_sentence="안녕하세요. 피싱 탐지 모델입니다."):
    from transformers import AutoTokenizer
    import onnxruntime as ort
    import numpy as np
    print("[INFO] ONNX 모델 추론 테스트")
    tokenizer = AutoTokenizer.from_pretrained(MODEL_ID, token=os.environ["HF_TOKEN"])
    onnx_model_path = os.path.join(ONNX_DIR, "onnx", "model.onnx")
    if not os.path.exists(onnx_model_path):
        onnx_model_path = os.path.join(ONNX_DIR, "model.onnx")
    session = ort.InferenceSession(onnx_model_path, providers=["CPUExecutionProvider"])
    inputs = tokenizer(
        test_sentence,
        return_tensors="np",
        padding="max_length",
        max_length=128
    )
    ort_inputs = {"input_ids": inputs["input_ids"].astype("int64")}
    outputs = session.run(None, ort_inputs)
    print(f"[SUCCESS] ONNX 추론 shape: {[o.shape for o in outputs]}")
    print(f"[SAMPLE] 첫 5개 값: {outputs[0].flatten()[:5]}")

if __name__ == "__main__":
    print("="*60)
    print("Gemma 3 1B ONNX 변환 통합 스크립트 (HuggingFace 토큰 지원, 커스텀 ONNX Configuration 포함)")
    print("="*60)
    try:
        install_libs()
        hf_token = get_hf_token()
        convert_onnx_optimum(hf_token)
        test_onnx_inference()
        print("[완료] Gemma 3 1B ONNX 변환 성공!")
    except Exception as e:
        print(f"[ERROR] {e}")
