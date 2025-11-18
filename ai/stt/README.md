# 🎙️ M4A STT Service (FastAPI)

## 📌 개요
안드로이드 모바일에서 전송된 **손상된 .m4a 파일**을 복원하고, **GMS API를 통한 OpenAI Whisper STT**를 수행하는 FastAPI 백엔드 서버입니다.

### 주요 기능
1. 손상된 .m4a 파일 업로드
2. `untrunc`를 사용한 파일 복원
3. GMS API를 통한 OpenAI Whisper STT 처리
4. 변환된 텍스트 반환

---

## 🚀 빠른 시작

### 1. 필수 요구사항

#### Python 환경
- Python 3.8 이상

#### untrunc 설치 (손상된 파일 복원용)

**Ubuntu/Debian:**
```bash
# 의존성 설치
sudo apt-get update
sudo apt-get install -y git build-essential libavformat-dev libavcodec-dev libavutil-dev

# untrunc 클론 및 빌드
cd ~
git clone https://github.com/anthwlock/untrunc.git
cd untrunc
make

# 시스템 경로에 추가
sudo cp untrunc /usr/local/bin/
```

**macOS:**
```bash
# Homebrew로 설치
brew install ffmpeg
git clone https://github.com/anthwlock/untrunc.git
cd untrunc
make
sudo cp untrunc /usr/local/bin/
```

**설치 확인:**
```bash
untrunc --help
```

---

### 2. 프로젝트 설정

#### 저장소 클론 및 디렉토리 이동
```bash
cd /home/devops/projects/PhishingPhishing/ai/stt
```

#### Python 가상환경 생성 (권장)
```bash
python3 -m venv venv
source venv/bin/activate  # Windows: venv\Scripts\activate
```

#### 패키지 설치
```bash
pip install -r requirements.txt
```

---

### 3. 환경 변수 설정

#### .env 파일 생성
```bash
cp .env.example .env
```

#### .env 파일 수정
```bash
# GMS API 설정
GMS_API_KEY=your_actual_gms_api_key
GMS_API_URL=https://gms.ssafy.io/gmsapi/api.openai.com/v1/audio/transcriptions

# 참조용 정상 M4A 파일 경로
REFERENCE_M4A_PATH=./reference.m4a
```

#### 참조 파일 준비
손상되지 않은 정상적인 .m4a 파일을 `reference.m4a`로 저장합니다. 이 파일은 untrunc가 손상된 파일을 복원할 때 참조합니다.

```bash
# 예시: 정상 파일을 reference.m4a로 복사
cp /path/to/your/normal/file.m4a ./reference.m4a
```

---

### 4. 서버 실행

#### 개발 모드
```bash
python main.py
```

또는

```bash
uvicorn main:app --reload --host 0.0.0.0 --port 8000
```

#### 프로덕션 모드
```bash
uvicorn main:app --host 0.0.0.0 --port 8000 --workers 4
```

서버가 `http://localhost:8000`에서 실행됩니다.

---

## 📡 API 엔드포인트

### 1. 서버 상태 확인
```bash
GET /
```

**응답:**
```json
{
  "service": "M4A STT Service",
  "status": "running",
  "version": "1.0.0"
}
```

---

### 2. 헬스 체크
```bash
GET /health
```

**응답:**
```json
{
  "status": "healthy",
  "gms_api_configured": true,
  "reference_file_exists": true
}
```

---

### 3. 손상된 M4A 파일 복원 및 STT
```bash
POST /stt/repair-and-transcribe
Content-Type: multipart/form-data
```

**요청:**
```bash
curl -X POST "http://localhost:8000/stt/repair-and-transcribe" \
  -H "Content-Type: multipart/form-data" \
  -F "file=@corrupted_audio.m4a"
```

**Python 예시:**
```python
import requests

url = "http://localhost:8000/stt/repair-and-transcribe"
files = {"file": open("corrupted_audio.m4a", "rb")}
response = requests.post(url, files=files)

print(response.json())
```

**성공 응답:**
```json
{
  "success": true,
  "filename": "corrupted_audio.m4a",
  "transcription": {
    "text": "네 고객님, 잠시만 기다려주세요. OTP 인증번호는 482937입니다."
  }
}
```

