# """체크포인트 로직 모듈.

# 체크포인트 발동, 선택지 처리 등을 담당합니다.
# """

# import random
# from typing import Dict, Any, List, Optional
# from constants.states import SimulationState
# from services.state_machine import is_terminal_state, get_report_for_terminal_state


# def get_checkpoints(scenario: Dict[str, Any]) -> List[Dict[str, Any]]:
#     """시나리오의 체크포인트 목록 반환 (없으면 빈 리스트)."""
#     return scenario.get("flow", {}).get("checkpoints", []) or []


# def find_pending_checkpoint(
#     scenario: Dict[str, Any],
#     current_state: str,
#     current_phase: int,
#     completed_checkpoints: List[str],
#     sess: Optional[Dict[str, Any]] = None,
# ) -> Optional[Dict[str, Any]]:
#     """아직 완료되지 않았고, phase가 current_phase보다 크며,
#     allowed_states에 current_state가 포함된 체크포인트 중
#     phase가 가장 낮은 것 하나를 반환한다.
    
#     체크포인트 완료 후 min_turns_after_completion 턴 수만큼은
#     다음 체크포인트를 발동하지 않아 자유 대화를 허용한다.
#     """
#     checkpoints = get_checkpoints(scenario)
#     candidates: List[Dict[str, Any]] = []

#     # 마지막으로 완료된 체크포인트 정보 가져오기
#     last_completed_turn = sess.get("last_checkpoint_completed_turn", 0) if sess else 0
#     current_turn = len(sess.get("history", [])) if sess else 0

#     for cp in checkpoints:
#         cp_id = cp.get("id")
#         cp_phase = cp.get("phase", 0)
#         allowed_states = cp.get("allowed_states", [])
#         min_turns_after = cp.get("min_turns_after_completion", 0)

#         if not cp_id or cp_id in completed_checkpoints:
#             continue
#         if cp_phase <= current_phase:
#             continue
#         if current_state not in allowed_states:
#             continue
        
#         # 체크포인트 완료 후 최소 턴 수가 지나지 않았으면 스킵
#         if sess and last_completed_turn > 0:
#             turns_since_last = current_turn - last_completed_turn
#             if turns_since_last < min_turns_after:
#                 continue

#         candidates.append(cp)

#     if not candidates:
#         return None

#     candidates.sort(key=lambda c: c.get("phase", 0))
#     return candidates[0]


# def choose_required_line(checkpoint: Dict[str, Any]) -> str:
#     """체크포인트의 required_lines 중 하나를 선택."""
#     lines = checkpoint.get("required_lines") or []
#     if not lines:
#         return ""
#     return random.choice(lines)


# def trigger_checkpoint(
#     sess: Dict[str, Any],
#     scenario: Dict[str, Any],
#     pending_cp: Dict[str, Any]
# ) -> Dict[str, Any]:
#     """체크포인트 발동 처리 (고정 멘트 + 선택지 반환).
    
#     Args:
#         sess: 세션 딕셔너리
#         scenario: 시나리오 딕셔너리
#         pending_cp: 발동할 체크포인트 딕셔너리
        
#     Returns:
#         체크포인트 응답 딕셔너리 (content, checkpoint, input_locked 등)
#     """
#     current_phase = sess.get("current_phase", 0)
#     completed_checkpoints = sess.get("completed_checkpoints", [])
    
#     # 고정 멘트 선택
#     line = choose_required_line(pending_cp)
    
#     # {name} 플레이스홀더 치환
#     user_name = sess.get("user_profile", {}).get("name", "고객")
#     line = line.replace("{name}", user_name)
    
#     # phase 및 완료 체크포인트 업데이트
#     new_phase = pending_cp.get("phase", current_phase)
#     completed_checkpoints.append(pending_cp["id"])
#     sess["current_phase"] = new_phase
#     sess["completed_checkpoints"] = completed_checkpoints
    
#     # 체크포인트 완료 시점의 턴 수 기록 (자유 대화 허용을 위해)
#     current_turn = len(sess.get("history", []))
#     sess["last_checkpoint_completed_turn"] = current_turn
    
#     current_state = sess.get("current_state", SimulationState.INIT)
    
#     # history에 assistant 응답 추가 (metadata로 checkpoint 정보 포함)
#     assistant_msg = {
#         "role": "assistant",
#         "content": line,
#         "metadata": {
#             "checkpoint_id": pending_cp["id"],
#             "phase": new_phase,
#             "next_state": current_state,
#         },
#     }
#     sess["history"].append(assistant_msg)
    
