# Dozzle 설정

이 디렉토리는 Dozzle 서비스 설정을 위한 파일들을 포함합니다. Dozzle은 실행 중인 Docker 컨테이너의 로그를 실시간으로 모니터링할 수 있는 웹 기반 도구입니다.

## 파일 설명

- `docker-compose.yml`: Docker Compose를 사용하여 Dozzle 서비스를 정의합니다. 이 설정은 Dozzle을 `/dozzle` 기본 경로로 실행하고 간단한 사용자 인증을 활성화합니다.
- `dozzle-data/users.yml`: Dozzle 대시보드에 접근할 수 있는 사용자 계정 정보를 정의합니다. 비밀번호는 해시되어 저장됩니다.

## 서비스 관리

### 서비스 시작

```bash
docker-compose up -d
```

### 서비스 중지

```bash
docker-compose down
```

## 접속 정보

서비스가 실행되면 Caddy reverse proxy를 통해 `https://<your-domain>/dozzle` 주소로 Dozzle 대시보드에 접근할 수 있습니다. `users.yml`에 정의된 사용자 이름과 비밀번호로 로그인해야 합니다.

## 사용자 관리

`dozzle-data/users.yml` 파일을 수정하여 사용자를 추가, 제거 또는 변경할 수 있습니다. 비밀번호는 bcrypt로 해시된 값이어야 합니다.

### 새로운 해시 비밀번호 생성

Dozzle의 내장 기능을 사용하여 새로운 해시 비밀번호를 생성할 수 있습니다. 다음 Docker 명령어를 실행하세요:

```bash
docker run -it --rm amir20/dozzle generate [your_id] --password [your_password]
```

`[your_id]`, `[your_password]` 부분을 원하는 비밀번호로 변경하여 실행하면, 터미널에 해시된 비밀번호가 출력됩니다. 이 값을 `dozzle-data/users.yml` 파일에 복사하여 사용자의 `password` 필드에 붙여넣으세요.
