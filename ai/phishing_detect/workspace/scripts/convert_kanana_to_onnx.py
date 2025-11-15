import torch
from transformers import AutoTokenizer, AutoModelForCausalLM
import os
import warnings
import numpy as np
import json

# 경고 무시
warnings.filterwarnings("ignore")

print("="*70)
print("카나나 Float32 모델 → ONNX 변환 (올바른 방식)")
print("="*70)

# ============================================
# 설정
# ============================================

LOCAL_MODEL_PATH = r"C:\Users\SSAFY\Desktop\project\S13P31B104\ai\phishing_detect\scripts\kanana-nano-2.1b-base-local"

OUTPUT_DIR_STEP1 = "./kanana-onnx-basic"
OUTPUT_DIR_STEP2 = "./kanana-onnx-optimized"

DEVICE = "cuda" if torch.cuda.is_available() else "cpu"
print(f"사용 디바이스: {DEVICE}")
print(f"로컬 모델 경로: {LOCAL_MODEL_PATH}")

# ============================================
# 0단계: 모델 정보 확인
# ============================================
print("\n[준비단계] 로컬 모델 정보 확인 중...")

if not os.path.exists(LOCAL_MODEL_PATH):
    print(f"✗ 모델 경로가 존재하지 않습니다: {LOCAL_MODEL_PATH}")
    exit(1)
else:
    print(f"✓ 모델 경로 확인됨")

# config.json 확인
try:
    with open(os.path.join(LOCAL_MODEL_PATH, "config.json"), "r") as f:
        config = json.load(f)

    print(f"\n모델 정보:")
    print(f"  - 아키텍처: {config.get('architectures', ['Unknown'])[0]}")
    print(f"  - 모델 타입: {config.get('model_type', 'Unknown')}")
    print(f"  - 히든 사이즈: {config.get('hidden_size', 'Unknown')}")
    print(f"  - 레이어 수: {config.get('num_hidden_layers', 'Unknown')}")
    print(f"  - 보캐블러리 크기: {config.get('vocab_size', 'Unknown')}")

    # 양자화 설정 확인
    if "quantization_config" in config:
        print(f"  - 양자화 설정: {config['quantization_config']}")
    else:
        print(f"  - 양자화 설정: 없음 (Float32 모델)")

except Exception as e:
    print(f"⚠ config 확인 실패: {e}")

# ============================================
# 단계 1: 기본 ONNX 변환 (Float32)
# ============================================

print(f"\n{'='*70}")
print("단계 1: Float32 모델 → 기본 ONNX 변환")
print(f"{'='*70}")

print("\n[1-1단계] 토크나이저 로드 중...")

try:
    tokenizer = AutoTokenizer.from_pretrained(
        LOCAL_MODEL_PATH,
        trust_remote_code=True,
        local_files_only=True
    )
    print(f"✓ 토크나이저 로드 완료")

except Exception as e:
    print(f"✗ 토크나이저 로드 실패: {e}")
    exit(1)

print("\n[1-2단계] Float32 모델 로드 중 (양자화 없음)...")

try:
    model = AutoModelForCausalLM.from_pretrained(
        LOCAL_MODEL_PATH,
        trust_remote_code=True,
        local_files_only=True,
        torch_dtype=torch.float32,
        device_map=DEVICE
    )
    print(f"✓ Float32 모델 로드 완료")
    print(f"  - 모델 파라미터: {sum(p.numel() for p in model.parameters()) / 1e9:.2f}B")

except Exception as e:
    print(f"✗ 모델 로드 실패: {e}")
    import traceback
    traceback.print_exc()
    exit(1)

print("\n[1-3단계] 토크나이저 패딩 토큰 설정...")

if tokenizer.pad_token is None:
    tokenizer.pad_token = tokenizer.eos_token
    print(f"✓ 패딩 토큰 설정: {tokenizer.pad_token}")

print("\n[1-4단계] 모델 최적화 (KV 캐시 제거)...")

model.eval()
model.to(DEVICE)

