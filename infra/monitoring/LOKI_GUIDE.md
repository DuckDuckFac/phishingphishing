# Loki 사용 가이드

## PLG 스택이란?

**P**rometheus + **L**oki + **G**rafana = 완전한 모니터링 솔루션

```
┌──────────────────────────────────────────────┐
│              Grafana                         │
│        (통합 시각화 대시보드)                  │
└────────────┬──────────────┬──────────────────┘
             │              │
             ▼              ▼
      ┌───────────┐   ┌──────────┐
      │Prometheus │   │   Loki   │
      │ (메트릭)  │   │  (로그)  │
      └───────────┘   └─────▲────┘
                            │
                        ┌───┴────┐
                        │Promtail│
                        │(수집기)│
                        └────────┘
```

## Loki 시작하기

### 1. Loki 스택 실행

```bash
cd infra/monitoring

# 스택 시작 (Prometheus, Grafana, Loki, Promtail)
docker compose up -d

# 상태 확인
docker ps | grep -E "loki|promtail"
```

### 2. 로그 수집 확인

```bash
# Promtail이 로그를 수집하고 있는지 확인
docker logs promtail

# Loki에 로그가 들어오고 있는지 확인
docker exec loki wget -qO- http://localhost:3100/loki/api/v1/label/job/values
```

**예상 출력**:
```json
{"status":"success","data":["backend","grafana","prometheus"]}
```

### 3. Grafana에서 Loki 확인

1. Grafana 접속: https://k13b104.p.ssafy.io/grafana
2. **Explore (🧭)** 메뉴 클릭
3. 상단 데이터 소스 드롭다운에서 **Loki** 선택
4. 로그 확인 완료!

## LogQL 쿼리 기본

LogQL은 Prometheus의 PromQL과 유사한 로그 쿼리 언어입니다.

### 기본 문법

```logql
{라벨 선택자} |= "필터" | 추가 처리
```

### 1. 라벨 선택자 (Label Selector)

특정 컨테이너/서비스의 로그 선택:

```logql
# 백엔드 로그
{job="backend"}

# Blue 환경 로그
{job="backend", deployment="blue"}

# Green 환경 로그
{job="backend", deployment="green"}

# Prometheus 로그
{job="prometheus"}

# Grafana 로그
{job="grafana"}

# 특정 컨테이너
{container="phishing-backend-blue"}
```

### 2. 라인 필터 (Line Filter)

로그 내용으로 필터링:

```logql
# ERROR가 포함된 로그
{job="backend"} |= "ERROR"

# WARN이 포함된 로그
{job="backend"} |= "WARN"

# ERROR 또는 WARN
{job="backend"} |~ "ERROR|WARN"

# ERROR 제외
{job="backend"} != "ERROR"

# 정규식으로 필터링
{job="backend"} |~ "^\\d{4}-\\d{2}-\\d{2}.*ERROR"
```

### 3. 파서 (Parser)

로그 파싱 및 구조화:

```logql
# JSON 로그 파싱
{job="backend"} | json

# 로그 레벨 추출
{job="backend"} | logfmt | level="ERROR"

# 패턴 매칭
{job="backend"} | pattern `<timestamp> <level> <message>`

# 정규식으로 필드 추출
{job="backend"} | regexp "level=(?P<level>\\w+)"
```

### 4. 라인 포맷 (Line Format)

출력 형식 지정:

```logql
# 특정 필드만 출력
{job="backend"} | json | line_format "{{.level}}: {{.message}}"

# 타임스탬프와 메시지
{job="backend"} | line_format "{{.timestamp}} - {{.message}}"
```

### 5. 라벨 필터 (Label Filter)

추출된 라벨로 필터링:

```logql
# 로그 레벨이 ERROR인 것만
{job="backend"} | json | level="ERROR"

# HTTP 상태 코드가 5xx인 것만
{job="backend"} | json | status >= 500
```

## 실용적인 쿼리 예제

### 백엔드 모니터링

#### 1. 에러 로그만 보기

```logql
{job="backend"} |= "ERROR"
```

