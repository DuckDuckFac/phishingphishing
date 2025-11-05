# 피싱 시뮬레이션 테스트 서비스

피싱 공격 시나리오를 체험하고 학습할 수 있는 교육용 시뮬레이션 서비스입니다.

## 프로젝트 구조

```
simulation_poc/
├── main.py              # FastAPI 메인 애플리케이션
├── config.py            # 설정 파일 (API 키, 모델 등)
├── models.py            # Pydantic 모델 정의
├── scenarios.py         # 피싱 시나리오 정의
├── utils.py             # 유틸리티 함수 (세션 관리, LLM 호출 등)
├── test.html            # 웹 프론트엔드 테스트 페이지
├── requirements.txt      # Python 패키지 의존성
└── README.md            # 이 파일
```

## 사전 요구사항

- Python 3.10 이상
- OpenAI API Key (환경 변수로 설정 필요)

## 설치 및 실행

### 1. 의존성 설치

```bash
pip install -r requirements.txt
```

### 2. 환경 변수 설정

OpenAI API 키를 환경 변수로 설정합니다:

**Windows (PowerShell):**
```powershell
$env:OPENAI_API_KEY="your-api-key-here"
```

**Windows (CMD):**
```cmd
set OPENAI_API_KEY=your-api-key-here
```

**Linux/Mac:**
```bash
export OPENAI_API_KEY="your-api-key-here"
```

또는 `.env` 파일을 사용할 수도 있습니다 (python-dotenv 패키지 설치 필요).

### 3. 서버 실행

```bash
python main.py
```

서버가 `http://0.0.0.0:8000`에서 실행됩니다.

### 4. 웹 인터페이스 접속

브라우저에서 다음 URL을 열어주세요:

```
http://localhost:8000/test
```

## API 엔드포인트

### 1. 시나리오 목록 조회
```
GET /scenarios
```

### 2. 시뮬레이션 시작
```
POST /start
Content-Type: application/json

{
  "scenario_id": "overseas_job_v1"
}
```

### 3. 메시지 전송
```
POST /message
Content-Type: application/json

{
  "session_id": "session-id-here",
  "user_text": "사용자 메시지"
}
```

### 4. 리포트 조회
```
GET /report/{session_id}
```

## 사용 가능한 시나리오

1. **overseas_job_v1**: 해외 취업 유인형 피싱
   - 채용담당자를 사칭하여 해외 취업을 제안하며 개인정보를 요구

2. **phone_scam_v1**: 전화 사기 (검찰 사칭)
   - 검찰 수사관을 사칭하여 금융 범죄 관련 수사라고 하며 자금 이체를 요구

## 기능

- **실시간 대화 시뮬레이션**: AI가 피싱 범 역할을 연기하며 대화 진행
- **다중 말풍선 표시**: 긴 응답을 여러 말풍선으로 나눠서 표시
- **트랩 감지**: 개인정보 유출 시도 감지 및 경고
- **탈출 감지**: 피싱 탈출 시도 감지 및 성공 알림
- **실시간 점수**: 시뮬레이션 중 점수 추적
- **상세 리포트**: 시뮬레이션 종료 후 상세 분석 리포트 제공

## 개발 모드

개발 중에는 서버를 자동 재시작하도록 실행할 수 있습니다:

```bash
python main.py
```

`main.py`의 `uvicorn.run()`에서 `reload=True` 옵션이 활성화되어 있어 코드 변경 시 자동으로 재시작됩니다.

## 문제 해결

### OpenAI API 키 오류
- 환경 변수가 제대로 설정되었는지 확인하세요
- API 키가 유효한지 확인하세요

### 포트가 이미 사용 중
- 다른 포트를 사용하려면 `main.py`의 `uvicorn.run()`에서 `port` 값을 변경하세요

### CORS 오류
- 개발 환경에서는 `config.py`에서 `CORS_ORIGINS = ["*"]`로 설정되어 있습니다
- 프로덕션 환경에서는 특정 도메인만 허용하도록 변경하세요

## 라이선스

이 프로젝트는 교육 목적으로 사용됩니다.

