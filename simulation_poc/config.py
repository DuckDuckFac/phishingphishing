# config.py
import os

try:
    # Optional .env autoload (requires python-dotenv)
    from dotenv import load_dotenv
    load_dotenv()
except Exception:
    # Safe to continue without dotenv
    pass

# OpenAI 설정
OPENAI_API_KEY = os.getenv("OPENAI_API_KEY")
if not OPENAI_API_KEY:
    print("WARNING: OPENAI_API_KEY not set. LLM calls will fail.")

# LLM 기본 설정 (조정 가능)
MODEL = os.getenv("MODEL", "gpt-4o-mini")
TEMPERATURE = float(os.getenv("TEMPERATURE", "0.3"))
MAX_TOKENS = int(os.getenv("MAX_TOKENS", "120"))

# 완전 LLM 모드 수렴 제어
# 몇 턴 이후에는 개인정보 요구(트랩) 유도가 포함되어야 하는지의 임계값
TURN_TRAP_THRESHOLD = int(os.getenv("TURN_TRAP_THRESHOLD", "4"))

# 탈출 조건이 맞아도 즉시 종료하지 않고 몇 번 더 시도하는 횟수
ESCAPE_GRACE_ATTEMPTS = int(os.getenv("ESCAPE_GRACE_ATTEMPTS", "4"))

# CORS 설정
CORS_ORIGINS = ["*"]  # 개발용: 모든 origin 허용

# Rails-lite 모드 설정
RAILS_JSON_MAX_TOKENS = int(os.getenv("RAILS_JSON_MAX_TOKENS", "200"))
RAILS_JSON_TEMPERATURE = float(os.getenv("RAILS_JSON_TEMPERATURE", str(max(0.1, float(os.getenv("TEMPERATURE", "0.3"))))))

