# ========== Stage 1: Build untrunc ==========
FROM ubuntu:bionic AS untrunc-build

# untrunc 빌드를 위한 의존성 설치
RUN apt-get update && apt-get upgrade -y && \
    apt-get -y install --no-install-recommends \
    g++ \
    wget \
    make \
    nasm \
    zlib1g-dev \
    unzip \
    git \
    ca-certificates \
    && rm -rf /var/lib/apt/lists/*

# libav 12.3 다운로드 및 빌드
WORKDIR /untrunc
RUN wget https://github.com/libav/libav/archive/v12.3.zip && \
    unzip v12.3.zip && \
    rm v12.3.zip

WORKDIR /untrunc/libav-12.3/
RUN ./configure && make -j$(nproc)

# untrunc 소스 복사 및 빌드
WORKDIR /untrunc
RUN git clone https://github.com/ponchio/untrunc.git src
WORKDIR /untrunc/src
RUN /usr/bin/g++ -o untrunc \
    main.cpp \
    atom.cpp \
    mp4.cpp \
    file.cpp \
    track.cpp \
    log.cpp \
    codec.cpp \
    codec_rtp.cpp \
    codec_avc1.cpp \
    codec_hev1.cpp \
    codec_mp4a.cpp \
    codec_mp4v.cpp \
    codec_pcm.cpp \
    codec_mbex.cpp \
    codec_alac.cpp \
    codecstats.cpp \
    codec_unknown.cpp \
    codec_text.cpp \
    codec_tmcd.cpp \
    codec_gpmd.cpp \
    codec_camm.cpp \
    codec_fdsc.cpp \
    codec_apch.cpp \
    codec_mijd.cpp \
    -I/untrunc/libav-12.3 \
    -L/untrunc/libav-12.3/libavformat -lavformat \
    -L/untrunc/libav-12.3/libavcodec -lavcodec \
    -L/untrunc/libav-12.3/libavresample -lavresample \
    -L/untrunc/libav-12.3/libavutil -lavutil \
    -lpthread -lz

# ========== Stage 2: FastAPI 애플리케이션 ==========
FROM python:3.13-slim

# 작업 디렉토리 설정
WORKDIR /app

# ffmpeg 설치 (오디오 추출용)
RUN apt-get update && apt-get install -y \
    ffmpeg \
    && rm -rf /var/lib/apt/lists/*

# untrunc 바이너리 복사
COPY --from=untrunc-build /untrunc/src/untrunc /usr/local/bin/untrunc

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
