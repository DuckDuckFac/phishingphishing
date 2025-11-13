# Grafana 빠른 시작 - 백엔드 메트릭 보기

## 1. Grafana에서 백엔드와 Prometheus 메트릭 구분하기

Grafana에서 `process_resident_memory_bytes`를 보고 계시다면, 그것은 **Prometheus 자체의 메트릭**입니다.

### 메트릭 구분 방법: 라벨(Labels) 사용

Prometheus는 **라벨**로 메트릭의 출처를 구분합니다:

| 라벨 | 의미 |
|------|------|
| `job="prometheus"` | Prometheus 자체 메트릭 |
| `job="phishing-backend-blue"` | 백엔드 Blue 환경 |
| `job="phishing-backend-green"` | 백엔드 Green 환경 |
| `application="backend"` | 백엔드 애플리케이션 (Blue/Green 모두) |

## 2. Grafana에서 백엔드 메트릭 보기

### Explore에서 확인

1. Grafana 접속: https://k13b104.p.ssafy.io/grafana
2. 좌측 메뉴 **Explore (🧭)** 클릭

### 백엔드만 보는 쿼리 예제

```promql
# ❌ 잘못된 방법 - Prometheus 메트릭도 포함됨
process_resident_memory_bytes

# ✅ 올바른 방법 - 백엔드만 필터링
process_resident_memory_bytes{job="phishing-backend-blue"}

# ✅ Blue + Green 모두 보기
process_resident_memory_bytes{application="backend"}
```

## 3. Spring Boot 전용 메트릭 (백엔드에만 있는 메트릭)

이 메트릭들은 **백엔드에서만** 수집되므로 별도 필터링 불필요:

### JVM 메모리
```promql
# Heap 메모리 사용량
jvm_memory_used_bytes{area="heap"}

# Non-Heap 메모리 사용량
jvm_memory_used_bytes{area="nonheap"}

# Heap 메모리 사용률 (%)
(jvm_memory_used_bytes{area="heap"} / jvm_memory_max_bytes{area="heap"}) * 100
```

### HTTP 요청 메트릭
```promql
# 초당 HTTP 요청 수
rate(http_server_requests_seconds_count[5m])

# 평균 응답 시간 (초)
rate(http_server_requests_seconds_sum[5m])
/
rate(http_server_requests_seconds_count[5m])

# URI별 요청 수 (상위 10개)
topk(10, sum by(uri) (rate(http_server_requests_seconds_count[5m])))

# 상태 코드별 요청 수
sum by(status) (rate(http_server_requests_seconds_count[5m]))

# 에러율 (5xx 에러 비율)
sum(rate(http_server_requests_seconds_count{status=~"5.."}[5m]))
/
sum(rate(http_server_requests_seconds_count[5m])) * 100
```

### 쓰레드
```promql
# 활성 쓰레드 수
jvm_threads_live_threads

# 데몬 쓰레드 수
jvm_threads_daemon_threads

# 피크 쓰레드 수
jvm_threads_peak_threads
```

### Garbage Collection
```promql
# GC 일시정지 시간 (초당)
rate(jvm_gc_pause_seconds_sum[5m])

# GC 발생 횟수
rate(jvm_gc_pause_seconds_count[5m])

# GC별 일시정지 시간
sum by(action, cause) (rate(jvm_gc_pause_seconds_sum[5m]))
```

### 데이터베이스 커넥션 (HikariCP)
```promql
# 활성 커넥션 수
hikaricp_connections_active

# 유휴 커넥션 수
hikaricp_connections_idle

# 총 커넥션 수
hikaricp_connections

# 대기 중인 쓰레드 수
hikaricp_connections_pending
```

### 시스템
```promql
# CPU 사용률 (%)
system_cpu_usage * 100

# 프로세스 CPU 사용률 (%)
process_cpu_usage * 100

# 디스크 여유 공간 (GB)
disk_free_bytes / 1024 / 1024 / 1024
```

## 4. Blue vs Green 환경 비교

배포 중 두 환경을 비교하려면:

