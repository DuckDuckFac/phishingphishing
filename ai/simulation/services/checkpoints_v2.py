"""v2 체크포인트 로직 모듈.

체크포인트 드리븐 방식의 v2 시나리오를 위한 체크포인트 처리.
step 기반 처리: step 1 (CHOICE)에서만 체크포인트 발동.
"""

import random
from typing import Dict, Any, Optional


def get_phase_by_index(scenario: Dict[str, Any], phase_index: int) -> Optional[Dict[str, Any]]:
    """phase_index로 phase 정보 가져오기."""
    phases = scenario.get("phases", [])
    if 0 <= phase_index < len(phases):
        return phases[phase_index]
    return None


def should_trigger_checkpoint(
    sess: Dict[str, Any],
    scenario: Dict[str, Any]
) -> bool:
    """현재 step에서 체크포인트를 발동해야 하는지 확인.
    
    Args:
        sess: 세션 딕셔너리
        scenario: 시나리오 딕셔너리 (v2 형식)
        
    Returns:
        체크포인트를 발동해야 하면 True
    """
    phase_index = sess.get("phase_index", 0)
    step_index = sess.get("step_index", 0)
    current_phase = get_phase_by_index(scenario, phase_index)
    
    if not current_phase:
        return False
    
    # step 1 (CHOICE)에서만 체크포인트 발동
    if step_index != 1:
        return False
    
    # 이미 체크포인트가 발동되었는지 확인
    if sess.get("checkpoint_triggered", False):
        return False
    
    # EXPLAIN_CASE는 CHOICE step이 없으므로 체크포인트 발동 불가
    phase_name = current_phase.get("name", "")
    if phase_name == "EXPLAIN_CASE":
        return False
    
    return True


def trigger_checkpoint_v2(
    sess: Dict[str, Any],
    scenario: Dict[str, Any]
) -> Dict[str, Any]:
    """v2 체크포인트 발동 처리 (고정 멘트 + 선택지 반환).
    
    Args:
        sess: 세션 딕셔너리
        scenario: 시나리오 딕셔너리 (v2 형식)
        
    Returns:
        체크포인트 응답 딕셔너리 (content, checkpoint, input_locked 등)
    """
    phase_index = sess.get("phase_index", 0)
    step_index = sess.get("step_index", 0)
    current_phase = get_phase_by_index(scenario, phase_index)
    
    if not current_phase:
        raise ValueError(f"Phase {phase_index}를 찾을 수 없습니다.")
    
    if step_index != 1:
        raise ValueError(f"체크포인트는 step 1 (CHOICE)에서만 발동할 수 있습니다.")
    
    # 고정 멘트 선택
    required_lines = current_phase.get("required_lines", [])
    if not required_lines:
        raise ValueError(f"Phase {phase_index}에 required_lines가 없습니다.")
    
    line = random.choice(required_lines)
    
    # {name} 플레이스홀더 치환
    user_name = sess.get("user_profile", {}).get("name", "고객")
    line = line.replace("{name}", user_name)
    
    # 체크포인트 발동 플래그 설정
    sess["checkpoint_triggered"] = True
    sess["current_checkpoint_phase_index"] = phase_index  # 선택지 처리 시 사용
    
    # history에 assistant 응답 추가 (metadata로 checkpoint 정보 포함)
    assistant_msg = {
        "role": "assistant",
        "content": line,
        "metadata": {
            "checkpoint_phase_index": phase_index,
            "checkpoint_phase_name": current_phase.get("name", ""),
        },
    }
    sess["history"].append(assistant_msg)
    
    # 프론트에서 채팅창을 비활성화하고 선택지 모달을 띄울 수 있도록
    # checkpoint 정보와 input_locked 플래그를 같이 내려준다.
    return {
        "content": line,
        "event": None,
        "report": None,
        "phase_index": phase_index,
        "step_index": step_index,
        "checkpoint": {
            "phase_index": phase_index,
            "phase_name": current_phase.get("name", ""),
            "choices": current_phase.get("choices", []),
        },
        "input_locked": True
    }


