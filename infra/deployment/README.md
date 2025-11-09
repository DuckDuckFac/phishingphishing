# 배포 가이드 (Deployment Guide)

본 디렉토리는 **블루-그린 배포(Blue-Green Deployment)**를 통한 무중단 배포를 위한 스크립트 및 설정 파일을 포함합니다.

---

## 📁 디렉토리 구조

```
infra/deployment/
├── README.md                              # 이 문서
├── deploy.sh                              # 블루-그린 배포 자동화 스크립트
├── docker-compose.blue.production.yml     # Blue 환경 설정
├── docker-compose.green.production.yml    # Green 환경 설정
├── docker-compose.production.yml          # 단일 환경 설정 (레거시)
├── .env.production.local                  # 프로덕션 환경변수 (gitignore, 배포 시 생성)
└── active-env.txt                         # 현재 활성 환경 추적 (gitignore)
```

---

## 🔄 블루-그린 배포란?

두 개의 동일한 프로덕션 환경(Blue, Green)을 유지하며, 한쪽에 새 버전을 배포하고 트래픽을 전환하는 무중단 배포 방식입니다.

### 장점
- **무중단 배포**: 사용자에게 서비스 중단 없음
- **빠른 롤백**: 문제 발생 시 즉시 이전 환경으로 복구
- **안전한 배포**: 새 버전 검증 후 트래픽 전환

### 배포 흐름

```
1. 현재 상태: Blue 환경 운영 중
2. Green 환경에 새 버전 배포
3. Green 환경 헬스체크
4. 트래픽을 Blue → Green으로 전환
5. Blue 환경 종료
6. 다음 배포 시에는 Blue에 배포 (반복)
```

---

## 🚀 배포 프로세스

### 자동 배포 (GitLab CI/CD)

main 브랜치에 푸시하면 자동으로 배포가 진행됩니다:

```yaml
# .gitlab-ci.yml
1. build-backend: Docker 이미지 빌드 및 레지스트리 푸시
2. deploy-backend: SSH로 배포 서버 접속 → deploy.sh 실행
```

### 수동 배포

배포 서버에서 직접 실행:

```bash
cd /home/devops/deployment/S13P31B104/infra

# 환경변수 설정
export BACKEND_IMAGE_NAME="phishing-backend"
export CI_COMMIT_SHA="abc123..."
export DEPLOY_PATH="/home/devops/deployment/S13P31B104"
export DOCKER_REGISTRY_URL="registry.example.com"
export DOCKER_REGISTRY_USER="user"
export DOCKER_REGISTRY_PASSWORD="pass"

# 배포 실행
bash deployment/deploy.sh
```

---

## 📋 deploy.sh 스크립트 동작

### 1단계: 현재 활성 환경 감지
```bash
# active-env.txt에서 읽거나, Caddyfile에서 자동 감지
CURRENT_COLOR=blue  # 예시
NEW_COLOR=green
```

### 2단계: 새 환경 시작
```bash
# Docker 이미지 pull
docker pull registry.example.com/phishing-backend:abc123

# Green 컨테이너 시작
docker compose -f docker-compose.green.production.yml up -d
```

### 3단계: 헬스체크 (최대 2분)
```bash
# 컨테이너 상태 확인
docker inspect phishing-backend-green
# Status: starting → healthy
```

**실패 시**: 새 컨테이너 중지, 배포 중단, 기존 환경 유지

### 4단계: 트래픽 전환
```bash
# Caddyfile 업데이트 (blue → green)
sed -i 's/phishing-backend-blue/phishing-backend-green/g' ../caddy/Caddyfile

# Caddy Admin API로 설정 로드
curl -X POST http://localhost:2019/load \
  -H "Content-Type: text/caddyfile" \
  --data-binary @Caddyfile
```

### 5단계: 이전 환경 종료
```bash
# Blue 컨테이너 중지
docker compose -f docker-compose.blue.production.yml stop
```

---

## ⚙️ Docker Compose 파일

### docker-compose.blue.production.yml / green.production.yml

```yaml
services:
  backend-blue:  # 또는 backend-green
    image: ${BACKEND_IMAGE}  # CI/CD에서 설정
    container_name: phishing-backend-blue
    env_file:
      - .env.production.local
    networks:
      - caddy-network  # Caddy와 연결
    healthcheck:
      test: ["CMD", "curl", "-f", "http://localhost:8080/actuator/health"]
      interval: 30s
      timeout: 10s
      retries: 3
      start_period: 300s  # 5분 시작 대기
    deploy:
      resources:
        limits:
          memory: 1G
          cpus: '0.5'
```