#### 2. Exception 추적

```logql
{job="backend"} |~ "Exception|Error"
| line_format "{{.message}}"
```

#### 3. 특정 API 경로 로그

```logql
{job="backend"} |~ "/api/v1/.*"
```

#### 4. SQL 쿼리 로그

```logql
{job="backend"} |= "Hibernate"
| line_format "{{.message}}"
```

#### 5. 느린 쿼리 찾기

```logql
{job="backend"} |~ "took (\\d+)ms"
| regexp "took (?P<duration>\\d+)ms"
| duration > 1000
```

### 로그 집계 및 분석

#### 6. 초당 에러 카운트

```logql
sum(rate({job="backend"} |= "ERROR" [5m]))
```

#### 7. 로그 레벨별 분포

```logql
sum by(level) (rate({job="backend"} | json [5m]))
```

#### 8. 컨테이너별 에러 수

```logql
sum by(container) (count_over_time({job="backend"} |= "ERROR" [1h]))
```

#### 9. HTTP 상태 코드 분포

```logql
sum by(status) (
  rate({job="backend"} |~ "status=\\d{3}" [5m])
)
```

#### 10. 상위 10개 에러 패턴

```logql
topk(10,
  sum by(message) (
    count_over_time({job="backend"} |= "ERROR" [1h])
  )
)
```

### Blue/Green 배포 비교

#### 11. Blue vs Green 에러 비율

```logql
# Blue
sum(rate({job="backend", deployment="blue"} |= "ERROR" [5m]))

# Green
sum(rate({job="backend", deployment="green"} |= "ERROR" [5m]))
```

#### 12. 배포 환경별 로그 볼륨

```logql
sum by(deployment) (
  rate({job="backend"} [5m])
)
```

## Grafana에서 Loki 사용하기

### Explore에서 로그 보기

1. **Explore** 메뉴 열기
2. 데이터 소스: **Loki** 선택
3. 쿼리 입력:
   ```logql
   {job="backend"} |= "ERROR"
   ```
4. **Run query** 클릭
5. 로그 스트림 확인

### 유용한 Explore 기능

**1. 시간 범위 선택**
- 우측 상단에서 시간 범위 선택
- 특정 시간대의 로그 검색

**2. Live 모드**
- **Live** 토글 활성화
- 실시간 로그 스트리밍 (Dozzle처럼)

**3. 로그 상세 보기**
- 로그 라인 클릭
- JSON 필드, 라벨 확인

**4. Context 보기**
- 로그 라인 옆 **Show context** 클릭
- 전후 로그 확인

### 대시보드에 로그 패널 추가

#### 방법 1: 로그 패널 (Logs Panel)

1. 대시보드 편집 → **Add** → **Visualization**
2. 시각화 타입: **Logs**
3. 데이터 소스: **Loki**
4. 쿼리:
   ```logql
   {job="backend"} |= "ERROR"
   ```
5. **Apply**

#### 방법 2: 로그 카운트 그래프 (Time Series)

1. **Add** → **Visualization**
2. 시각화 타입: **Time series**
3. 데이터 소스: **Loki**
4. 쿼리:
   ```logql
   sum(rate({job="backend"} |= "ERROR" [5m]))
   ```
5. Panel options:
   - Title: "에러 로그 추이"
   - Unit: "reqps"
6. **Apply**

#### 방법 3: 로그 레벨 분포 (Bar Gauge)

1. **Add** → **Visualization**
2. 시각화 타입: **Bar gauge**
3. 쿼리:
   ```logql
   sum by(level) (count_over_time({job="backend"} | json [5m]))
   ```
4. Legend: `{{level}}`
5. **Apply**

### 메트릭과 로그 연결

같은 대시보드에 Prometheus와 Loki를 함께 사용:

