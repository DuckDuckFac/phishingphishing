"""상태 머신 로직 모듈.

상태 전이 검증 및 적용을 담당합니다.
"""

from typing import Dict, Any, List, Optional
from constants.states import SimulationState


def apply_transition(
    current_state: str,
    user_reaction: Optional[str],
    model_next_state: str,
    transitions: List[Dict[str, Any]]
) -> str:
    """LLM이 반환한 next_state와 transitions 규칙을 고려하여 최종 next_state 반환.
    
    현재는 LLM이 반환한 next_state를 그대로 사용하되,
    transitions 규칙과 불일치 시 경고 로그만 출력합니다.
    
    Args:
        current_state: 현재 상태
        user_reaction: 사용자 반응 타입
        model_next_state: LLM이 제안한 다음 상태
        transitions: 상태 전이 규칙 리스트
        
    Returns:
        최종 결정된 다음 상태 (현재는 model_next_state를 그대로 반환)
    """
    # transitions 규칙 검증 및 로그 출력
    validate_and_log_transition(
        current_state, user_reaction, model_next_state, transitions
    )
    
    # 현재는 LLM이 제안한 상태를 그대로 사용
    return model_next_state


def validate_and_log_transition(
    current_state: str,
    user_reaction: Optional[str],
    next_state: str,
    transitions: List[Dict[str, Any]]
) -> None:
    """상태 전이 규칙 검증 및 경고 로그 출력.
    
    transitions 규칙에 따라 next_state를 검증하고,
    불일치 시 경고 로그만 출력합니다 (강제 전이는 하지 않음).
    
    Args:
        current_state: 현재 상태
        user_reaction: 사용자 반응 타입
        next_state: 다음 상태
        transitions: 상태 전이 규칙 리스트
    """
    if not user_reaction or not transitions:
        return
    
    # transitions에서 매칭되는 규칙 찾기
    for trans in transitions:
        from_state = trans.get("from", "")
        on_event = trans.get("on", "")
        to_state = trans.get("to", "")
        
        if from_state == current_state and on_event == user_reaction:
            # 규칙에 맞는 상태 전이 발견
            if to_state != next_state:
                # LLM이 반환한 상태와 규칙이 다르면 경고 로그만 출력
                print(
                    f"[WARNING] 상태 전이 불일치: LLM={next_state}, 규칙={to_state} "
                    f"(현재={current_state}, 반응={user_reaction})"
                )
            return
    
    # 매칭되는 규칙이 없는데 상태가 변경되면 경고 로그
    if next_state != current_state:
        print(
            f"[WARNING] 상태 전이 규칙 없음: LLM={next_state}, 현재={current_state} "
            f"(반응={user_reaction})"
        )


def is_terminal_state(state: str) -> bool:
    """종료 상태인지 확인 (EXIT, TRAPPED).
    
    Args:
        state: 확인할 상태값
        
    Returns:
        종료 상태면 True, 아니면 False
    """
    return SimulationState.is_terminal(state)


def get_report_for_terminal_state(
    state: str,
    scenario: Dict[str, Any]
) -> Optional[Dict[str, Any]]:
    """종료 상태에 맞는 리포트 반환.
    
    Args:
        state: 종료 상태 (EXIT 또는 TRAPPED)
        scenario: 시나리오 딕셔너리
        
    Returns:
        리포트 딕셔너리 또는 None
    """
    defaults = scenario.get("scoring", {}).get("defaults", {})
    
    if state == SimulationState.EXIT:
        return defaults.get("success")
    elif state == SimulationState.TRAPPED:
        return defaults.get("trapped")
    
    return None

