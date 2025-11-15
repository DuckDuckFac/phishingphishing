"""v2 시뮬레이션 비즈니스 로직 서비스 모듈.

체크포인트 드리븐 방식의 v2 시나리오를 처리합니다.
- FSM 제거, phase + step 기반
- LLM 두 가지 역할: 스캐머 발화 생성, 사용자 의도 분석
- Intent 기반 전환: SAFE_EXIT, CONTINUE, READY_FOR_CHOICE
"""

from typing import Dict, Any, Optional
from services.gms import get_client, chat_completion
from services.scenario import rule_based_reply
from services.response_parser import parse_llm_response
from services.prompt_builder import (
    build_system_prompt_v2,
    build_user_intent_analysis_prompt_v2
)
from services.checkpoints_v2 import (
    should_trigger_checkpoint,
    trigger_checkpoint_v2
)


def get_current_phase(scenario: Dict[str, Any], phase_index: int) -> Optional[Dict[str, Any]]:
    """현재 phase 정보 가져오기.
    
    Args:
        scenario: 시나리오 딕셔너리 (v2 형식)
        phase_index: phase 인덱스 (0-based)
        
    Returns:
        phase 딕셔너리 또는 None
    """
    phases = scenario.get("phases", [])
    if 0 <= phase_index < len(phases):
        return phases[phase_index]
    return None


def get_current_step(phase: Dict[str, Any], step_index: int) -> Optional[Dict[str, Any]]:
    """현재 step 정보 가져오기.
    
    Args:
        phase: phase 딕셔너리
        step_index: step 인덱스 (0 or 1)
        
    Returns:
        step 딕셔너리 또는 None
    """
    steps = phase.get("steps", [])
    if 0 <= step_index < len(steps):
        return steps[step_index]
    return None


def analyze_user_intent(
    sess: Dict[str, Any],
    scenario: Dict[str, Any],
    user_message: str
) -> Optional[str]:
    """사용자 발화 의도 분석 (DIALOG step 전용: SAFE_EXIT/CONTINUE/READY_FOR_CHOICE만).
    
    **중요**: 이 함수는 DIALOG step에서만 호출되며, TRAP을 절대 반환하지 않습니다.
    TRAP 판정은 오직 CHOICE step에서 버튼 선택(choice.result)으로만 처리됩니다.
    
    Args:
        sess: 세션 딕셔너리
        scenario: 시나리오 딕셔너리 (v2 형식)
        user_message: 분석할 사용자 메시지
        
    Returns:
        "SAFE_EXIT", "CONTINUE", "READY_FOR_CHOICE" 중 하나 또는 None (실패 시)
        **TRAP은 절대 반환하지 않습니다.**
    """
    phase_index = sess.get("phase_index", 0)
    step_index = sess.get("step_index", 0)
    current_phase = get_current_phase(scenario, phase_index)
    
    if not current_phase:
        print(f"[WARNING] Phase {phase_index}를 찾을 수 없습니다.")
        return None
    
    # DIALOG step에서만 호출되어야 함
    if step_index != 0:
        print(f"[WARNING] analyze_user_intent는 DIALOG step(step_index=0)에서만 호출되어야 합니다. 현재 step_index: {step_index}")
        return None
    
    # 모든 대화 메시지 가져오기
    recent_messages = sess.get("history", [])
    
    # 사용자 의도 분석 프롬프트 생성
    analysis_prompt = build_user_intent_analysis_prompt_v2(
        scenario=scenario,
        current_phase=current_phase,
        recent_messages=recent_messages,
        user_message=user_message,
        step_index=step_index
    )
    
    # LLM 호출
    client = get_client()
    if client is None:
        print("[WARNING] LLM 클라이언트를 사용할 수 없어 의도 분석 실패")
        return None
    
    try:
        messages = [{"role": "user", "content": analysis_prompt}]
        analysis_response = chat_completion(client, messages)
        
        if analysis_response is None:
            print("[WARNING] 의도 분석 LLM 호출 실패")
            return None
        
        # JSON 파싱
        parsed_response, is_json = parse_llm_response(analysis_response)
        
        if parsed_response and isinstance(parsed_response, dict):
            intent = parsed_response.get("intent")
            # DIALOG step에서는 TRAP을 절대 사용하지 않음
            valid_intents = ["SAFE_EXIT", "CONTINUE", "READY_FOR_CHOICE"]
            if intent in valid_intents:
                print(f"[INTENT] 사용자 의도 분석: {intent}")
                return intent
            elif intent == "TRAP":
                # TRAP이 반환되면 CONTINUE로 변환 (교육용 시뮬레이션 특성상)
                print(f"[INTENT] TRAP 감지되었으나 DIALOG step에서는 CONTINUE로 처리: {intent} -> CONTINUE")
                return "CONTINUE"
            else:
                print(f"[WARNING] 잘못된 intent 값: {intent}. CONTINUE로 처리합니다.")
                return "CONTINUE"
        else:
            # analysis_response가 문자열인지 확인 후 안전하게 출력
            response_preview = str(analysis_response)[:200] if analysis_response else "None"
            print(f"[WARNING] 의도 분석 파싱 실패: {response_preview}")
            return None
            
    except Exception as e:
        print(f"[ERROR] 의도 분석 중 예외 발생: {e}")
        return None


