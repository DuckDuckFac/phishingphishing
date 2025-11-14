"""요청/응답 데이터 스키마 모음.

FastAPI 엔드포인트에서 사용할 Pydantic 모델을 정의합니다.
"""

from pydantic import BaseModel


class StartRequest(BaseModel):
    """시뮬레이션 시작 요청 본문.

    - scenario_id: 사용할 시나리오 파일의 ID (예: "agency_impersonation_v1")
    """
    scenario_id: str


class MessageRequest(BaseModel):
    """대화 메시지 전송 요청 본문.

    - session_id: /start로 생성된 세션 식별자
    - user_text: 사용자의 입력 문장
    - checkpoint_id: 체크포인트 ID (선택지 처리 시 필수)
    - choice_id: 체크포인트 선택지 ID (선택지 처리 시 필수)
    """
    session_id: str
    user_text: str
    checkpoint_id: str | None = None
    choice_id: str | None = None


class ChoiceRequest(BaseModel):
    """체크포인트 선택지 선택 요청 본문.

    - session_id: /start로 생성된 세션 식별자
    - choice_id: 선택한 선택지의 ID
    """
    session_id: str
    choice_id: str