### 주요 설정
- **healthcheck**: Spring Boot Actuator 헬스 엔드포인트 사용
- **start_period**: 애플리케이션 시작 시간을 고려한 대기 시간
- **resources**: 리소스 제한으로 서버 안정성 확보

---

## 🔧 사전 준비사항

### 1. 배포 서버 설정

#### Caddy Admin API 포트 노출
```bash
cd /home/devops/deployment/S13P31B104/infra/caddy

# Caddyfile에 다음 설정 확인:
# {
#   admin 0.0.0.0:2019
# }

# docker-compose.yml에 포트 매핑 확인:
# ports:
#   - "127.0.0.1:2019:2019"

# Caddy 재시작
docker compose down
docker compose up -d

# API 테스트
curl -s http://localhost:2019/config/ | head -50
```

#### 초기 상태 파일 생성 (첫 배포 시만)
```bash
cd /home/devops/deployment/S13P31B104/infra

# 현재 Caddyfile에서 활성 환경 확인
grep "phishing-backend-" caddy/Caddyfile
# → phishing-backend-blue가 보이면 blue 사용

# 상태 파일 생성
echo "blue" > deployment/active-env.txt
```

### 2. GitLab CI/CD 환경변수 설정

다음 변수들을 GitLab Settings → CI/CD → Variables에 추가:

| 변수명 | 설명 | 예시 |
|--------|------|------|
| `BACKEND_IMAGE_NAME` | Docker 이미지 이름 | `phishing-backend` |
| `DOCKER_REGISTRY_URL` | Private Registry URL | `registry.example.com` |
| `DOCKER_REGISTRY_USER` | Registry 사용자명 | `admin` |
| `DOCKER_REGISTRY_PASSWORD` | Registry 비밀번호 | `secret123` |
| `SSH_HOST` | 배포 서버 호스트 | `123.45.67.89` |
| `SSH_USER` | SSH 사용자명 | `devops` |
| `SSH_PRIVATE_KEY` | SSH 개인키 | `-----BEGIN RSA...` |
| `DEPLOY_PATH` | 배포 경로 | `/home/devops/deployment/S13P31B104` |
| `PRODUCTION_ENV_FILE_B64` | .env 파일 (base64) | `BASE64_ENCODED_STRING` |

#### PRODUCTION_ENV_FILE_B64 생성 방법
```bash
# .env.production.local 파일을 base64로 인코딩
cat .env.production.local | base64 -w 0
# 출력된 문자열을 GitLab 환경변수에 등록
```

### 3. 네트워크 설정

```bash
# caddy-network가 존재하는지 확인
docker network ls | grep caddy-network

# 없다면 생성
docker network create caddy-network
```

---

## 🔍 상태 확인

### 현재 활성 환경 확인
```bash
# 상태 파일에서 확인
cat /home/devops/deployment/S13P31B104/infra/deployment/active-env.txt

# Caddyfile에서 확인
grep "phishing-backend-" /home/devops/deployment/S13P31B104/infra/caddy/Caddyfile

# Caddy API로 확인
curl -s http://localhost:2019/config/ | grep phishing-backend
```

### 컨테이너 상태 확인
```bash
# 실행 중인 백엔드 컨테이너 확인
docker ps | grep phishing-backend

# 헬스체크 상태 확인
docker inspect phishing-backend-blue | grep -A 10 Health
docker inspect phishing-backend-green | grep -A 10 Health
```

### 로그 확인
```bash
# 배포 스크립트 로그: GitLab CI/CD 파이프라인에서 확인

# 컨테이너 로그
docker logs phishing-backend-blue -f
docker logs phishing-backend-green -f

# Caddy 로그
docker logs caddy -f
```

---

## ⚠️ 트러블슈팅

### 문제 1: 헬스체크 실패

**증상**:
```
ERROR: green container failed to become healthy. Aborting deployment.
```

**원인**:
- 애플리케이션 시작 시간이 5분 이상 소요
- 데이터베이스/Redis 연결 실패
- 메모리 부족

**해결**:
```bash
# 로그 확인
docker logs phishing-backend-green --tail 100

# 리소스 확인
docker stats phishing-backend-green

# start_period 늘리기 (필요시)
# docker-compose.*.production.yml에서 start_period: 600s로 변경
```

### 문제 2: Caddy API 연결 실패

**증상**:
```
ERROR: Failed to load new Caddy configuration.
curl: (7) Failed to connect to localhost port 2019
```

**원인**:
- Caddy Admin API 포트가 호스트에 바인딩되지 않음
- Caddy 컨테이너 미실행

**해결**:
```bash
# Caddy 상태 확인
docker ps | grep caddy

# 포트 확인 (127.0.0.1:2019->2019/tcp가 있어야 함)
docker port caddy

# Caddy 재시작
cd /home/devops/deployment/S13P31B104/infra/caddy
docker compose down
docker compose up -d

# API 테스트
curl http://localhost:2019/
```

