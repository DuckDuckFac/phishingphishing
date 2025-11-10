# Grafana 시작 가이드

Grafana를 처음 사용하시는 분들을 위한 단계별 가이드입니다.

## 1. Grafana 접속 및 로그인

1. 브라우저에서 `https://k13b104.p.ssafy.io/grafana` 접속
2. 로그인 정보 입력:
   - Username: `admin`
   - Password: `.env` 파일에 설정한 비밀번호 (기본값: `admin`)
3. 첫 로그인 시 비밀번호 변경 권장

## 2. 데이터 소스 확인

데이터 소스는 이미 자동으로 설정되어 있습니다.

1. 좌측 메뉴에서 **톱니바퀴 아이콘 (⚙️)** → **Data Sources** 클릭
2. **Prometheus** 데이터 소스 확인
3. **Test** 버튼 클릭 → "Data source is working" 메시지 확인

## 3. Explore로 메트릭 확인하기 (기본 사용법)

**Explore**는 쿼리를 테스트하고 데이터를 탐색하는 가장 쉬운 방법입니다.

### 3.1 Explore 열기

1. 좌측 메뉴에서 **나침반 아이콘 (🧭)** 또는 **Explore** 클릭
2. 상단에서 데이터 소스가 **Prometheus**인지 확인

### 3.2 간단한 쿼리 실행해보기

**Prometheus 자체 메트릭 확인** (현재 작동 중):

```promql
# CPU 사용량
process_cpu_seconds_total

# 메모리 사용량
process_resident_memory_bytes

# HTTP 요청 수
prometheus_http_requests_total
```

**실행 방법**:
1. Metrics browser 또는 Code 모드에서 위 쿼리 입력
2. **Run query** 버튼 클릭 (또는 Shift+Enter)
3. 그래프와 테이블로 결과 확인

### 3.3 시간 범위 설정

- 우측 상단에서 시간 범위 선택 (Last 5 minutes, Last 1 hour 등)
- **Refresh** 버튼으로 자동 갱신 설정 가능

## 4. 대시보드 생성하기

### 4.1 새 대시보드 만들기

1. 좌측 메뉴에서 **+ 아이콘** → **Dashboard** 클릭
2. **Add visualization** 클릭
3. 데이터 소스에서 **Prometheus** 선택

### 4.2 패널 설정

1. **Query** 탭에서 메트릭 쿼리 입력:
   ```promql
   process_resident_memory_bytes
   ```

2. **Panel options** (우측)에서 설정:
   - **Title**: "Prometheus 메모리 사용량"
   - **Description**: 선택사항

3. **Visualization** 유형 선택:
   - Time series (시계열 그래프)
   - Gauge (게이지)
   - Stat (통계)
   - Table (테이블)

4. **Apply** 버튼 클릭하여 패널 저장

### 4.3 대시보드 저장

1. 우측 상단 **💾 Save dashboard** 아이콘 클릭
2. 대시보드 이름 입력 (예: "Prometheus 모니터링")
3. **Save** 클릭

## 5. 커뮤니티 대시보드 가져오기

Grafana.com에서 공유된 대시보드를 가져올 수 있습니다.

### 5.1 Prometheus 대시보드 추천

1. **Prometheus 2.0 Overview** - ID: 3662
2. **Prometheus Stats** - ID: 2
3. **Node Exporter Full** - ID: 1860 (Node Exporter 설치 시)

### 5.2 대시보드 가져오기

1. 좌측 메뉴에서 **+ 아이콘** → **Import** 클릭
2. **Import via grafana.com** 필드에 Dashboard ID 입력 (예: 3662)
3. **Load** 버튼 클릭
4. **Select a Prometheus data source** 드롭다운에서 **Prometheus** 선택
5. **Import** 클릭

## 6. Spring Boot 메트릭 준비 (다음 배포 시)

현재 백엔드 메트릭이 비활성화되어 있습니다. 다음 배포 때 활성화하려면:

### 방법 1: 환경 변수로 적용 (빠름)

`infra/deployment/docker-compose.blue.production.yml`에 다음 추가:

