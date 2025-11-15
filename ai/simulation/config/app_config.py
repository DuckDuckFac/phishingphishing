import os
from dotenv import load_dotenv

# .env 로드 (로컬 개발/배포 환경변수 지원)
load_dotenv()

# GMS 설정 (환경 변수에서 직접 읽기)
GMS_API_KEY = os.getenv("AI_GMS_API_KEY")
GMS_API_URL = os.getenv("AI_GMS_API_URL", "")
GMS_API_MODEL = os.getenv("AI_GMS_API_MODEL", "gpt-4o-mini")

# 서버 기본 설정(옵션)
HOST = os.getenv("HOST", "0.0.0.0")
PORT = int(os.getenv("PORT", "8000"))

# CORS 설정
CORS_ORIGINS = ["*"]  # 개발용: 모든 origin 허용