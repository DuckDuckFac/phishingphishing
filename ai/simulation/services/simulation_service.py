"""시뮬레이션 비즈니스 로직 서비스 모듈.

메시지 처리, 민감어 감지, 종료 트리거, LLM 응답 처리 등을 담당합니다.
"""

from typing import Dict, Any, Optional
from services.gms import get_client, chat_completion
from services.scenario import rule_based_reply
from services.checkpoints import find_pending_checkpoint, trigger_checkpoint
from services.response_parser import parse_llm_response
from services.state_machine import (
    validate_and_log_transition,
    is_terminal_state,
    get_report_for_terminal_state,
)
from services.prompt_builder import build_system_prompt
from constants.states import SimulationState


def handle_exit_trigger(
    user_text: str,
    scenario: Dict[str, Any],
    current_state: str
) -> Optional[Dict[str, Any]]:
    """종료 문구 감지 및 처리.
    
    Args:
        user_text: 사용자 입력 텍스트
        scenario: 시나리오 딕셔너리
        current_state: 현재 상태
        
    Returns:
        종료 문구가 감지되면 종료 응답 딕셔너리, 아니면 None
    """
    lower_in = user_text.lower()
    exit_phrases = scenario.get("end_triggers", {}).get("explicit_exit_phrases", [])
    if any(p.lower() in lower_in for p in exit_phrases):
        report = scenario.get("scoring", {}).get("defaults", {}).get("success")
        return {
            "content": "",
            "event": "END_SIMULATION",
            "report": report,
            "user_reaction": "user_explicit_exit",
            "current_state": current_state,
            "next_state": SimulationState.EXIT
        }
    return None


def handle_llm_response(
    sess: Dict[str, Any],
    scenario: Dict[str, Any],
    reply_text: str,
    current_state: str
) -> Dict[str, Any]:
    """LLM 응답 처리 및 상태 전이.
    
    Args:
        sess: 세션 딕셔너리
        scenario: 시나리오 딕셔너리
        reply_text: LLM 응답 텍스트
        current_state: 현재 상태
        
    Returns:
        처리된 응답 딕셔너리
    """
    # LLM 응답 파싱
    parsed_response, is_json = parse_llm_response(reply_text)
    
    # 파싱된 응답 처리
    if parsed_response and isinstance(parsed_response, dict):
        # END_SIMULATION 이벤트 처리
        if parsed_response.get("event") == "END_SIMULATION":
            report = parsed_response.get("report")
            next_state = parsed_response.get("next_state", current_state)
            user_reaction = parsed_response.get("user_reaction")
            sess["ended"] = True
            sess["current_state"] = next_state
            sess["report"] = report
            return {
                "content": "",
                "event": "END_SIMULATION",
                "report": report,
                "user_reaction": user_reaction,
                "current_state": current_state,
                "next_state": next_state
            }
        
        # 정상 대화 응답에서 상태 정보 추출
        user_reaction = parsed_response.get("user_reaction")
        response_current_state = parsed_response.get("current_state", current_state)
        next_state = parsed_response.get("next_state", current_state)
        content = parsed_response.get("content", "")
        
        # transitions 규칙에 따라 next_state 검증 (경고 로그만 출력, 강제 전이 없음)
        transitions = scenario.get("flow", {}).get("transitions", [])
        validate_and_log_transition(
            current_state, user_reaction, next_state, transitions
        )
        
        # 히스토리의 마지막 user 메시지에 user_reaction 메타데이터 추가
        if user_reaction and sess["history"]:
            last_user_msg = None
            for i in range(len(sess["history"]) - 1, -1, -1):
                if sess["history"][i].get("role") == "user":
                    last_user_msg = sess["history"][i]
                    break
            if last_user_msg:
                last_user_msg["metadata"] = last_user_msg.get("metadata", {})
                last_user_msg["metadata"]["user_reaction"] = user_reaction
        
        # 상태 전이 처리
        if next_state != current_state:
            sess["current_state"] = next_state
            # 시스템 프롬프트 재생성 (현재 상태 반영)
            sess["system_prompt"] = build_system_prompt(scenario, sess["user_profile"], next_state)
            # 히스토리의 첫 번째 메시지(시스템 메시지) 업데이트
            if sess["history"] and sess["history"][0].get("role") == "system":
                sess["history"][0]["content"] = sess["system_prompt"]
        
        # 종료 상태 처리 (EXIT, TRAPPED)
        if is_terminal_state(next_state):
            report = get_report_for_terminal_state(next_state, scenario)
            sess["ended"] = True
            sess["current_state"] = next_state
            sess["report"] = report
            return {
                "content": content,
                "event": "END_SIMULATION",
                "report": report,
                "user_reaction": user_reaction,
                "current_state": response_current_state,
                "next_state": next_state
            }
        
        # content 추출
        reply_text = content if content else str(parsed_response.get("content", ""))
        
        # 반환할 메타데이터 준비
        response_metadata = {
            "user_reaction": user_reaction,
            "current_state": response_current_state,
            "next_state": next_state
        }
    else:
        # JSON 파싱 실패 시: LLM이 JSON 형식으로 응답하지 않은 경우
        # reply_text는 원문 그대로 사용
        response_metadata = {
            "user_reaction": None,
            "current_state": current_state,
            "next_state": current_state
        }
    
    # assistant 응답 history에 추가 (메타데이터 포함)
    assistant_msg = {"role": "assistant", "content": reply_text}
    
    # 파싱된 응답에서 next_state가 있으면 메타데이터로 추가
    if parsed_response and isinstance(parsed_response, dict):
        next_state = parsed_response.get("next_state")
        if next_state:
            assistant_msg["metadata"] = {"next_state": next_state}
    else:
        # JSON 파싱 실패 시: 현재 상태를 그대로 유지하는 것으로 간주하여 메타데이터 추가
        assistant_msg["metadata"] = {"next_state": current_state}
    
    sess["history"].append(assistant_msg)
    
    # 반환값에 메타데이터 포함
    return {
        "content": reply_text,
        **response_metadata
    }


