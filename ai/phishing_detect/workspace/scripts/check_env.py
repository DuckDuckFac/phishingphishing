import transformers
import datasets
import peft
import accelerate
import bitsandbytes
import trl

print("--- 설치된 라이브러리 버전 확인 ---")
print(f"Transformers: {transformers.__version__}")
print(f"Datasets: {datasets.__version__}")
print(f"PEFT: {peft.__version__}")
print(f"Accelerate: {accelerate.__version__}")
print(f"BitsAndBytes: {bitsandbytes.__version__}")
print(f"TRL: {trl.__version__}")
print("---------------------------------")
