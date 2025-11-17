FROM python:3.13-slim

# 작업 디렉토리 설정
WORKDIR /app

# 시스템 패키지 업데이트 및 untrunc 빌드를 위한 의존성 설치
RUN apt-get update && apt-get install -y \
    git \
    build-essential \
    libavformat-dev \
    libavcodec-dev \
    libavutil-dev \
    && rm -rf /var/lib/apt/lists/*

# untrunc 설치
RUN git clone https://github.com/anthwlock/untrunc.git /tmp/untrunc \
    && cd /tmp/untrunc \
    && make \
    && cp untrunc /usr/local/bin/ \
    && cd / \
    && rm -rf /tmp/untrunc

# untrunc 설치 확인
RUN untrunc --help || echo "untrunc installed"

# Python 의존성 설치
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

# 애플리케이션 파일 복사
COPY main.py .

# 임시 파일 디렉토리 생성
RUN mkdir -p /app/temp

# 환경 변수 (기본값, .env 파일이나 docker run -e 로 오버라이드 가능)
ENV STT_API_KEY=""
ENV STT_API_URL="https://gms.ssafy.io/gmsapi/api.openai.com/v1/audio/transcriptions"
ENV REFERENCE_M4A_PATH="/app/reference.m4a"

# 포트 노출
EXPOSE 8000

# 서버 실행
CMD ["uvicorn", "main:app", "--host", "0.0.0.0", "--port", "8000"]
