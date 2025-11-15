# """v1 시뮬레이션 API 라우터.

# FSM 기반 v1 시나리오 전용 엔드포인트.
# """

# import uuid
# from typing import Any, Dict
# from fastapi import APIRouter, HTTPException

# from models.schemas import StartRequest, MessageRequest
# from services.scenario import load_scenario
# from services.checkpoints import handle_checkpoint_choice
# from services.simulation_service import process_message
# from services.session import get_session, save_session
# from services.prompt_builder import build_system_prompt
# from constants.states import SimulationState

# router_v1 = APIRouter()


# @router_v1.post("/ai/api/v1/start")
# def start_v1(req: StartRequest):
#     """v1 시나리오용 세션 생성."""
#     try:
#         scenario = load_scenario(req.scenario_id)
#     except FileNotFoundError:
#         raise HTTPException(status_code=404, detail="Scenario not found")

#     user_profile = scenario.get("default_user_profile", {})
#     session_id = str(uuid.uuid4())
#     tags = scenario.get("tags", [])
    
#     # opening_lines 가져오기 (문자열 또는 배열 형식 지원)
#     opening_lines_raw = scenario.get("actors", {}).get("scammer", {}).get("opening_lines", "")
#     # 배열인 경우 첫 번째 항목 사용, 문자열인 경우 그대로 사용
#     opening_lines = opening_lines_raw[0] if isinstance(opening_lines_raw, list) and opening_lines_raw else (opening_lines_raw if isinstance(opening_lines_raw, str) else "")
#     # {name} 같은 플레이스홀더를 실제 사용자 이름으로 치환
#     opening_message = opening_lines.replace("{name}", user_profile.get("name", "고객")) if opening_lines else ""

#     # v1 세션 초기화
#     session_data: Dict[str, Any] = {
#         "scenario_id": req.scenario_id,
#         "scenario": scenario,
#         "user_profile": user_profile,
#         "tags": tags,
#         "version": "1.0",
#         "system_prompt": build_system_prompt(scenario, user_profile, SimulationState.INIT),
#         "history": [],
#         "current_state": SimulationState.INIT,  # 상태 머신: 현재 상태 추적
#         "current_phase": 0,
#         "completed_checkpoints": [],
#         "ended": False,
#         "report": None,
#     }
    
#     # system / opening 메시지 history에 추가
#     session_data["history"].append({"role": "system", "content": session_data["system_prompt"]})
#     if opening_message:
#         session_data["history"].append({"role": "assistant", "content": opening_message})

#     # Redis에 세션 저장
#     save_session(session_id, session_data)

#     return {
#         "session_id": session_id,
#         "scenario_id": req.scenario_id,
#         "user_profile": user_profile,
#         "opening_lines": opening_message,
#         "tags": tags,
#         "version": "1.0",
#     }


# @router_v1.post("/ai/api/v1/message")
# def message_v1(req: MessageRequest):
#     """v1 시나리오용 메시지 처리."""
#     # Redis에서 세션 로드
#     sess = get_session(req.session_id)
#     if not sess:
#         raise HTTPException(status_code=404, detail="Session not found")
    
#     if sess.get("ended"):
#         return {
#             "content": "",
#             "event": "END_SIMULATION",
#             "report": sess.get("report"),
#             "current_state": sess.get("current_state", SimulationState.INIT),
#             "next_state": sess.get("current_state", SimulationState.INIT)
#         }

#     scenario = sess["scenario"]
#     current_state = sess.get("current_state", SimulationState.INIT)
    
#     # 선택지 처리: checkpoint_id와 choice_id가 오면 LLM 없이 즉시 처리
#     if req.choice_id and req.checkpoint_id:
#         try:
#             resp = handle_checkpoint_choice(
#                 sess=sess,
#                 scenario=scenario,
#                 checkpoint_id=req.checkpoint_id,
#                 choice_id=req.choice_id,
#             )
#             save_session(req.session_id, sess)
#             return resp
#         except Exception as e:
#             raise HTTPException(status_code=400, detail=str(e))
    
#     # 메시지 처리 (비즈니스 로직은 simulation_service로 위임)
#     result = process_message(sess, scenario, req.user_text)
#     save_session(req.session_id, sess)
#     return result

