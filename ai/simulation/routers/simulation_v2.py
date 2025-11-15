"""v2 시뮬레이션 API 라우터.

체크포인트 드리븐 v2 시나리오 전용 엔드포인트.
"""

import uuid
from typing import Any, Dict
from fastapi import APIRouter, HTTPException

from models.schemas import StartRequest, MessageRequest
from services.scenario import load_scenario
from services.simulation_service_v2 import process_message_v2
from services.checkpoints_v2 import handle_checkpoint_choice_v2
from services.session import get_session, save_session

router_v2 = APIRouter()


@router_v2.post("/ai/api/v1/start")
def start_v2(req: StartRequest):
    """v2 시나리오용 세션 생성."""
    try:
        scenario = load_scenario(req.scenario_id)
    except FileNotFoundError:
        raise HTTPException(status_code=404, detail="Scenario not found")

    user_profile = scenario.get("default_user_profile", {})
    session_id = str(uuid.uuid4())
    tags = scenario.get("tags", [])
    
    # opening_lines 가져오기 (문자열 또는 배열 형식 지원)
    opening_lines_raw = scenario.get("actors", {}).get("scammer", {}).get("opening_lines", "")
    # 배열인 경우 첫 번째 항목 사용, 문자열인 경우 그대로 사용
    opening_lines = opening_lines_raw[0] if isinstance(opening_lines_raw, list) and opening_lines_raw else (opening_lines_raw if isinstance(opening_lines_raw, str) else "")
    # {name} 같은 플레이스홀더를 실제 사용자 이름으로 치환
    opening_message = opening_lines.replace("{name}", user_profile.get("name", "고객")) if opening_lines else ""

    # v2 세션 초기화
    phases = scenario.get("phases", [])
    
    session_data: Dict[str, Any] = {
        "scenario_id": req.scenario_id,
        "scenario": scenario,
        "user_profile": user_profile,
        "tags": tags,
        "version": "2.0",
        "history": [],
        "phase_index": 0,  # 현재 phase 인덱스 (0-based: EXPLAIN_CASE=0, ASK_SSN=1, ASK_ACCOUNT=2, ASK_TRANSFER=3)
        "step_index": 0,  # 현재 step 인덱스 (0: DIALOG, 1: CHOICE)
        "turns_in_current_phase": 0,  # 현재 phase에서의 턴 수 (사용 안 함, 유지)
        "checkpoint_triggered": False,  # 현재 phase에서 체크포인트가 발동되었는지
        "current_checkpoint_phase_index": None,  # 현재 발동된 체크포인트의 phase_index
        "trap_stage": 0,  # 몇 단계까지 협조했는지 (1: 주민번호만, 2: 주민번호+계좌, 3: 주민번호+계좌+이체)
        "safe_exit_count": 0,  # 연속 SAFE_EXIT 카운터 (1: 첫 번째 거절, 2: 두 번째 거절 시 종료)
        "is_finished": False,
        "result": None,  # "TRAPPED" | "SAFE_EXIT" | None
        "report": None,
    }
    
    # system 프롬프트는 매번 생성하므로 세션에 저장하지 않음
    # opening 메시지만 history에 추가
    if opening_message:
        session_data["history"].append({"role": "assistant", "content": opening_message})

    # Redis에 세션 저장
    save_session(session_id, session_data)

    return {
        "session_id": session_id,
        "scenario_id": req.scenario_id,
        "user_profile": user_profile,
        "opening_lines": opening_message,
        "tags": tags
    }


@router_v2.post("/ai/api/v1/message")
def message_v2(req: MessageRequest):
    """v2 시나리오용 메시지 처리."""
    # Redis에서 세션 로드
    sess = get_session(req.session_id)
    if not sess:
        raise HTTPException(status_code=404, detail="Session not found")
    
    if sess.get("is_finished", False):
        return {
            "content": "",
            "event": "END_SIMULATION",
            "report": sess.get("report"),
            "phase_index": sess.get("phase_index", 0),
            "step_index": sess.get("step_index", 0),
            "result": sess.get("result")
        }

    scenario = sess["scenario"]
    
    # 체크포인트 선택지 처리: choice_id가 오면 즉시 처리
    # v2에서는 checkpoint_id 대신 세션의 current_checkpoint_phase_index 사용
    if req.choice_id is not None:
        try:
            # 현재 체크포인트 phase_index 가져오기
            phase_index = sess.get("current_checkpoint_phase_index")
            if phase_index is None:
                # 체크포인트가 발동되지 않았으면 현재 phase_index 사용
                phase_index = sess.get("phase_index", 0)
            
            resp = handle_checkpoint_choice_v2(
                sess=sess,
                scenario=scenario,
                phase_index=phase_index,
                choice_id=req.choice_id,
            )
            save_session(req.session_id, sess)
            return resp
        except Exception as e:
            raise HTTPException(status_code=400, detail=str(e))
    
    # 일반 메시지 처리
    result = process_message_v2(sess, scenario, req.user_text)
    save_session(req.session_id, sess)
    return result