```
┌─────────────────────────────────────────┐
│ Row 1: 시스템 메트릭 (Prometheus)        │
├────────────┬────────────┬───────────────┤
│ CPU 사용률 │ 메모리     │ HTTP 요청/초  │
└────────────┴────────────┴───────────────┘

┌─────────────────────────────────────────┐
│ Row 2: 로그 (Loki)                       │
├─────────────────────────────────────────┤
│ 에러 로그 추이 (Time series)             │
├─────────────────────────────────────────┤
│ 최근 에러 로그 (Logs panel)              │
└─────────────────────────────────────────┘
```

**메트릭 스파이크 → 로그 확인 → 원인 파악**

## 로그 기반 알림

Loki 쿼리로 알림 설정:

### 예: 에러 로그 임계값 알림

1. 로그 카운트 패널 생성
2. **Alert** 탭 선택
3. **Create alert rule**
4. 조건:
   ```logql
   sum(rate({job="backend"} |= "ERROR" [5m])) > 10
   ```
5. **Evaluate every**: 1m
6. **For**: 5m (5분 동안 지속)
7. Contact point 설정

## 최적화 팁

### 1. 쿼리 성능

```logql
# ❌ 느림 - 모든 로그 스캔
{job="backend"}

# ✅ 빠름 - 필터 추가
{job="backend"} |= "ERROR"

# ✅ 더 빠름 - 시간 범위 제한
{job="backend"} |= "ERROR" [5m]
```

### 2. 라벨 카디널리티

- **좋은 라벨**: job, deployment, container (소수)
- **나쁜 라벨**: user_id, request_id (많음)

### 3. 로그 보존 기간

현재 설정: **7일** (loki-config.yml)

변경하려면:
```yaml
limits_config:
  retention_period: 168h  # 7일
```

## Loki vs Dozzle 비교 사용

| 상황 | 도구 | 이유 |
|------|------|------|
| 실시간 디버깅 | Dozzle | 빠르고 간단 |
| 에러 패턴 분석 | Loki | 히스토리 검색 |
| 대시보드 구성 | Loki | Grafana 통합 |
| 로그 보관 | Loki | 장기 저장 |
| 알림 설정 | Loki | 로그 기반 알림 |

**권장: 둘 다 사용** ✅

## 문제 해결

### Promtail이 로그를 수집하지 못함

```bash
# Promtail 로그 확인
docker logs promtail

# Docker 소켓 권한 확인
ls -la /var/run/docker.sock

# 네트워크 확인
docker exec promtail ping -c 1 loki
```

### Loki에 데이터가 없음

```bash
# Loki 상태 확인
docker exec loki wget -qO- http://localhost:3100/ready

# 라벨 확인
docker exec loki wget -qO- http://localhost:3100/loki/api/v1/label/__name__/values
```

### Grafana에서 "No data" 표시

1. 시간 범위 확인 (Last 15 minutes로 변경)
2. 데이터 소스 연결 확인 (Configuration → Data Sources → Loki)
3. 쿼리 단순화: `{job="backend"}`

## LogQL 치트시트

| 작업 | 쿼리 |
|------|------|
| 모든 로그 | `{job="backend"}` |
| 에러만 | `{job="backend"} |= "ERROR"` |
| 정규식 매칭 | `{job="backend"} |~ "ERROR\|WARN"` |
| 에러 제외 | `{job="backend"} != "ERROR"` |
| JSON 파싱 | `{job="backend"} | json` |
| 필드 필터 | `{job="backend"} | json | level="ERROR"` |
| 카운트 | `count_over_time({job="backend"}[5m])` |
| 비율 | `rate({job="backend"}[5m])` |
| 합계 | `sum(rate({job="backend"}[5m]))` |
| 그룹화 | `sum by(level)(rate({job="backend"}[5m]))` |

## 다음 단계

- [ ] Grafana Explore에서 로그 확인
- [ ] 백엔드 에러 로그 대시보드 생성
- [ ] 로그 기반 알림 설정
- [ ] Prometheus 메트릭과 함께 분석

## 참고 자료

- [Loki 공식 문서](https://grafana.com/docs/loki/latest/)
- [LogQL 가이드](https://grafana.com/docs/loki/latest/logql/)
- [Promtail 설정](https://grafana.com/docs/loki/latest/clients/promtail/)