### 문제 3: Git checkout 충돌

**증상**:
```
error: Your local changes to the following files would be overwritten by checkout
```

**원인**:
- Caddyfile이 배포 중 수정되어 충돌 발생

**해결**:
- `.gitlab-ci.yml`에 이미 해결 로직 포함됨 (`git checkout -f`)
- 수동 배포 시:
```bash
git checkout -f ${CI_COMMIT_SHA}
```

### 문제 4: 두 컨테이너 모두 실행 중

**증상**:
```
phishing-backend-blue    running
phishing-backend-green   running
```

**원인**:
- 배포 스크립트가 정상 완료되지 않음
- 수동으로 컨테이너 시작

**해결**:
```bash
# 상태 파일 확인
cat deployment/active-env.txt
# → blue

# Green 컨테이너 중지 (blue가 활성화된 경우)
docker compose -f deployment/docker-compose.green.production.yml stop
```

---

## 🔄 수동 롤백

배포 후 문제가 발견되어 롤백이 필요한 경우:

### 방법 1: 이전 환경 재시작 (빠른 롤백)

```bash
cd /home/devops/deployment/S13P31B104/infra

# 현재 활성 환경 확인
CURRENT=$(cat deployment/active-env.txt)
echo "Current: $CURRENT"

# 이전 환경 결정
if [ "$CURRENT" = "blue" ]; then
  OLD="green"
else
  OLD="blue"
fi

# 1. 이전 환경 시작 (컨테이너가 중지만 된 상태)
docker compose -f deployment/docker-compose.${OLD}.production.yml start

# 2. Caddy 라우팅 변경
sed -i "s/phishing-backend-${CURRENT}/phishing-backend-${OLD}/g" caddy/Caddyfile

# 3. Caddy 리로드
cat caddy/Caddyfile | docker exec -i caddy curl -X POST http://localhost:2019/load \
  -H "Content-Type: text/caddyfile" --data-binary @-

# 4. 현재 환경 중지
docker compose -f deployment/docker-compose.${CURRENT}.production.yml stop

# 5. 상태 파일 업데이트
echo "$OLD" > deployment/active-env.txt
```

### 방법 2: 이전 커밋으로 재배포

```bash
# main 브랜치를 이전 커밋으로 강제 푸시
git reset --hard <이전-커밋-SHA>
git push origin main --force

# GitLab CI/CD가 자동으로 배포 시작
```

---

## 📊 모니터링

### Dozzle (로그 뷰어)
- URL: `https://k13b104.p.ssafy.io/dozzle`
- 실시간 컨테이너 로그 모니터링

### 헬스체크 엔드포인트
```bash
# Blue 환경 (내부)
curl http://localhost:8080/actuator/health

# Green 환경 (내부)
curl http://localhost:8081/actuator/health  # 포트가 다르다면

# Caddy를 통한 외부 접근 (actuator는 노출되지 않음)
```

---

## 🔐 보안 고려사항

### 1. Caddy Admin API
- **포트**: localhost(127.0.0.1)에만 바인딩
- **접근**: 배포 서버 내부에서만 가능
- **외부 차단**: Docker 포트 매핑으로 보호

### 2. 환경변수
- `.env.production.local`: Git에 커밋되지 않음
- GitLab CI/CD Variables: Masked 설정
- 민감 정보는 절대 코드에 하드코딩 금지

### 3. SSH 키
- SSH 개인키는 GitLab Protected Variable로 관리
- 배포 서버의 authorized_keys에 공개키 등록

---

## 📝 참고사항

### 배포 타이밍
- **권장**: 트래픽이 적은 시간대 (새벽 2-4시)
- **긴급 배포**: 핫픽스 시 즉시 배포 가능

### 배포 소요 시간
1. 이미지 빌드: 2-3분
2. 이미지 pull: 30초-1분
3. 컨테이너 시작: 1-2분
4. 헬스체크: 최대 2분
5. **총 소요 시간**: 약 5-8분

### Blue/Green 환경 정리
- 이전 환경 컨테이너는 중지만 됨 (삭제되지 않음)
- 디스크 공간 확보가 필요하면 주기적으로 정리:
```bash
# 중지된 컨테이너 삭제
docker container prune

# 사용하지 않는 이미지 삭제
docker image prune -a
```

---

## 🆘 문의 및 지원

- **Jira**: 배포 관련 이슈 등록
- **GitLab Issues**: CI/CD 파이프라인 문제
- **팀 채널**: 긴급 배포 지원

---

**Last Updated**: 2025-01-09
**Version**: 1.0.0