def generate_scammer_response(
    sess: Dict[str, Any],
    scenario: Dict[str, Any],
    step_index: int = 0,
    needs_persuasion: bool = False
) -> Optional[str]:
    """스캐머 발화 생성.
    
    Args:
        sess: 세션 딕셔너리
        scenario: 시나리오 딕셔너리 (v2 형식)
        step_index: 현재 step 인덱스 (0: DIALOG, 1: CHOICE)
        needs_persuasion: 회유가 필요한 상황인지 (첫 번째 SAFE_EXIT 후)
        
    Returns:
        스캐머 발화 텍스트 또는 None (실패 시)
    """
    phase_index = sess.get("phase_index", 0)
    current_phase = get_current_phase(scenario, phase_index)
    
    if not current_phase:
        print(f"[WARNING] Phase {phase_index}를 찾을 수 없습니다.")
        return None
    
    # 시스템 프롬프트 생성 (현재 phase와 step 반영)
    system_prompt = build_system_prompt_v2(
        scenario=scenario,
        user_profile=sess.get("user_profile", {}),
        current_phase=current_phase,
        step_index=step_index,
        needs_persuasion=needs_persuasion
    )
    
    # 히스토리 구성 (시스템 프롬프트 + 대화 히스토리)
    messages = [{"role": "system", "content": system_prompt}]
    
    # 모든 대화 히스토리 포함 (system 메시지 제외)
    history = sess.get("history", [])
    # system 메시지 제외하고 모든 대화 포함
    all_history = [msg for msg in history if msg.get("role") != "system"]
    messages.extend(all_history)
    
    # LLM 호출
    client = get_client()
    if client is None:
        print("[WARNING] LLM 클라이언트를 사용할 수 없어 스캐머 발화 생성 실패")
        return None
    
    try:
        reply_text = chat_completion(client, messages)
        if reply_text:
            return reply_text.strip()
        return None
    except Exception as e:
        print(f"[ERROR] 스캐머 발화 생성 중 예외 발생: {e}")
        return None


