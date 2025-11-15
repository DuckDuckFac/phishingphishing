"""시뮬레이션 API 라우터 (메인).

공통 엔드포인트와 v1/v2 자동 라우팅을 담당합니다.
"""

from fastapi import APIRouter, HTTPException

from models.schemas import StartRequest, MessageRequest
from services.scenario import list_scenarios, load_scenario
from services.session import get_session

router = APIRouter()


@router.get("/ai/api/v1/scenarios")
def scenarios():
    """사용 가능한 시나리오 목록 반환."""
    return {"items": list_scenarios()}


@router.post("/ai/api/v1/start")
def start(req: StartRequest):
    """새 시뮬레이션 세션을 생성하고 system 프롬프트를 초기화.
    
    시나리오 version에 따라 v1 또는 v2 엔진으로 자동 라우팅됩니다.
    """
    try:
        scenario = load_scenario(req.scenario_id)
    except FileNotFoundError:
        raise HTTPException(status_code=404, detail="Scenario not found")

    # v1/v2 구분
    version = scenario.get("version", "1.0.0")
    is_v2 = version.startswith("2.")
    
    # v1/v2 전용 라우터로 위임
    if is_v2:
        from routers.simulation_v2 import start_v2
        return start_v2(req)
    # else:
    #     from routers.simulation_v1 import start_v1
    #     return start_v1(req)


@router.post("/ai/api/v1/message")
def message(req: MessageRequest):
    """단일 사용자 발화를 처리하고 모델 응답 또는 폴백 응답을 반환.

    세션 version에 따라 v1 또는 v2 엔진으로 자동 라우팅됩니다.
    """
    # Redis에서 세션 로드
    sess = get_session(req.session_id)
    if not sess:
        raise HTTPException(status_code=404, detail="Session not found")
    
    # v1/v2 구분
    version = sess.get("version", sess.get("scenario", {}).get("version", "1.0.0"))
    is_v2 = version.startswith("2.")
    
    # v1/v2 전용 라우터로 위임
    if is_v2:
        from routers.simulation_v2 import message_v2
        return message_v2(req)
    # else:
    #     from routers.simulation_v1 import message_v1
    #     return message_v1(req)


@router.get("/ai/api/v1/history/{session_id}")
def history(session_id: str):
    """세션의 대화 히스토리 조회 (v1/v2 공통)."""
    # Redis에서 세션 로드
    sess = get_session(session_id)
    if not sess:
        raise HTTPException(status_code=404, detail="Session not found")
    
    # v1/v2 종료 상태 체크
    version = sess.get("version", sess.get("scenario", {}).get("version", "1.0.0"))
    is_v2 = version.startswith("2.")
    
    return {
        "session_id": session_id,
        "scenario_id": sess.get("scenario_id"),
        "ended": sess.get("is_finished" if is_v2 else "ended", False),
        "turns": sess.get("history", []),
        "version": version,
    }

@router.get("/ai/api/v1/report/{session_id}")
def report(session_id: str):
    """세션의 최종 리포트 조회."""
    # Redis에서 세션 로드
    sess = get_session(session_id)
    if not sess:
        raise HTTPException(status_code=404, detail="Session not found")
    
    # 리포트 데이터 가져오기
    report_data = sess.get("report")
    if not report_data:
        report_data = {}
    
    # 시나리오에서 educational_content 가져오기
    educational_content = {}
    scenario_id = sess.get("scenario_id")
    if scenario_id:
        try:
            scenario = load_scenario(scenario_id)
            educational_content = scenario.get("educational_content", {})
        except FileNotFoundError:
            # 시나리오 파일이 없어도 리포트는 반환
            pass
    
    return {
        "session_id": session_id,
        "scenario_id": scenario_id,
        "result": report_data.get("result"),
        "score": report_data.get("score"),
        "feedback": report_data.get("feedback"),
        "educational_content": educational_content,
        "tags": sess.get("tags", []),
    }
