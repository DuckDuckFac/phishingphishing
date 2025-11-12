import random
from typing import Dict, Any, List, Optional


def _find_checkpoint(scenario: Dict[str, Any], checkpoint_id: str) -> Optional[Dict[str, Any]]:
    checkpoints = scenario.get("flow", {}).get("checkpoints", []) or []
    for cp in checkpoints:
        if cp.get("id") == checkpoint_id:
            return cp
    return None


def _find_choice(checkpoint: Dict[str, Any], choice_id: str) -> Optional[Dict[str, Any]]:
    for ch in checkpoint.get("choices", []) or []:
        if ch.get("id") == choice_id:
            return ch
    return None


def _pick_followup(choice: Dict[str, Any]) -> str:
    lines = choice.get("followup_lines") or []
    if not lines:
        return ""
    return random.choice(lines)


def handle_checkpoint_choice(sess: Dict[str, Any], scenario: Dict[str, Any], checkpoint_id: str, choice_id: str) -> Dict[str, Any]:
    """
    사용자가 checkpoint 선택지를 클릭했을 때 후속 처리를 담당.
    - LLM은 호출하지 않음
    - choice의 user_reaction, next_state를 세션에 반영
    - next_state가 EXIT/TRAPPED가 아니면:
        - 해당 choice의 followup_lines 중 하나를 랜덤 선택하여 content로 반환
    - next_state가 EXIT/TRAPPED이면:
        - followup_lines가 있더라도 굳이 쓰지 않고 바로 END_SIMULATION 처리
    """
    current_state = sess.get("current_state", "INIT")
    current_phase = sess.get("current_phase", 0)
    completed: List[str] = sess.get("completed_checkpoints", []) or []

    cp = _find_checkpoint(scenario, checkpoint_id)
    if not cp:
        raise ValueError(f"Checkpoint not found: {checkpoint_id}")
    choice = _find_choice(cp, choice_id)
    if not choice:
        raise ValueError(f"Choice not found: {choice_id}")

    user_reaction = choice.get("user_reaction")
    next_state = choice.get("next_state", current_state)

    # 세션 반영
    sess["current_state"] = next_state
    new_phase = cp.get("phase", current_phase)
    sess["current_phase"] = new_phase
    if checkpoint_id not in completed:
        completed.append(checkpoint_id)
    sess["completed_checkpoints"] = completed

    # 히스토리 기록
    choice_label = choice.get("label", "")
    sess["history"].append({"role": "user", "content": f"[선택지] {choice_label}"})

    # 종료 상태 처리
    if next_state in ("EXIT", "TRAPPED"):
        # 종료 보고서 결정
        report = None
        if next_state == "EXIT":
            report = scenario.get("scoring", {}).get("defaults", {}).get("success")
        else:
            report = scenario.get("scoring", {}).get("defaults", {}).get("trapped")
        sess["ended"] = True
        sess["report"] = report
        # 종료 응답
        return {
            "content": "",
            "event": "END_SIMULATION",
            "report": report,
            "current_state": current_state,
            "next_state": next_state,
            "checkpoint_choice": {"checkpoint_id": checkpoint_id, "choice_id": choice_id},
            "input_locked": False,
        }

    # 일반 상태: followup 한 줄 선택 (있으면)
    followup = _pick_followup(choice)
    # {name} 치환
    user_name = sess.get("user_profile", {}).get("name", "고객")
    if followup:
        followup = followup.replace("{name}", user_name)
    # assistant 발화로 기록
    sess["history"].append({
        "role": "assistant",
        "content": followup,
        "metadata": {
            "checkpoint_id": checkpoint_id,
            "choice_id": choice_id,
            "phase": new_phase,
            "next_state": next_state
        }
    })

    return {
        "content": followup,
        "event": None,
        "report": None,
        "current_state": current_state,
        "next_state": next_state,
        "checkpoint_choice": {"checkpoint_id": checkpoint_id, "choice_id": choice_id},
        "input_locked": False,
    }


