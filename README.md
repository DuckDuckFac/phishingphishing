# 피싱피싱 (PhishingPhishing)

> 음성 피싱(보이스피싱) 사기 피해를 예방하기 위한 모바일 애플리케이션 서비스

## 🚀 주요 기능

- 실시간 통화 내용 분석을 통한 피싱 의심 상황 감지

## 🛠️ 기술 스택

- **Frontend**: Android (Kotlin, Jetpack Compose)
- **Backend**: Java 21, Spring Boot 3
- **Database**: MySQL, MongoDB, Redis
- **DevOps**: Docker, Docker Compose, GitLab CI/CD

## 🏁 로컬 환경에서 시작하기

로컬 환경에서 Docker를 사용하여 전체 서비스를 실행할 수 있습니다.

### 1. 사전 준비

- [Docker](https://www.docker.com/get-started)가 설치되어 있어야 합니다.

### 2. 환경 변수 설정

프로젝트 루트 디렉토리에서 `.env.local.example` 파일을 복사하여 `.env` 파일을 생성합니다.

```bash
cp .env.local.example .env
```

생성된 `.env` 파일을 열어 아래 항목들의 `your_...` 부분을 실제 값으로 수정해야 합니다. 특히 카카오 로그인을 테스트하려면 실제 발급받은 키를 입력해야 합니다.

- `KAKAO_CLIENT_ID`
- `KAKAO_CLIENT_SECRET`
- 그 외 필요한 로컬 DB 접속 정보 등

일부 환경 변수(예: `JWT_SECRET_KEY`)는 Base64로 인코딩된 문자열이어야 합니다. `.env.local.example` 파일을 참조하여 형식에 맞게 입력해주세요.

### 3. 서비스 실행

아래 명령어를 실행하여 백엔드와 데이터베이스 등 모든 서비스를 시작합니다.

```bash
# --env-file 플래그로 .env 파일을 명시하거나,
# .env 파일 이름을 사용하는 경우 플래그 생략 가능
docker compose -f docker-compose.local.yml --env-file .env up --build -d
```

### 4. 서비스 종료

실행 중인 모든 서비스를 중지하고 컨테이너를 삭제하려면 아래 명령어를 사용합니다.

```bash
docker compose -f docker-compose.local.yml down
```

데이터까지 모두 삭제하려면 `-v` 옵션을 추가합니다.

```bash
docker compose -f docker-compose.local.yml down -v
```

## 📖 API 문서

백엔드 서비스가 실행되면, 아래 주소에서 Swagger API 문서를 확인할 수 있습니다.

- **Swagger UI**: [http://localhost:8080/swagger-ui/index.html](http://localhost:8080/swagger-ui/index.html)

## 📂 디렉토리 구조

```
.
├── app/         # 안드로이드 애플리케이션 소스 코드
├── backend/     # Spring Boot 백엔드 API 서버 소스 코드
├── document/    # 프로젝트 관련 문서 (ERD, 기능 명세서 등)
└── infra/       # GitLab Runner 등 인프라 관련 설정
```
