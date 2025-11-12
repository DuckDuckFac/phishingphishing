# 피싱 시뮬레이션 테스트 서비스

피싱 공격 시나리오를 체험하고 학습할 수 있는 교육용 시뮬레이션 서비스입니다.

## 프로젝트 구조

```
simulation/
├── main.py                 # FastAPI 엔트리포인트(미들웨어/라우터 등록)
├── config.py               # 환경설정(GMS, 서버 기본 설정 등)
├── routers/
│   └── simulation.py       # 엔드포인트: /test, /scenarios, /start, /message, /report
├── services/
│   ├── checkpoints.py      # 학습을 위한 체크포인트/진행상황 관리 로직
│   ├── scenario.py         # 시나리오 로딩/민감어 감지/폴백 응답
│   ├── session.py          # 인메모리 세션 저장소
│   └── gms.py              # GMS/OpenAI 호출 유틸
├── models/
│   └── schemas.py          # Pydantic 요청 스키마
├── scenarios/              # 피싱 시나리오 정의
│   └── agency_impersonation_v1.json  
├── prompt/
│   └── prompt.py           # 시스템 프롬프트 생성
├── examples/               # 시나리오별 구체적 예시
│   ├── agency_impersonation_v1.md
│   └── agency_impersonation_v1_bad_examples.json  
├── requirements.txt        # Python 의존성
└── README.md               # 이 파일
```

## 사전 요구사항

- Python 3.10 이상
- GMS Key 

## 설치 및 실행 (Git Bash 기준)

### 1. 가상환경 설정

1. simulation 폴더 내에 가상환경 폴더 생성
```bash
python -m venv .venv
```
- 생성되지 않는다면 python 설치 후 다시 실행

2. 가상환경 활성화
```bash
source .venv/Scripts/activate
```

### 2. 의존성 설치
```bash
pip install -r requirements.txt
```

### 3. 환경 변수 설정
- `.env` 파일을 사용 (python-dotenv 패키지 설치 필요 - requirements.txt에 포함)
- .env.example 파일 참고

### 4. 서버 실행

```bash
python main.py
```

서버가 `http://0.0.0.0:8000`에서 실행됩니다. (로컬 접속: `http://127.0.0.1:8000`)

### 5. 웹 인터페이스 접속

브라우저에서 다음 URL을 열어주세요:

```
http://localhost:8000/test
```

## 대화형 API 문서

- Swagger UI: `http://127.0.0.1:8000/docs`
- ReDoc: `http://127.0.0.1:8000/redoc`

위 주소로 접속하면 자동 생성된 대화형 API 문서를 통해 엔드포인트를 바로 테스트할 수 있습니다.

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
  "scenario_id": "agency_impersonation_v1"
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

### 4. 대화 히스토리 조회
```
GET /history/{session_id}


### 5. 리포트 조회
```
GET /report/{session_id}
```

## 사용 가능한 시나리오

1. **agency_impersonation_v1**: 기관 사칭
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