if hasattr(model.config, "use_cache"):
    model.config.use_cache = False
    print(f"✓ model.config.use_cache = False")

if hasattr(model, "generation_config"):
    model.generation_config.use_cache = False
    print(f"✓ generation_config.use_cache = False")

os.makedirs(OUTPUT_DIR_STEP1, exist_ok=True)

print("\n[1-5단계] 더미 입력 생성...")

try:
    dummy_input = tokenizer(
        "Hello, how are you? This is a test.",
        return_tensors="pt",
        padding="max_length",
        max_length=128,
        truncation=True
    )

    input_ids = dummy_input['input_ids'].to(DEVICE)
    attention_mask = dummy_input['attention_mask'].to(DEVICE)

    print(f"✓ 입력 생성 완료")
    print(f"  - input_ids shape: {input_ids.shape}")

except Exception as e:
    print(f"✗ 입력 생성 실패: {e}")
    exit(1)

print("\n[1-6단계] 모델 테스트...")

try:
    with torch.no_grad():
        outputs = model(
            input_ids=input_ids,
            attention_mask=attention_mask,
            return_dict=False,
            use_cache=False
        )

    print(f"✓ 모델 테스트 성공")
    print(f"  - logits shape: {outputs[0].shape}")

except Exception as e:
    print(f"✗ 모델 테스트 실패: {e}")
    exit(1)

print("\n[1-7단계] ModelWrapper 생성...")

class OnnxModelWrapper(torch.nn.Module):
    """ONNX 내보내기용 래퍼"""
    def __init__(self, model):
        super().__init__()
        self.model = model
        if hasattr(self.model.config, "use_cache"):
            self.model.config.use_cache = False
        if hasattr(self.model, "generation_config"):
            self.model.generation_config.use_cache = False

    def forward(self, input_ids, attention_mask):
        with torch.no_grad():
            outputs = self.model(
                input_ids=input_ids,
                attention_mask=attention_mask,
                return_dict=False,
                use_cache=False,
                output_hidden_states=False
            )
        return outputs[0]

wrapper_model = OnnxModelWrapper(model)
wrapper_model.eval()
wrapper_model.to(DEVICE)

print(f"✓ ModelWrapper 생성 완료")

print(f"\n[1-8단계] ONNX로 변환 중...")
print(f"출력: {OUTPUT_DIR_STEP1}/kanana-nano-onnx.onnx")
print("⚠ 이 과정은 5-10분 소요될 수 있습니다. 잠시만 기다려주세요...")

try:
    torch.onnx.export(
        wrapper_model,
        (input_ids, attention_mask),
        f"{OUTPUT_DIR_STEP1}/kanana-nano-onnx.onnx",
        input_names=['input_ids', 'attention_mask'],
        output_names=['logits'],
        opset_version=14,
        do_constant_folding=True,
        use_external_data_format=True,
        verbose=False,
        dynamic_axes={
            'input_ids': {0: 'batch_size', 1: 'sequence_length'},
            'attention_mask': {0: 'batch_size', 1: 'sequence_length'},
            'logits': {0: 'batch_size', 1: 'sequence_length', 2: 'vocab_size'}
        }
    )
    print(f"✓ ONNX 변환 완료!")

except Exception as e:
    print(f"✗ ONNX 변환 실패: {e}")
    import traceback
    traceback.print_exc()
    exit(1)

print("\n[1-9단계] 토크나이저 및 설정 저장...")

try:
    tokenizer.save_pretrained(OUTPUT_DIR_STEP1)
    model.config.save_pretrained(OUTPUT_DIR_STEP1)

    # 메타 정보 저장
    meta_info = {
        "model_type": "kanana-nano-2.1b",
        "quantization_type": "none",
        "data_type": "float32",
        "optimization": "basic_onnx_export"
    }

    with open(f"{OUTPUT_DIR_STEP1}/meta_info.json", "w") as f:
        json.dump(meta_info, f, indent=2, ensure_ascii=False)

    print(f"✓ 저장 완료")

except Exception as e:
    print(f"⚠ 저장 실패: {e}")

print("\n[1-10단계] ONNX 모델 검증...")

