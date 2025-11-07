# 데이터베이스 설정

이 디렉토리는 프로젝트에서 사용하는 데이터베이스 관련 설정을 포함합니다.

## Redis

`redis` 디렉토리에는 Redis 데이터베이스를 Docker 컨테이너로 실행하기 위한 설정 파일이 있습니다.

### 설정 방법

1.  `.env.example` 파일을 복사하여 `.env` 파일을 생성합니다.

    ```bash
    cp redis/.env.example redis/.env
    ```

2.  `redis/.env` 파일을 열어 `REDIS_PASSWORD` 환경 변수에 원하는 Redis 비밀번호를 설정합니다.

### 서비스 관리

Redis 서비스를 시작하거나 중지하려면 `redis` 디렉토리로 이동하여 다음 명령어를 실행합니다.

#### 서비스 시작

```bash
cd redis
docker-compose up -d
```

#### 서비스 중지

```bash
cd redis
docker-compose down
```

### Docker Compose 설정 (`redis/docker-compose.yml`)

-   **이미지**: `redis:8.2.2`
-   **컨테이너 이름**: `redis-db-production`
-   **네트워크**: `caddy-network` (외부 네트워크로 연결)
-   **인증**: `.env` 파일의 `REDIS_PASSWORD`를 사용하여 비밀번호 인증을 활성화합니다.