def handle_checkpoint_choice_v2(
    sess: Dict[str, Any],
    scenario: Dict[str, Any],
    phase_index: int,
    choice_id: str
) -> Dict[str, Any]:
    """v2 체크포인트 선택지 처리.
    
    Args:
        sess: 세션 딕셔너리
        scenario: 시나리오 딕셔너리 (v2 형식)
        phase_index: phase 인덱스
        choice_id: 선택한 선택지 ID
        
    Returns:
        처리된 응답 딕셔너리
    """
    current_phase = get_phase_by_index(scenario, phase_index)
    
    if not current_phase:
        raise ValueError(f"Phase {phase_index}를 찾을 수 없습니다.")
    
    # 선택지 찾기
    choices = current_phase.get("choices", [])
    selected_choice = None
    for choice in choices:
        if choice.get("id") == choice_id:
            selected_choice = choice
            break
    
    if not selected_choice:
        raise ValueError(f"Choice {choice_id}를 찾을 수 없습니다.")
    
    # 선택지 결과 확인
    choice_result = selected_choice.get("result")  # "TRAP_PROGRESS" | "TRAPPED" | "SAFE_EXIT" (또는 호환을 위해 "TRAP")
    choice_label = selected_choice.get("label", "")
    phase_name = current_phase.get("name", "")
    
    # 히스토리 기록
    sess["history"].append({"role": "user", "content": choice_label})
    
    # 체크포인트 발동 플래그 초기화
    sess["checkpoint_triggered"] = False
    sess["current_checkpoint_phase_index"] = None
    
    # SAFE_EXIT: 어느 phase든 즉시 종료
    if choice_result == "SAFE_EXIT":
        from services.simulation_service_v2 import create_report
        
        report = create_report(scenario, "SAFE_EXIT", phase_index=phase_index, phase_name=phase_name)
        sess["is_finished"] = True
        sess["result"] = "SAFE_EXIT"
        sess["report"] = report
        
        return {
            "content": "...",
            "event": "END_SIMULATION",
            "report": report,
            "phase_index": phase_index,
            "step_index": sess.get("step_index", 1),
            "result": "SAFE_EXIT",
            "checkpoint_choice": {"phase_index": phase_index, "choice_id": choice_id},
            "input_locked": False,
        }
    
    # TRAP_PROGRESS: Phase 2, 3에서만 다음 phase로 진행
    if choice_result == "TRAP_PROGRESS":
        # Phase 2 (ASK_SSN) 또는 Phase 3 (ASK_ACCOUNT)에서만 TRAP_PROGRESS 허용
        if phase_name not in ("ASK_SSN", "ASK_ACCOUNT"):
            raise ValueError(f"TRAP_PROGRESS는 ASK_SSN 또는 ASK_ACCOUNT phase에서만 사용할 수 있습니다. 현재 phase: {phase_name}")
        
        # trap_stage 증가 (몇 단계까지 협조했는지 기록)
        trap_stage = sess.get("trap_stage", 0) + 1
        sess["trap_stage"] = trap_stage
        
        # followup 메시지 처리
        followup_lines = selected_choice.get("followup_lines", [])
        followup = ""
        if followup_lines:
            followup = random.choice(followup_lines)
            # {name} 치환
            user_name = sess.get("user_profile", {}).get("name", "고객")
            followup = followup.replace("{name}", user_name)
        
        # assistant 발화로 기록
        if followup:
            sess["history"].append({
                "role": "assistant",
                "content": followup,
                "metadata": {
                    "checkpoint_phase_index": phase_index,
                    "choice_id": choice_id,
                    "trap_stage": trap_stage,
                }
            })
        
        # 다음 phase로 진행
        phases = scenario.get("phases", [])
        if phase_index < len(phases) - 1:
            sess["phase_index"] = phase_index + 1
            sess["step_index"] = 0  # 다음 phase의 step 0 (DIALOG)로 이동
            sess["checkpoint_triggered"] = False  # 다음 phase에서 체크포인트 발동 가능하도록 초기화
            sess["current_checkpoint_phase_index"] = None
            print(f"[PHASE] Phase {phase_index} ({phase_name}) -> {phase_index + 1}로 진행 (TRAP_PROGRESS, trap_stage={trap_stage})")
        
        return {
            "content": followup,
            "event": None,
            "report": None,
            "phase_index": sess.get("phase_index", phase_index),
            "step_index": sess.get("step_index", 0),
            "turns_in_current_phase": sess.get("turns_in_current_phase", 0),
            "checkpoint_choice": {"phase_index": phase_index, "choice_id": choice_id},
            "trap_stage": trap_stage,
            "input_locked": False,
        }
    
    # TRAPPED: Phase 4에서만 최종 종료
    if choice_result in ("TRAPPED", "TRAP"):  # 호환성을 위해 "TRAP"도 처리
        # Phase 4 (ASK_TRANSFER)에서만 TRAPPED 허용
        if phase_name != "ASK_TRANSFER" and choice_result == "TRAPPED":
            raise ValueError(f"TRAPPED는 ASK_TRANSFER phase에서만 사용할 수 있습니다. 현재 phase: {phase_name}")
        
        # trap_stage 증가 (최종 단계까지 협조)
        trap_stage = sess.get("trap_stage", 0) + 1
        sess["trap_stage"] = trap_stage
        
        # 마지막 멘트 선택 (end_trapped_lines에서 랜덤 선택)
        end_trapped_lines = scenario.get("end_trapped_lines", [])
        final_message = ""
        if end_trapped_lines:
            final_message = random.choice(end_trapped_lines)
            # {name} 플레이스홀더 치환
            user_name = sess.get("user_profile", {}).get("name", "고객")
            final_message = final_message.replace("{name}", user_name)
        
        # 히스토리에 마지막 멘트 추가
        if final_message:
            sess["history"].append({
                "role": "assistant",
                "content": final_message,
                "metadata": {
                    "checkpoint_phase_index": phase_index,
                    "choice_id": choice_id,
                    "trap_stage": trap_stage,
                    "is_final_message": True,
                }
            })
        
        from services.simulation_service_v2 import create_report
        
        result = "TRAPPED"
        report = create_report(scenario, result, phase_index=phase_index, phase_name=phase_name)
        sess["is_finished"] = True
        sess["result"] = result
        sess["report"] = report
        
        print(f"[TRAPPED] Phase {phase_index} ({phase_name})에서 최종 TRAPPED (trap_stage={trap_stage})")
        
        return {
            "content": final_message,
            "event": "END_SIMULATION",
            "report": report,
            "phase_index": phase_index,
            "step_index": sess.get("step_index", 1),
            "result": result,
            "checkpoint_choice": {"phase_index": phase_index, "choice_id": choice_id},
            "trap_stage": trap_stage,
            "input_locked": False,
        }
    
    # 알 수 없는 result 값
    raise ValueError(f"알 수 없는 choice result: {choice_result}. 'TRAP_PROGRESS', 'TRAPPED', 또는 'SAFE_EXIT' 중 하나여야 합니다.")