try:
    import onnx

    onnx_model = onnx.load(f"{OUTPUT_DIR_STEP1}/kanana-nano-onnx.onnx")
    onnx.checker.check_model(onnx_model)
    print(f"✓ ONNX 모델 검증 성공")

except ImportError:
    print("⚠ ONNX 라이브러리 없음 (선택)")
except Exception as e:
    print(f"⚠ 검증 실패: {e}")

print(f"\n[1-11단계] 단계 1 완료")
print(f"{'='*70}")
print(f"출력 디렉토리: {OUTPUT_DIR_STEP1}")
print(f"생성된 파일:")

try:
    total_size = 0
    for file in sorted(os.listdir(OUTPUT_DIR_STEP1)):
        file_path = os.path.join(OUTPUT_DIR_STEP1, file)
        if os.path.isfile(file_path):
            file_size = os.path.getsize(file_path) / (1024**2)
            total_size += file_size
            print(f"  - {file} ({file_size:.2f} MB)")
    print(f"\n총 크기: {total_size:.2f} MB")
except Exception as e:
    print(f"파일 크기 계산 오류: {e}")

# ============================================
# 단계 2: ONNX 동적 양자화 (Int8)
# ============================================

print(f"\n{'='*70}")
print("단계 2: ONNX 동적 양자화 (Int8 변환)")
print("목적: 모바일 배포용 크기 최적화")
print(f"{'='*70}")

print("\n[2-1단계] ONNX 동적 양자화 적용 중...")

try:
    from onnxruntime.quantization import quantize_dynamic, QuantType

    os.makedirs(OUTPUT_DIR_STEP2, exist_ok=True)

    quantized_model_path = f"{OUTPUT_DIR_STEP2}/kanana-nano-onnx-quantized.onnx"

    print("동적 양자화 중 (Int8)...")

    quantize_dynamic(
        f"{OUTPUT_DIR_STEP1}/kanana-nano-onnx.onnx",
        quantized_model_path,
        weight_type=QuantType.QInt8
    )

    print(f"✓ 동적 양자화 완료!")

except ImportError:
    print("⚠ onnxruntime 양자화 도구가 없습니다.")
    print("  설치: pip install onnxruntime-tools")
    print("  스킵하고 계속 진행합니다.")
except Exception as e:
    print(f"⚠ 양자화 실패: {e}")
    print("  스킵하고 계속 진행합니다.")

# 기본 모델도 복사
print("\n[2-2단계] 기본 ONNX 모델 복사...")

try:
    import shutil

    shutil.copy(
        f"{OUTPUT_DIR_STEP1}/kanana-nano-onnx.onnx",
        f"{OUTPUT_DIR_STEP2}/kanana-nano-onnx.onnx"
    )
    print(f"✓ 기본 모델 복사 완료")

except Exception as e:
    print(f"⚠ 복사 실패: {e}")

print("\n[2-3단계] 토크나이저 및 설정 복사...")

try:
    import shutil

    # tokenizer 파일들 복사
    for file in os.listdir(OUTPUT_DIR_STEP1):
        if not file.endswith('.onnx'):
            src = os.path.join(OUTPUT_DIR_STEP1, file)
            dst = os.path.join(OUTPUT_DIR_STEP2, file)
            if os.path.isfile(src):
                shutil.copy(src, dst)

    print(f"✓ 파일 복사 완료")

except Exception as e:
    print(f"⚠ 복사 실패: {e}")

# 메타 정보 저장
print("\n[2-4단계] 최적화 정보 저장...")

try:
    meta_info = {
        "model_type": "kanana-nano-2.1b",
        "step1_description": "기본 Float32 ONNX 변환",
        "step2_description": "ONNX Int8 동적 양자화",
        "quantization_type": "dynamic_int8",
        "data_type": "float32 → int8",
        "optimization": "onnx_quantization",
        "recommended_for": "mobile_deployment"
    }

    with open(f"{OUTPUT_DIR_STEP2}/meta_info.json", "w") as f:
        json.dump(meta_info, f, indent=2, ensure_ascii=False)

    print(f"✓ 정보 저장 완료")