**에러 응답:**
```json
{
  "detail": "Failed to repair m4a file"
}
```

---

## 🔧 프로젝트 구조

```
ai/stt/
├── main.py              # FastAPI 메인 애플리케이션
├── requirements.txt     # Python 패키지 의존성
├── .env.example         # 환경 변수 예시 파일
├── .env                 # 환경 변수 파일 (git에서 제외)
├── reference.m4a        # untrunc 참조용 정상 파일
├── temp/                # 임시 파일 저장 디렉토리 (자동 생성)
└── README.md            # 이 파일
```

---

## ⚙️ 작동 원리

1. **파일 업로드**: 안드로이드 클라이언트에서 손상된 .m4a 파일을 전송
2. **파일 저장**: 서버의 임시 디렉토리에 저장
3. **파일 복원**: `untrunc`를 사용하여 참조 파일 기반으로 손상된 파일 복원
4. **STT 처리**: 복원된 파일을 GMS API를 통해 OpenAI Whisper로 전송
5. **결과 반환**: 변환된 텍스트를 JSON 형식으로 클라이언트에 반환
6. **정리**: 임시 파일 자동 삭제

---

## 🛡️ 보안 고려사항

- **API 키 관리**: `.env` 파일을 `.gitignore`에 추가하여 API 키 노출 방지
- **파일 검증**: .m4a 파일만 허용
- **임시 파일 정리**: 요청 완료 후 자동으로 임시 파일 삭제
- **타임아웃 설정**: untrunc 및 API 호출에 타임아웃 설정 (5분)

---

## 📝 문제 해결

### untrunc가 설치되지 않음
```bash
# 설치 확인
which untrunc

# 없으면 위의 설치 가이드 참조
```

### GMS API 인증 오류
- `.env` 파일의 `GMS_API_KEY`가 올바른지 확인
- API 키에 공백이나 따옴표가 없는지 확인

### 참조 파일 오류
```bash
# reference.m4a 파일이 존재하는지 확인
ls -la reference.m4a

# 정상적인 m4a 파일로 교체
```

### untrunc 복원 실패
- 참조 파일이 손상된 파일과 동일한 형식/코덱인지 확인
- 참조 파일이 정상적으로 재생되는지 확인

---

## 🔍 로그 확인

서버 실행 시 콘솔에 로그가 출력됩니다:
```
INFO:     Started server process
INFO:     Waiting for application startup.
INFO:     Application startup complete.
INFO:     Uvicorn running on http://0.0.0.0:8000
```

요청 처리 로그:
```
INFO:__main__:Saved corrupted file: temp/corrupted_audio.m4a
INFO:__main__:Repairing temp/corrupted_audio.m4a with reference ./reference.m4a
INFO:__main__:Successfully repaired file: temp/repaired_audio.m4a
INFO:__main__:Transcribing temp/repaired_audio.m4a with GMS Whisper API
INFO:__main__:Transcription successful
```

---

## 📦 배포

### Docker를 사용한 배포 (선택사항)

**Dockerfile 예시:**
```dockerfile
FROM python:3.9-slim

# untrunc 설치
RUN apt-get update && apt-get install -y \
    git build-essential libavformat-dev libavcodec-dev libavutil-dev \
    && git clone https://github.com/anthwlock/untrunc.git \
    && cd untrunc && make && cp untrunc /usr/local/bin/ \
    && cd .. && rm -rf untrunc \
    && apt-get clean

WORKDIR /app

COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

COPY . .

CMD ["uvicorn", "main:app", "--host", "0.0.0.0", "--port", "8000"]
```

---

## 📄 라이선스

이 프로젝트는 S13P31B104 팀의 일부입니다.

---

## 🤝 기여

문제가 발생하거나 개선 사항이 있으면 이슈를 등록해주세요.

---

## 📚 참고 자료

- [FastAPI 공식 문서](https://fastapi.tiangolo.com/)
- [OpenAI Whisper API](https://platform.openai.com/docs/guides/speech-to-text)
- [untrunc GitHub](https://github.com/anthwlock/untrunc)