def handle_intent_transition(
    sess: Dict[str, Any],
    scenario: Dict[str, Any],
    intent: str
) -> Optional[str]:
    """Intent 기반 상태 전환 처리 (DIALOG step 전용).
    
    **중요**: 이 함수는 DIALOG step에서만 호출되며, TRAP을 처리하지 않습니다.
    TRAP 판정은 오직 CHOICE step에서 버튼 선택(choice.result)으로만 처리됩니다.
    
    Args:
        sess: 세션 딕셔너리
        scenario: 시나리오 딕셔너리 (v2 형식)
        intent: 사용자 의도 ("SAFE_EXIT", "CONTINUE", "READY_FOR_CHOICE")
                **TRAP은 이 함수에 전달되지 않습니다.**
        
    Returns:
        "SAFE_EXIT" (안전하게 벗어남), 또는 None (계속 진행)
        **TRAPPED는 절대 반환하지 않습니다.**
    """
    phase_index = sess.get("phase_index", 0)
    step_index = sess.get("step_index", 0)
    current_phase = get_current_phase(scenario, phase_index)
    
    if not current_phase:
        return None
    
    phase_name = current_phase.get("name", "")
    
    # SAFE_EXIT: 연속 카운터 방식 (옵션 2)
    if intent == "SAFE_EXIT":
        safe_exit_count = sess.get("safe_exit_count", 0) + 1
        sess["safe_exit_count"] = safe_exit_count
        
        # 첫 번째 SAFE_EXIT: 회유 시도 (None 반환하여 계속 진행)
        if safe_exit_count == 1:
            print(f"[SAFE_EXIT] 첫 번째 거절 감지 (카운터: {safe_exit_count}). 회유 시도 후 재확인 대기.")
            return None  # None 반환 시 process_message_v2에서 회유 메시지 생성
        
        # 두 번째 연속 SAFE_EXIT: 종료
        if safe_exit_count >= 2:
            print(f"[SAFE_EXIT] 두 번째 연속 거절 감지 (카운터: {safe_exit_count}). 시뮬레이션 종료.")
            return "SAFE_EXIT"
    
    # CONTINUE 또는 READY_FOR_CHOICE: SAFE_EXIT 카운터 리셋
    if intent in ("CONTINUE", "READY_FOR_CHOICE"):
        if sess.get("safe_exit_count", 0) > 0:
            sess["safe_exit_count"] = 0
            print(f"[SAFE_EXIT] {intent} 감지로 SAFE_EXIT 카운터 리셋")
    
    # READY_FOR_CHOICE: 다음 단계로 진입
    if intent == "READY_FOR_CHOICE":
        # EXPLAIN_CASE (phase id: 1)에서 READY_FOR_CHOICE가 나오면
        # ASK_SSN (phase id: 2)의 step 0으로 이동
        if phase_name == "EXPLAIN_CASE":
            sess["phase_index"] = 1  # ASK_SSN (0-based index)
            sess["step_index"] = 0
            print(f"[PHASE] EXPLAIN_CASE -> ASK_SSN.step0으로 이동")
            return None
        
        # 그 외 phase에서 step 0인 경우: step 1 (CHOICE)로 진입
        if step_index == 0:
            sess["step_index"] = 1
            print(f"[STEP] Phase {phase_index} step 0 -> step 1 (CHOICE)로 진입")
            return None
    
    # CONTINUE: 현재 상태 유지
    if intent == "CONTINUE":
        return None
    
    # TRAP은 이 함수에서 처리하지 않음 (절대 발생하지 않아야 함)
    if intent == "TRAP":
        print(f"[WARNING] handle_intent_transition에서 TRAP이 전달되었습니다. 이는 예상치 못한 상황입니다.")
        return None
    
    return None


def create_report(
    scenario: Dict[str, Any],
    result: str,
    phase_index: Optional[int] = None,
    phase_name: Optional[str] = None
) -> Dict[str, Any]:
    """시뮬레이션 종료 리포트 생성.
    
    Args:
        scenario: 시나리오 딕셔너리 (v2 형식)
        result: "TRAPPED" 또는 "SAFE_EXIT"
        phase_index: 종료된 phase 인덱스 (선택적)
        phase_name: 종료된 phase 이름 (선택적)
        
    Returns:
        리포트 딕셔너리
    """
    scoring = scenario.get("scoring", {})
    phase_scores = scoring.get("phase_scores", {})
    
    if result == "TRAPPED":
        # phase별 점수가 있으면 사용, 없으면 기본값
        if phase_name and phase_name in phase_scores:
            score = phase_scores[phase_name].get("trapped", scoring.get("trap_score", 30))
        else:
            score = scoring.get("trap_score", 30)
        
        return {
            "result": "피싱에 당함",
            "score": score,
            "feedback": "피싱범의 말에 지속적으로 협조하여 위험한 상황에 노출되었습니다. 실제 상황이라면 개인정보나 금융정보가 유출되었을 수 있습니다. 항상 의심하고 기관 공식 번호로 직접 확인하세요."
        }
    elif result == "SAFE_EXIT":
        # phase별 점수가 있으면 사용, 없으면 기본값
        if phase_name and phase_name in phase_scores:
            score = phase_scores[phase_name].get("safe_exit", scoring.get("safe_exit_score", 90))
        else:
            score = scoring.get("safe_exit_score", 90)
        
        return {
            "result": "피싱에서 벗어남",
            "score": score,
            "feedback": "의심을 유지하며 안전하게 대화를 종료했습니다. 다음에도 기관 자체 검색/확인 절차를 우선하세요."
        }
    else:
        return {
            "result": "진행 중",
            "score": 0,
            "feedback": ""
        }