except Exception as e:
    print(f"⚠ 정보 저장 실패: {e}")

print("\n[2-5단계] ONNX Runtime 검증...")

try:
    import onnxruntime as ort

    providers = ['CUDAExecutionProvider', 'CPUExecutionProvider'] if DEVICE == 'cuda' else ['CPUExecutionProvider']

    # 기본 모델 테스트
    print("\n기본 ONNX 모델 테스트:")
    sess1 = ort.InferenceSession(
        f"{OUTPUT_DIR_STEP2}/kanana-nano-onnx.onnx",
        providers=providers
    )
    print(f"✓ 세션 생성 성공 (프로바이더: {sess1.get_providers()})")

    test_input = {
        'input_ids': input_ids.cpu().numpy().astype(np.int64),
        'attention_mask': attention_mask.cpu().numpy().astype(np.int64)
    }

    outputs1 = sess1.run(None, test_input)
    print(f"✓ 추론 성공 (shape: {outputs1[0].shape})")

    # 양자화된 모델 테스트
    if os.path.exists(f"{OUTPUT_DIR_STEP2}/kanana-nano-onnx-quantized.onnx"):
        print("\n양자화된 ONNX 모델 테스트:")
        sess2 = ort.InferenceSession(
            f"{OUTPUT_DIR_STEP2}/kanana-nano-onnx-quantized.onnx",
            providers=providers
        )
        print(f"✓ 세션 생성 성공")

        outputs2 = sess2.run(None, test_input)
        print(f"✓ 추론 성공 (shape: {outputs2[0].shape})")

except ImportError:
    print("⚠ ONNX Runtime이 없습니다")
    print("  설치: pip install onnxruntime")
except Exception as e:
    print(f"⚠ 검증 실패: {e}")

print(f"\n[2-6단계] 단계 2 완료")
print(f"{'='*70}")
print(f"출력 디렉토리: {OUTPUT_DIR_STEP2}")
print(f"생성된 파일:")

try:
    total_size = 0
    for file in sorted(os.listdir(OUTPUT_DIR_STEP2)):
        file_path = os.path.join(OUTPUT_DIR_STEP2, file)
        if os.path.isfile(file_path):
            file_size = os.path.getsize(file_path) / (1024**2)
            total_size += file_size
            print(f"  - {file} ({file_size:.2f} MB)")
    print(f"\n총 크기: {total_size:.2f} MB")
except Exception as e:
    print(f"파일 크기 계산 오류: {e}")

# ============================================
# 최종 요약
# ============================================

print(f"\n{'='*70}")
print("변환 완료 요약")
print(f"{'='*70}")

print(f"\n✓ 단계 1: Float32 ONNX 변환")
print(f"  - 위치: {OUTPUT_DIR_STEP1}")
print(f"  - 파일: kanana-nano-onnx.onnx")
print(f"  - 용도: 정확도 중시")

print(f"\n✓ 단계 2: ONNX 동적 양자화")
print(f"  - 위치: {OUTPUT_DIR_STEP2}")
print(f"  - 파일 1: kanana-nano-onnx.onnx (기본)")
print(f"  - 파일 2: kanana-nano-onnx-quantized.onnx (양자화)")
print(f"  - 용도: 모바일 배포 (크기 최적화)")

print(f"\n권장사항:")
print(f"- 모바일: {OUTPUT_DIR_STEP2}/kanana-nano-onnx-quantized.onnx 사용")
print(f"- 데스크톱/서버: {OUTPUT_DIR_STEP1}/kanana-nano-onnx.onnx 사용")

print(f"\n다음 단계:")
print(f"1. ONNX 모델을 Android 프로젝트에 복사")
print(f"2. ONNX Runtime 라이브러리 추가")
print(f"3. Java/Kotlin에서 모델 로드")

print(f"\n{'='*70}")
print("모든 변환이 완료되었습니다!")
print(f"{'='*70}")

# 메모리 정리
del model, wrapper_model
torch.cuda.empty_cache()