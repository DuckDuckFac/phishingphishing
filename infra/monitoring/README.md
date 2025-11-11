# Monitoring Stack (Prometheus + Grafana)

이 디렉토리는 피싱피싱 프로젝트의 모니터링 스택을 관리합니다.

## 구성 요소

- **Prometheus**: 메트릭 수집 및 저장
- **Grafana**: 데이터 시각화 대시보드

## 디렉토리 구조

```
infra/monitoring/
├── docker-compose.yml              # Docker Compose 설정
├── prometheus/
│   └── prometheus.yml              # Prometheus 설정 파일
└── grafana/
    └── provisioning/
        ├── datasources/
        │   └── prometheus.yml      # Prometheus 데이터 소스 자동 설정
        └── dashboards/
            └── dashboard.yml       # 대시보드 프로비저닝 설정
```

## 시작하기

### 1. 환경 변수 설정 (선택사항)

Grafana 관리자 비밀번호를 변경하려면 환경 변수를 설정하세요.

```bash
# .env 파일 생성 또는 수정
echo "GRAFANA_ADMIN_PASSWORD=your_secure_password" >> .env
```

설정하지 않으면 기본값 `admin`이 사용됩니다.

### 2. 네트워크 준비

모니터링 스택은 `caddy-network`를 사용합니다. Caddy가 실행 중이면 자동으로 생성되어 있습니다.

```bash
# 필요시 수동으로 생성
docker network create caddy-network
```

### 3. 모니터링 스택 실행

```bash
cd infra/monitoring
docker compose up -d
```

### 4. Caddy 재시작 (Caddyfile 변경 적용)

Grafana 리버스 프록시 설정을 적용하기 위해 Caddy를 재시작합니다.

```bash
cd infra/caddy
docker compose restart caddy
```

### 5. 서비스 접속

- **Grafana**: https://k13b104.p.ssafy.io/grafana
  - 기본 계정: `admin` / `admin` (또는 설정한 비밀번호)
  - 첫 로그인 후 비밀번호 변경 권장
- **Prometheus**: 내부 전용 (Grafana를 통해 접근)

### 6. 백엔드 서비스 시작

모니터링 대상인 백엔드 서비스를 시작합니다.

```bash
cd infra/deployment
docker compose -f docker-compose.blue.production.yml up -d
# 또는
docker compose -f docker-compose.green.production.yml up -d
```

## Prometheus 설정

### 메트릭 수집 대상

`prometheus/prometheus.yml` 파일에서 다음 서비스를 모니터링합니다:

- **prometheus**: Prometheus 자체 메트릭
- **phishing-backend**: Spring Boot 백엔드 애플리케이션
  - 엔드포인트: `/actuator/prometheus`
  - 스크랩 주기: 10초

### Blue-Green 배포 모니터링

Blue-Green 배포 환경을 사용하는 경우, `prometheus.yml`에서 해당 설정의 주석을 제거하세요.

## Grafana 대시보드

### 데이터 소스

Prometheus 데이터 소스는 자동으로 프로비저닝됩니다.

### 추천 대시보드

Spring Boot 애플리케이션 모니터링을 위한 추천 대시보드:

1. **JVM (Micrometer)** - Dashboard ID: 4701
2. **Spring Boot 2.1 Statistics** - Dashboard ID: 10280
3. **Spring Boot APM Dashboard** - Dashboard ID: 12900

#### 대시보드 가져오기

1. Grafana 로그인
2. 좌측 메뉴에서 `+` → `Import` 선택
3. Dashboard ID 입력 (예: 4701)
4. Prometheus 데이터 소스 선택
5. `Import` 클릭

## 확인 사항

### 백엔드 메트릭 확인

백엔드가 정상적으로 메트릭을 노출하는지 확인 (서버 내부에서):

```bash
# Blue 환경
docker exec -it phishing-backend-blue curl -s http://localhost:8080/actuator/prometheus | head -20

# Green 환경
docker exec -it phishing-backend-green curl -s http://localhost:8080/actuator/prometheus | head -20
```

### Prometheus 타겟 확인

Grafana를 통해 Prometheus 타겟 상태 확인:
1. Grafana 접속: https://k13b104.p.ssafy.io/grafana
2. Explore 메뉴 선택
3. Prometheus 데이터 소스 선택

또는 서버 내부에서 직접 확인:

```bash
docker exec -it prometheus wget -qO- http://localhost:9090/api/v1/targets
```

모든 타겟이 `"health":"up"` 상태여야 합니다.

## 모니터링 중지

```bash
cd infra/monitoring
docker compose down
```

데이터를 포함하여 완전히 삭제:

```bash
docker compose down -v
```

## 리소스 설정

각 서비스의 리소스 제한:

- **Prometheus**:
  - 메모리: 최대 512MB, 예약 256MB
  - CPU: 최대 0.5 코어, 예약 0.25 코어
  - 데이터 보존 기간: 30일

- **Grafana**:
  - 메모리: 최대 512MB, 예약 256MB
  - CPU: 최대 0.5 코어, 예약 0.25 코어

## 보안 고려사항

### 포트 노출

- **Prometheus**: 내부 네트워크만 접근 가능 (포트 미노출)
- **Grafana**: Caddy 리버스 프록시를 통해서만 접근 가능
- 모든 서비스는 `caddy-network` 내부에서만 통신

### Prometheus 직접 접근이 필요한 경우

Prometheus UI에 직접 접근이 필요하면 Caddyfile에서 주석을 해제하고 Basic Auth를 설정하세요:

```bash
# 비밀번호 해시 생성 (Caddy 컨테이너 내부에서)
docker exec -it caddy caddy hash-password --plaintext 'your_password'

# Caddyfile에 해시 추가 후 Caddy 재시작
docker compose -C infra/caddy restart caddy
```

### 비밀번호 변경 권장

프로덕션 환경에서는 반드시 Grafana 관리자 비밀번호를 변경하세요:

```bash
# .env 파일에 설정
GRAFANA_ADMIN_PASSWORD=강력한_비밀번호_입력
```

## 트러블슈팅

### Prometheus가 백엔드 메트릭을 수집하지 못하는 경우

1. 백엔드가 실행 중인지 확인
   ```bash
   docker ps | grep phishing-backend
   ```

2. 백엔드와 Prometheus가 같은 네트워크에 있는지 확인
   ```bash
   docker network inspect caddy-network
   ```

3. Prometheus 로그 확인
   ```bash
   docker logs prometheus
   ```

4. 컨테이너 이름 확인 (Blue/Green 배포)
   ```bash
   # prometheus.yml의 타겟 이름과 실제 컨테이너 이름이 일치하는지 확인
   docker ps --filter "name=phishing-backend"
   ```

### Grafana에서 데이터가 표시되지 않는 경우

1. Prometheus 데이터 소스가 정상인지 확인 (Configuration → Data Sources)
2. Prometheus에서 데이터가 수집되고 있는지 확인
3. 대시보드의 시간 범위 확인

### Grafana 접속이 안 되는 경우

1. Caddy가 실행 중인지 확인
   ```bash
   docker ps | grep caddy
   ```

2. Caddyfile 문법 확인
   ```bash
   docker exec -it caddy caddy validate --config /etc/caddy/Caddyfile
   ```

3. Caddy 로그 확인
   ```bash
   docker logs caddy
   ```

## 향후 확장

- **Loki**: 로그 수집 및 분석 (PLG 스택 완성)
- **AlertManager**: 알림 관리
- **Node Exporter**: 시스템 메트릭 수집
- **cAdvisor**: 컨테이너 메트릭 수집
- **Redis Exporter**: Redis 메트릭 수집