```yaml
services:
  backend-blue:
    environment:
      SPRING_PROFILES_ACTIVE: prod
      MANAGEMENT_ENDPOINTS_WEB_EXPOSURE_INCLUDE: health,prometheus,metrics,info
      MANAGEMENT_ENDPOINT_PROMETHEUS_ENABLED: true
      MANAGEMENT_METRICS_EXPORT_PROMETHEUS_ENABLED: true
```

그 후:
```bash
cd infra/deployment
docker compose -f docker-compose.blue.production.yml restart
```

### 방법 2: 재빌드 (영구 적용)

`application.yml` 수정 사항이 포함된 코드를 커밋하고 CI/CD 파이프라인으로 배포합니다.

### 백엔드 메트릭 활성화 후

다음 대시보드를 가져오세요:

1. **JVM (Micrometer)** - Dashboard ID: 4701
2. **Spring Boot 2.1 Statistics** - Dashboard ID: 10280
3. **Spring Boot APM Dashboard** - Dashboard ID: 12900

## 7. 유용한 PromQL 쿼리 예제

백엔드 메트릭이 활성화되면 사용할 수 있는 쿼리:

```promql
# JVM 메모리 사용량
jvm_memory_used_bytes{application="backend"}

# HTTP 요청 속도 (초당 요청 수)
rate(http_server_requests_seconds_count{application="backend"}[5m])

# HTTP 평균 응답 시간
rate(http_server_requests_seconds_sum{application="backend"}[5m])
/
rate(http_server_requests_seconds_count{application="backend"}[5m])

# 에러율 (5xx 에러)
sum(rate(http_server_requests_seconds_count{application="backend",status=~"5.."}[5m]))
/
sum(rate(http_server_requests_seconds_count{application="backend"}[5m]))

# 활성 쓰레드 수
jvm_threads_live_threads{application="backend"}

# GC 일시 정지 시간
rate(jvm_gc_pause_seconds_sum{application="backend"}[5m])
```

## 8. 알림 설정 (선택사항)

### 8.1 Alert Rule 생성

1. 대시보드 패널 편집
2. **Alert** 탭 선택
3. **Create alert rule** 클릭
4. 조건 설정:
   - **Threshold**: 임계값 설정
   - **Evaluate every**: 평가 주기
   - **For**: 조건 지속 시간

### 8.2 Notification Channel 설정

1. 좌측 메뉴 **종 아이콘 (🔔)** → **Contact points** 클릭
2. **Add contact point** 클릭
3. 알림 방법 선택:
   - Email
   - Slack
   - Webhook
   - Discord

## 9. 팁과 모범 사례

### 9.1 시각화 유형 선택

| 데이터 유형 | 추천 시각화 |
|-----------|----------|
| 시계열 데이터 (CPU, 메모리) | Time series |
| 현재 상태 (온도, 사용률) | Gauge, Stat |
| 비교 (여러 서버) | Bar chart |
| 로그 카운트 | Bar gauge |

### 9.2 쿼리 최적화

- 시간 범위를 적절히 제한 (`[5m]`, `[1h]`)
- `rate()` 함수로 변화율 계산
- `sum()`, `avg()` 등 집계 함수 활용

### 9.3 대시보드 구성

- 중요한 메트릭을 상단에 배치
- 관련된 메트릭을 그룹화 (Row 사용)
- 변수를 사용하여 동적 대시보드 생성

## 10. 문제 해결

### "No data" 표시

1. 시간 범위 확인 (우측 상단)
2. 데이터 소스 연결 확인 (Configuration → Data Sources)
3. Prometheus 타겟 상태 확인:
   ```bash
   docker exec prometheus wget -qO- http://localhost:9090/api/v1/targets
   ```

### 느린 쿼리

- 시간 범위 줄이기
- 집계 함수 사용
- Recording rules 고려 (Prometheus 설정)

## 참고 자료

- [Grafana 공식 문서](https://grafana.com/docs/grafana/latest/)
- [PromQL 가이드](https://prometheus.io/docs/prometheus/latest/querying/basics/)
- [Grafana 대시보드 갤러리](https://grafana.com/grafana/dashboards/)