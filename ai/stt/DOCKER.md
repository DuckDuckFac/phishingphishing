# 🐳 Docker 사용 가이드

## 📋 목차
1. [Docker 이미지 빌드](#docker-이미지-빌드)
2. [Docker 컨테이너 실행](#docker-컨테이너-실행)
3. [환경 변수 설정](#환경-변수-설정)
4. [볼륨 마운트](#볼륨-마운트)
5. [문제 해결](#문제-해결)

---

## 🔨 Docker 이미지 빌드

### 기본 빌드
```bash
cd /home/devops/projects/PhishingPhishing/ai/stt
docker build -t m4a-stt-service:latest .
```

### 태그를 지정한 빌드
```bash
docker build -t m4a-stt-service:1.0.0 .
```

### 빌드 확인
```bash
docker images | grep m4a-stt-service
```

---

## 🚀 Docker 컨테이너 실행

### 1. 기본 실행 (환경 변수 직접 지정)
```bash
docker run -d \
  --name m4a-stt \
  -p 8000:8000 \
  -e STT_API_KEY="your_gms_api_key_here" \
  -e GMS_API_URL="https://gms.ssafy.io/gmsapi/api.openai.com/v1/audio/transcriptions" \
  -v $(pwd)/reference.m4a:/app/reference.m4a:ro \
  m4a-stt-service:latest
```

### 2. .env 파일 사용
```bash
# .env 파일 생성
cp .env.example .env
# .env 파일 편집하여 STT_API_KEY 입력

# 컨테이너 실행
docker run -d \
  --name m4a-stt \
  -p 8000:8000 \
  --env-file .env \
  -v $(pwd)/reference.m4a:/app/reference.m4a:ro \
  m4a-stt-service:latest
```

### 3. 개발 모드 (로그 확인)
```bash
docker run -it \
  --name m4a-stt-dev \
  -p 8000:8000 \
  -e STT_API_KEY="your_gms_api_key_here" \
  -v $(pwd)/reference.m4a:/app/reference.m4a:ro \
  m4a-stt-service:latest
```

---

## 🔧 환경 변수 설정

### 필수 환경 변수
| 변수명 | 설명 | 기본값 |
|--------|------|--------|
| `STT_API_KEY` | GMS API 키 (필수) | - |
| `STT_API_URL` | GMS API 엔드포인트 | `https://gms.ssafy.io/gmsapi/api.openai.com/v1/audio/transcriptions` |
| `REFERENCE_M4A_PATH` | 참조 M4A 파일 경로 | `/app/reference.m4a` |

### 환경 변수 설정 방법

**방법 1: -e 플래그 사용**
```bash
docker run -e STT_API_KEY="your_key" -e GMS_API_URL="url" ...
```

**방법 2: --env-file 사용**
```bash
docker run --env-file .env ...
```

---

## 📂 볼륨 마운트

### 참조 파일 마운트 (필수)
untrunc가 파일 복원 시 사용할 정상적인 .m4a 파일을 마운트해야 합니다.

```bash
-v $(pwd)/reference.m4a:/app/reference.m4a:ro
```

### 임시 파일 디렉토리 마운트 (선택사항)
디버깅을 위해 임시 파일을 확인하고 싶다면:

```bash
-v $(pwd)/temp:/app/temp
```

---

## 🎯 Docker Compose 사용

### docker-compose.yml 예시
```yaml
version: '3.8'

services:
  m4a-stt:
    build: .
    container_name: m4a-stt-service
    ports:
      - "8000:8000"
    environment:
      - STT_API_KEY=${STT_API_KEY}
      - GMS_API_URL=https://gms.ssafy.io/gmsapi/api.openai.com/v1/audio/transcriptions
      - REFERENCE_M4A_PATH=/app/reference.m4a
    volumes:
      - ./reference.m4a:/app/reference.m4a:ro
      - ./temp:/app/temp
    restart: unless-stopped
```

### Docker Compose 실행
```bash
# .env 파일에 STT_API_KEY 설정
echo "STT_API_KEY=your_gms_api_key_here" > .env

# 서비스 시작
docker-compose up -d

# 로그 확인
docker-compose logs -f

# 서비스 중지
docker-compose down
```

---

## 🔍 컨테이너 관리

### 컨테이너 상태 확인
```bash
docker ps | grep m4a-stt
```

### 로그 확인
```bash
docker logs m4a-stt

# 실시간 로그
docker logs -f m4a-stt
```

### 컨테이너 접속
```bash
docker exec -it m4a-stt /bin/bash
```

### 컨테이너 중지
```bash
docker stop m4a-stt
```

### 컨테이너 시작
```bash
docker start m4a-stt
```

### 컨테이너 재시작
```bash
docker restart m4a-stt
```

### 컨테이너 삭제
```bash
docker rm -f m4a-stt
```

---

## 🧪 API 테스트

### 헬스 체크
```bash
curl http://localhost:8000/health
```

### STT 테스트
```bash
curl -X POST "http://localhost:8000/stt/repair-and-transcribe" \
  -H "Content-Type: multipart/form-data" \
  -F "file=@corrupted_audio.m4a"
```

---

## 🐛 문제 해결

### 1. untrunc가 작동하지 않음
```bash
# 컨테이너 내부에서 untrunc 확인
docker exec -it m4a-stt untrunc --help
```

### 2. 참조 파일을 찾을 수 없음
```bash
# 컨테이너 내부에서 파일 확인
docker exec -it m4a-stt ls -la /app/reference.m4a

# 볼륨 마운트가 올바른지 확인
docker inspect m4a-stt | grep -A 10 Mounts
```

### 3. GMS API 인증 오류
```bash
# 환경 변수 확인
docker exec -it m4a-stt printenv | grep GMS
```

### 4. 포트가 이미 사용 중
```bash
# 다른 포트로 변경
docker run -p 8001:8000 ...
```

### 5. 컨테이너가 즉시 종료됨
```bash
# 로그 확인
docker logs m4a-stt

# 에러 메시지 확인
docker events
```

---

## 📦 이미지 배포

### Docker Hub에 푸시
```bash
# 태그 지정
docker tag m4a-stt-service:latest your-username/m4a-stt-service:latest

# Docker Hub 로그인
docker login

# 이미지 푸시
docker push your-username/m4a-stt-service:latest
```

### 프라이빗 레지스트리에 푸시
```bash
# 태그 지정
docker tag m4a-stt-service:latest registry.example.com/m4a-stt-service:latest

# 푸시
docker push registry.example.com/m4a-stt-service:latest
```

---

## 🔒 프로덕션 권장 사항

### 1. 리소스 제한 설정
```bash
docker run -d \
  --name m4a-stt \
  --memory="2g" \
  --cpus="2" \
  -p 8000:8000 \
  --env-file .env \
  -v $(pwd)/reference.m4a:/app/reference.m4a:ro \
  m4a-stt-service:latest
```

### 2. 재시작 정책 설정
```bash
docker run -d \
  --name m4a-stt \
  --restart unless-stopped \
  -p 8000:8000 \
  --env-file .env \
  -v $(pwd)/reference.m4a:/app/reference.m4a:ro \
  m4a-stt-service:latest
```

### 3. 헬스 체크 설정
```bash
docker run -d \
  --name m4a-stt \
  --health-cmd="curl -f http://localhost:8000/health || exit 1" \
  --health-interval=30s \
  --health-timeout=10s \
  --health-retries=3 \
  -p 8000:8000 \
  --env-file .env \
  -v $(pwd)/reference.m4a:/app/reference.m4a:ro \
  m4a-stt-service:latest
```

---

## 📊 모니터링

### 리소스 사용량 확인
```bash
docker stats m4a-stt
```

### 컨테이너 정보 확인
```bash
docker inspect m4a-stt
```

---

## 🎓 추가 자료

- [Docker 공식 문서](https://docs.docker.com/)
- [Docker Compose 문서](https://docs.docker.com/compose/)
- [FastAPI Docker 가이드](https://fastapi.tiangolo.com/deployment/docker/)