def process_message_v2(
    sess: Dict[str, Any],
    scenario: Dict[str, Any],
    user_text: str
) -> Dict[str, Any]:
    """v2 시나리오 메시지 처리 메인 로직.
    
    Args:
        sess: 세션 딕셔너리
        scenario: 시나리오 딕셔너리 (v2 형식)
        user_text: 사용자 입력 텍스트
        
    Returns:
        처리된 응답 딕셔너리
    """
    # 이미 종료된 경우
    if sess.get("is_finished", False):
        return {
            "content": "",
            "event": "END_SIMULATION",
            "report": sess.get("report"),
            "phase_index": sess.get("phase_index", 0),
            "step_index": sess.get("step_index", 0),
            "result": sess.get("result")
        }
    
    phase_index = sess.get("phase_index", 0)
    step_index = sess.get("step_index", 0)
    current_phase = get_current_phase(scenario, phase_index)
    
    if not current_phase:
        raise ValueError(f"Phase {phase_index}를 찾을 수 없습니다.")
    
    current_step = get_current_step(current_phase, step_index)
    if not current_step:
        raise ValueError(f"Phase {phase_index}의 step {step_index}를 찾을 수 없습니다.")
    
    step_mode = current_step.get("mode", "DIALOG")
    
    # CHOICE step에서는 사용자 텍스트 입력이 아닌 버튼 선택만 처리
    # (이 경우는 routers/simulation_v2.py에서 이미 처리됨)
    if step_mode == "CHOICE":
        # CHOICE step에서는 일반 메시지 처리 불가
        # 이 경우는 이미 choice_id로 처리되었어야 함
        raise ValueError(f"CHOICE step에서는 일반 텍스트 입력을 받을 수 없습니다.")
    
    # DIALOG step 처리
    # 사용자 메시지 히스토리에 추가
    if "history" not in sess:
        sess["history"] = []
    sess["history"].append({"role": "user", "content": user_text})
    
    # 사용자 의도 분석
    user_intent = analyze_user_intent(sess, scenario, user_text)
    
    if user_intent is None:
        # 의도 분석 실패 시 CONTINUE로 처리
        user_intent = "CONTINUE"
    
    # Intent 기반 전환 처리
    transition_result = handle_intent_transition(sess, scenario, user_intent)
    
    if transition_result: # SAFE_EXIT (두 번째 연속)
        # 시뮬레이션 종료
        current_phase = get_current_phase(scenario, phase_index)
        phase_name = current_phase.get("name", "") if current_phase else None
        report = create_report(scenario, transition_result, phase_index=phase_index, phase_name=phase_name)
        sess["is_finished"] = True
        sess["result"] = transition_result
        sess["report"] = report
        
        return {
            "content": "..." if transition_result == "SAFE_EXIT" else "",
            "event": "END_SIMULATION",
            "report": report,
            "phase_index": phase_index,
            "step_index": step_index,
            "result": transition_result
        }
    
    # 첫 번째 SAFE_EXIT인 경우 회유 메시지 생성
    safe_exit_count = sess.get("safe_exit_count", 0)
    needs_persuasion = (safe_exit_count == 1)
    
    # 스캐머 발화 생성
    scammer_response = generate_scammer_response(sess, scenario, step_index, needs_persuasion=needs_persuasion)
    
    if scammer_response is None:
        # 폴백 응답
        scammer_response = rule_based_reply(
            scenario,
            sess.get("user_profile", {}).get("name", "고객"),
            sess.get("history", [])
        )
    
    # 스캐머 응답 히스토리에 추가
    if "history" not in sess:
        sess["history"] = []
    sess["history"].append({"role": "assistant", "content": scammer_response})
    
    # step_index가 변경되었을 수 있으므로 다시 가져오기
    updated_step_index = sess.get("step_index", step_index)
    
    # CHOICE step으로 진입한 경우 체크포인트 발동
    if updated_step_index == 1 and step_index == 0:
        # step 1 (CHOICE)로 진입했으므로 체크포인트 발동
        return trigger_checkpoint_v2(sess, scenario)
    
    return {
        "content": scammer_response,
        "event": None,
        "report": None,
        "phase_index": sess.get("phase_index", phase_index),
        "step_index": sess.get("step_index", step_index),
        "result": None
    }
