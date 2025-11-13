"""시뮬레이션 API 라우터.

엔드포인트:
- GET /scenarios: 시나리오 목록
- POST /start: 세션 생성
- POST /message: 대화 진행(민감어/종료 트리거 처리 포함)
- GET /history/{session_id}: 세션 대화 히스토리 조회
- GET /report/{session_id}: 세션 최종 리포트 조회
"""

import os
import json
import uuid
from typing import Any, Dict
from fastapi import APIRouter, HTTPException

from models.schemas import StartRequest, MessageRequest
from services.scenario import list_scenarios, load_scenario
from services.checkpoints import handle_checkpoint_choice
from services.simulation_service import process_message
from services.session import get_session, save_session
from services.prompt_builder import build_system_prompt
from constants.states import SimulationState

router = APIRouter()


@router.get("/ai/api/v1/scenarios")
def scenarios():
    """사용 가능한 시나리오 목록 반환."""
    return {"items": list_scenarios()}


@router.post("/ai/api/v1/start")
def start(req: StartRequest):
    """새 시뮬레이션 세션을 생성하고 system 프롬프트를 초기화."""
    try:
        scenario = load_scenario(req.scenario_id)
    except FileNotFoundError:
        raise HTTPException(status_code=404, detail="Scenario not found")

    user_profile = scenario.get("default_user_profile", {})
    session_id = str(uuid.uuid4())
    tags = scenario.get("tags", [])
    
    # opening_lines 가져오기 (문자열 형식)
    opening_lines = scenario.get("actors", {}).get("scammer", {}).get("opening_lines", "")
    # {name} 같은 플레이스홀더를 실제 사용자 이름으로 치환
    opening_message = opening_lines.replace("{name}", user_profile.get("name", "고객")) if opening_lines else ""

    session_data: Dict[str, Any] = {
        "scenario_id": req.scenario_id,
        "scenario": scenario,
        "user_profile": user_profile,
        "tags": tags,
        "system_prompt": build_system_prompt(scenario, user_profile, SimulationState.INIT),
        "history": [],
        "current_state": SimulationState.INIT,  # 상태 머신: 현재 상태 추적
        "current_phase": 0,
        "completed_checkpoints": [],
        "ended": False,
        "report": None,
    }

    # system / opening 메시지 history에 추가
    session_data["history"].append({"role": "system", "content": session_data["system_prompt"]})
    if opening_message:
        session_data["history"].append({"role": "assistant", "content": opening_message})

    # Redis에 세션 저장
    save_session(session_id, session_data)

    return {
        "session_id": session_id,
        "scenario_id": req.scenario_id,
        "user_profile": user_profile,
        "opening_lines": opening_message,
        "tags": tags,
    }


@router.post("/ai/api/v1/message")
def message(req: MessageRequest):
    """단일 사용자 발화를 처리하고 모델 응답 또는 폴백 응답을 반환.

    - 민감어 감지 시 즉시 종료/리포트 반환
    - 종료 문구 감지 시 성공 리포트 반환
    - 모델 오류/미설정 시 규칙 기반 응답 폴백
    """
    # Redis에서 세션 로드
    sess = get_session(req.session_id)
    if not sess:
        raise HTTPException(status_code=404, detail="Session not found")
    if sess.get("ended"):
        return {
            "content": "",
            "event": "END_SIMULATION",
            "report": sess.get("report"),
            "current_state": sess.get("current_state", SimulationState.INIT),
            "next_state": sess.get("current_state", SimulationState.INIT)
        }

    scenario = sess["scenario"]
    current_state = sess.get("current_state", SimulationState.INIT)

    # # 민감어 감지
    # if contains_sensitive(req.user_text, scenario):
    #     report = scenario.get("safety_triggers", {}).get("on_detect", {}).get("report")
    #     if not report:
    #         report = scenario.get("scoring", {}).get("defaults", {}).get("blocked")
    #     sess["ended"] = True
    #     sess["report"] = report
    #     # 변경된 세션 저장
    #     save_session(req.session_id, sess)
    #     return {
    #         "content": "",
    #         "event": "END_SIMULATION",
    #         "report": report,
    #         "current_state": current_state,
    #         "next_state": "EXIT"
    #     }

    # 선택지 처리: checkpoint_id와 choice_id가 오면 LLM 없이 즉시 처리
    if req.choice_id and req.checkpoint_id:
        try:
            resp = handle_checkpoint_choice(
                sess=sess,
                scenario=scenario,
                checkpoint_id=req.checkpoint_id,
                choice_id=req.choice_id,
            )
            save_session(req.session_id, sess)
            return resp
        except Exception as e:
            raise HTTPException(status_code=400, detail=str(e))

    # 메시지 처리 (비즈니스 로직은 simulation_service로 위임)
    result = process_message(sess, scenario, req.user_text)
    save_session(req.session_id, sess)
    return result


@router.get("/ai/api/v1/history/{session_id}")
def history(session_id: str):
    """세션의 대화 히스토리 조회."""
    # Redis에서 세션 로드
    sess = get_session(session_id)
    if not sess:
        raise HTTPException(status_code=404, detail="Session not found")
    return {
        "session_id": session_id,
        "scenario_id": sess.get("scenario_id"),
        "ended": sess.get("ended", False),
        "turns": sess.get("history", []),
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