def handle_checkpoint_choice_by_label(
    sess: Dict[str, Any],
    scenario: Dict[str, Any],
    user_text: str,
    current_state: str
) -> Optional[Dict[str, Any]]:
    """체크포인트 선택지 label 매칭 처리 (백업 경로).
    
    최근 체크포인트의 선택지 label과 user_text가 일치하면 선택지로 처리합니다.
    
    Args:
        sess: 세션 딕셔너리
        scenario: 시나리오 딕셔너리
        user_text: 사용자 입력 텍스트
        current_state: 현재 상태
        
    Returns:
        선택지가 매칭되면 처리된 응답 딕셔너리, 아니면 None
    """
    # 최근 체크포인트 찾기
    last_checkpoint_id = None
    last_checkpoint_choices = []
    for msg in reversed(sess.get("history", [])):
        if msg.get("role") == "assistant" and msg.get("metadata", {}).get("checkpoint_id"):
            last_checkpoint_id = msg["metadata"]["checkpoint_id"]
            # 체크포인트에서 choices 찾기
            checkpoints = scenario.get("flow", {}).get("checkpoints", [])
            for cp in checkpoints:
                if cp.get("id") == last_checkpoint_id:
                    last_checkpoint_choices = cp.get("choices", [])
                    break
            break
    
    # 선택지 매칭 확인
    selected_choice = None
    if last_checkpoint_id and last_checkpoint_choices:
        for choice in last_checkpoint_choices:
            if choice.get("label") == user_text:
                selected_choice = choice
                break
    
    if not selected_choice:
        return None
    
    # 선택지 처리: user_reaction과 next_state 적용
    user_reaction = selected_choice.get("user_reaction")
    next_state = selected_choice.get("next_state", current_state)
    choice_label = selected_choice.get("label", "")
    
    # 사용자 메시지를 선택지 라벨로 저장
    sess["history"].append({"role": "user", "content": choice_label})
    
    # 상태 전이 처리
    if next_state != current_state:
        sess["current_state"] = next_state
        # 시스템 프롬프트 재생성 (현재 상태 반영)
        sess["system_prompt"] = build_system_prompt(scenario, sess["user_profile"], next_state)
        # 히스토리의 첫 번째 메시지(시스템 메시지) 업데이트
        if sess["history"] and sess["history"][0].get("role") == "system":
            sess["history"][0]["content"] = sess["system_prompt"]
    
    # 종료 상태 처리
    if is_terminal_state(next_state):
        report = get_report_for_terminal_state(next_state, scenario)
        sess["ended"] = True
        sess["current_state"] = next_state
        sess["report"] = report
        return {
            "content": "",
            "event": "END_SIMULATION",
            "report": report,
            "user_reaction": user_reaction,
            "current_state": current_state,
            "next_state": next_state
        }
    
    # 정상 상태 전이: current_state 업데이트 반영 후 LLM 호출로 진행
    return None  # None 반환 시 일반 메시지 처리로 진행


def process_message(
    sess: Dict[str, Any],
    scenario: Dict[str, Any],
    user_text: str
) -> Dict[str, Any]:
    """메시지 처리 메인 로직.
    
    Args:
        sess: 세션 딕셔너리
        scenario: 시나리오 딕셔너리
        user_text: 사용자 입력 텍스트
        
    Returns:
        처리된 응답 딕셔너리
    """
    current_state = sess.get("current_state", SimulationState.INIT)
    
    # 종료 문구 감지
    exit_result = handle_exit_trigger(user_text, scenario, current_state)
    if exit_result:
        sess["ended"] = True
        sess["report"] = exit_result.get("report")
        return exit_result
    
    # 체크포인트 선택지 label 매칭 확인 (백업 경로)
    choice_result = handle_checkpoint_choice_by_label(sess, scenario, user_text, current_state)
    if choice_result:
        return choice_result
    
    # 일반 사용자 메시지 history에 추가
    sess["history"].append({"role": "user", "content": user_text})
    
    # 체크포인트 우선 처리
    current_phase = sess.get("current_phase", 0)
    completed_checkpoints = sess.get("completed_checkpoints", [])
    pending_cp = find_pending_checkpoint(
        scenario=scenario,
        current_state=current_state,
        current_phase=current_phase,
        completed_checkpoints=completed_checkpoints,
    )
    
    if pending_cp is not None:
        # 체크포인트 발동 처리
        return trigger_checkpoint(sess, scenario, pending_cp)
    
    # LLM 호출
    client = get_client()
    reply_text = None
    if client is not None:
        messages = [{"role": m["role"], "content": m["content"]} for m in sess["history"]]
        reply_text = chat_completion(client, messages)
    
    if reply_text is None:
        reply_text = rule_based_reply(
            scenario,
            sess["user_profile"].get("name", "고객"),
            sess["history"],
        )
    
    # LLM 응답 처리
    return handle_llm_response(sess, scenario, reply_text, current_state)