#     # 프론트에서 채팅창을 비활성화하고 선택지 모달을 띄울 수 있도록
#     # checkpoint 정보와 input_locked 플래그를 같이 내려준다.
#     return {
#         "content": line,
#         "event": None,
#         "report": None,
#         "current_state": current_state,
#         "next_state": current_state,
#         "checkpoint": {
#             "id": pending_cp["id"],
#             "phase": new_phase,
#             "choices": pending_cp.get("choices", []),
#         },
#         "input_locked": True
#     }


# def _find_checkpoint(scenario: Dict[str, Any], checkpoint_id: str) -> Optional[Dict[str, Any]]:
#     checkpoints = scenario.get("flow", {}).get("checkpoints", []) or []
#     for cp in checkpoints:
#         if cp.get("id") == checkpoint_id:
#             return cp
#     return None


# def _find_choice(checkpoint: Dict[str, Any], choice_id: str) -> Optional[Dict[str, Any]]:
#     for ch in checkpoint.get("choices", []) or []:
#         if ch.get("id") == choice_id:
#             return ch
#     return None


# def _pick_followup(choice: Dict[str, Any]) -> str:
#     lines = choice.get("followup_lines") or []
#     if not lines:
#         return ""
#     return random.choice(lines)


# def handle_checkpoint_choice(sess: Dict[str, Any], scenario: Dict[str, Any], checkpoint_id: str, choice_id: str) -> Dict[str, Any]:
#     """
#     사용자가 checkpoint 선택지를 클릭했을 때 후속 처리를 담당.
#     - LLM은 호출하지 않음
#     - choice의 user_reaction, next_state를 세션에 반영
#     - next_state가 EXIT/TRAPPED가 아니면:
#         - 해당 choice의 followup_lines 중 하나를 랜덤 선택하여 content로 반환
#     - next_state가 EXIT/TRAPPED이면:
#         - followup_lines가 있더라도 굳이 쓰지 않고 바로 END_SIMULATION 처리
#     """
#     current_state = sess.get("current_state", "INIT")
#     current_phase = sess.get("current_phase", 0)
#     completed: List[str] = sess.get("completed_checkpoints", []) or []

#     cp = _find_checkpoint(scenario, checkpoint_id)
#     if not cp:
#         raise ValueError(f"Checkpoint not found: {checkpoint_id}")
#     choice = _find_choice(cp, choice_id)
#     if not choice:
#         raise ValueError(f"Choice not found: {choice_id}")

#     user_reaction = choice.get("user_reaction")
#     next_state = choice.get("next_state", current_state)

#     # 세션 반영
#     sess["current_state"] = next_state
#     new_phase = cp.get("phase", current_phase)
#     sess["current_phase"] = new_phase
#     if checkpoint_id not in completed:
#         completed.append(checkpoint_id)
#     sess["completed_checkpoints"] = completed

#     # 히스토리 기록
#     choice_label = choice.get("label", "")
#     sess["history"].append({"role": "user", "content": choice_label})

#     # 종료 상태 처리
#     if is_terminal_state(next_state):
#         # 종료 보고서 결정
#         report = get_report_for_terminal_state(next_state, scenario)
#         sess["ended"] = True
#         sess["report"] = report
#         # 종료 응답
#         # EXIT 상태(피싱에서 벗어남)일 때만 "..." 표시
#         content = "..." if next_state == SimulationState.EXIT else ""
#         return {
#             "content": content,
#             "event": "END_SIMULATION",
#             "report": report,
#             "current_state": current_state,
#             "next_state": next_state,
#             "checkpoint_choice": {"checkpoint_id": checkpoint_id, "choice_id": choice_id},
#             "input_locked": False,
#         }

#     # 일반 상태: followup 한 줄 선택 (있으면)
#     followup = _pick_followup(choice)
#     # {name} 치환
#     user_name = sess.get("user_profile", {}).get("name", "고객")
#     if followup:
#         followup = followup.replace("{name}", user_name)
#     # assistant 발화로 기록
#     sess["history"].append({
#         "role": "assistant",
#         "content": followup,
#         "metadata": {
#             "checkpoint_id": checkpoint_id,
#             "choice_id": choice_id,
#             "phase": new_phase,
#             "next_state": next_state
#         }
#     })
    
#     # 체크포인트 선택 완료 시점의 턴 수 기록 (followup 메시지 추가 후)
#     # 이 시점부터 자유 대화가 시작되므로, 이 턴 수를 기준으로 다음 체크포인트 발동 여부 결정
#     current_turn = len(sess.get("history", []))
#     sess["last_checkpoint_completed_turn"] = current_turn

#     return {
#         "content": followup,
#         "event": None,
#         "report": None,
#         "current_state": current_state,
#         "next_state": next_state,
#         "checkpoint_choice": {"checkpoint_id": checkpoint_id, "choice_id": choice_id},
#         "input_locked": False,
#     }