```promql
# Blue 환경 메모리
jvm_memory_used_bytes{job="phishing-backend-blue", area="heap"}

# Green 환경 메모리
jvm_memory_used_bytes{job="phishing-backend-green", area="heap"}

# 두 환경 모두 한 그래프에 표시
jvm_memory_used_bytes{application="backend", area="heap"}
```

Grafana에서 **Legend** 설정을 `{{job}}`로 하면 Blue/Green을 구분해서 표시합니다.

## 5. 대시보드 빠르게 만들기

### 방법 1: 커뮤니티 대시보드 Import (가장 빠름)

1. **+ 아이콘** → **Import**
2. Dashboard ID 입력:
   - **4701** - JVM (Micrometer) - 추천! ⭐
   - **10280** - Spring Boot 2.1 Statistics
   - **12900** - Spring Boot APM Dashboard
3. Prometheus 데이터 소스 선택
4. **Import** 클릭

### 방법 2: 직접 만들기

1. **+ 아이콘** → **Dashboard** → **Add visualization**
2. 쿼리 입력:
   ```promql
   jvm_memory_used_bytes{application="backend", area="heap"}
   ```
3. **Panel options**:
   - Title: "JVM Heap 메모리 사용량"
   - Unit: bytes (SI)
4. **Legend**: `{{job}} - {{id}}`
5. **Apply** → **Save dashboard**

## 6. 유용한 패널 구성 예제

### 대시보드 레이아웃 추천

```
┌─────────────────────────────────────────────┐
│ Row 1: 시스템 개요                            │
├──────────┬──────────┬──────────┬────────────┤
│ CPU 사용률│ 메모리   │활성쓰레드│HTTP 요청/초 │
│  (Gauge) │ (Gauge) │ (Stat)  │(Graph)     │
└──────────┴──────────┴──────────┴────────────┘

┌─────────────────────────────────────────────┐
│ Row 2: JVM 메모리                            │
├──────────────────┬─────────────────────────┤
│ Heap 메모리      │ GC 일시정지 시간         │
│ (Time series)   │ (Time series)          │
└──────────────────┴─────────────────────────┘

┌─────────────────────────────────────────────┐
│ Row 3: HTTP 요청                             │
├──────────────────┬─────────────────────────┤
│ 요청 수          │ 평균 응답 시간           │
│ (Time series)   │ (Time series)          │
├──────────────────┴─────────────────────────┤
│ URI별 요청 수 (Bar chart)                   │
└─────────────────────────────────────────────┘
```

## 7. 알림 설정하기 (선택사항)

중요 메트릭에 알림을 설정하세요:

### 예: Heap 메모리 85% 초과 시 알림

1. 패널 편집 → **Alert** 탭
2. **Create alert rule**
3. 조건:
   ```promql
   (jvm_memory_used_bytes{area="heap"} / jvm_memory_max_bytes{area="heap"}) * 100 > 85
   ```
4. **Evaluate every**: 1m
5. **For**: 5m (5분 동안 지속 시)
6. **Contact point** 설정 (Slack, Email 등)

## 8. 문제 해결

### "No data" 표시되는 경우

1. **시간 범위 확인** (우측 상단)
   - Last 5 minutes → Last 1 hour로 변경

2. **job 라벨 확인**
   ```promql
   # 사용 가능한 job 확인
   up
   ```

3. **메트릭 이름 확인**
   - Metrics browser에서 메트릭 검색
   - 자동완성 기능 활용

### 그래프가 너무 많은 선으로 복잡한 경우

라벨로 집계:
```promql
# id별로 나뉜 메모리를 합산
sum by(job) (jvm_memory_used_bytes{area="heap"})
```

## 9. 다음 단계

- [ ] Dashboard ID 4701 Import
- [ ] 주요 메트릭 패널 추가
- [ ] 알림 설정
- [ ] 팀과 대시보드 공유

## 참고 링크

- [PromQL 치트시트](https://promlabs.com/promql-cheat-sheet/)
- [Grafana 대시보드 갤러리](https://grafana.com/grafana/dashboards/)
- [Spring Boot Actuator 메트릭 목록](https://docs.spring.io/spring-boot/docs/current/reference/html/actuator.html#actuator.metrics)
