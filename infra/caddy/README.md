# Caddy Reverse Proxy 설정

이 디렉토리에는 Caddy reverse proxy 설정을 위한 파일들이 포함되어 있습니다.

## 파일 설명

- `Caddyfile`: Caddy 서버의 reverse proxy 규칙을 정의합니다.

- `docker-compose.yml`: Docker Compose를 사용하여 Caddy 서비스를 정의합니다. `Caddyfile`을 Caddy 컨테이너에 마운트하고, 필요한 네트워크 및 볼륨을 설정합니다.

## 서비스 관리

### 서비스 시작

```bash
docker-compose up -d
```

### 서비스 중지

```bash
docker-compose down
```

### Caddy 설정 리로드

Caddyfile을 수정한 후, 변경 사항을 적용하려면 Caddy 서비스를 리로드해야 합니다. 다음 명령어를 사용하여 Caddy 컨테이너 내부에서 `caddy reload` 명령을 실행할 수 있습니다.

```bash
docker-compose exec caddy caddy reload --config /etc/caddy/Caddyfile
```

이 명령어는 `caddy` 서비스 컨테이너에 접속하여 `/etc/caddy/Caddyfile`에 정의된 설정을 다시 로드하도록 지시합니다. 이는 서비스 중단 없이 새로운 설정을 적용하는 데 유용합니다.
