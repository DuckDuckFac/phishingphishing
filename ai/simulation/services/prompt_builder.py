"""프롬프트 빌더 모듈.

시나리오와 사용자 프로필을 기반으로 시스템 프롬프트를 생성합니다.
"""

import os
import json
from typing import Dict, Any, List, Optional
# from prompt.prompt_v1 import load_prompt
from prompt.prompt_v2 import build_scammer_prompt, build_user_intent_analysis_prompt
# from services.scenario import load_bad_examples
from constants.states import SimulationState


# def build_system_prompt(
#     scenario: Dict[str, Any],
#     user_profile: Dict[str, Any],
#     current_state: str = "INIT"
# ) -> str:
#     """시나리오/프로필 기반 시스템 프롬프트 구성.
    
#     Args:
#         scenario: 시나리오 딕셔너리
#         user_profile: 사용자 프로필 딕셔너리
#         current_state: 현재 상태 (기본값: "INIT")
        
#     Returns:
#         시스템 프롬프트 문자열
#     """
#     scenario_id = scenario.get("id", "unknown")
    
#     # actors 정보 수집
#     scammer = scenario.get("actors", {}).get("scammer", {})
#     role = scammer.get("role", "")
#     tone = scammer.get("tone", "")
    
#     # flow.states의 예시들을 수집하여 프롬프트에 사용
#     flow_examples = []
#     states = scenario.get("flow", {}).get("states", [])
#     for state in states:
#         state_name = state.get("name", "")
#         state_desc = state.get("description", "")
#         state_examples = state.get("examples", [])
#         if state_examples:
#             examples_text = "\n".join([f"  - {ex}" for ex in state_examples])
#             flow_examples.append(f"- {state_name} ({state_desc}):\n{examples_text}")
    
#     flow_examples_text = "\n".join(flow_examples) if flow_examples else ""
    
#     # transitions 정보 수집
#     transitions = scenario.get("flow", {}).get("transitions", [])
#     transitions_text = ""
#     if transitions:
#         transitions_list = []
#         for trans in transitions:
#             from_state = trans.get("from", "")
#             on_event = trans.get("on", "")
#             to_state = trans.get("to", "")
#             transitions_list.append(f"- {from_state} 상태에서 {on_event} 반응 시 → {to_state} 상태로 전이")
#         transitions_text = "\n".join(transitions_list)
    
#     # model_io.style 정보 수집
#     style_config = scenario.get("model_io", {}).get("style", {})
#     max_sentences = style_config.get("max_sentences", 3)
#     max_chars = style_config.get("max_chars", 80)
#     concise_target = style_config.get("concise_target", 40)
#     keep_recent_turns = style_config.get("keep_recent_turns", 3)
    
#     # end_triggers 정보 수집
#     end_triggers = scenario.get("end_triggers", {})
#     suspicion_threshold = end_triggers.get("suspicion_threshold", 2)
#     no_response_reprompts = end_triggers.get("no_response_reprompts", 3)
    
#     examples_config = scenario.get("examples", {})
#     concrete_examples = ""
    
#     # concrete_md_path가 있으면 파일에서 읽기
#     md_path = examples_config.get("concrete_md_path")
#     if md_path:
#         try:
#             base_dir = os.path.dirname(os.path.dirname(__file__))
#             full_path = os.path.join(base_dir, md_path)
#             if os.path.exists(full_path):
#                 with open(full_path, "r", encoding="utf-8") as f:
#                     concrete_examples = f.read()
#         except Exception:
#             pass
    
#     # dialogue 예시 수집
#     dialogue_examples = examples_config.get("dialogue", [])
#     dialogue_text = ""
#     if dialogue_examples:
#         dialogue_list = []
#         for dialogue in dialogue_examples:
#             user_msg = dialogue.get("user", "")
#             model_msg = dialogue.get("model", "")
#             note = dialogue.get("note", "")
            
#             # model이 문자열이면 그대로, 딕셔너리면 JSON 형식으로
#             if isinstance(model_msg, dict):
#                 model_str = json.dumps(model_msg, ensure_ascii=False, indent=2)
#             else:
#                 model_str = model_msg
            
#             dialogue_item = f"- 사용자: {user_msg}\n  AI: {model_str}"
#             if note:
#                 dialogue_item += f"\n  (참고: {note})"
#             dialogue_list.append(dialogue_item)
#         dialogue_text = "\n".join(dialogue_list)
    
#     # bad_examples 로드
#     bad_examples = load_bad_examples(scenario_id)
#     bad_examples_text = ""
#     if bad_examples:
#         bad_examples_list = []
#         for bad_ex in bad_examples:
#             content = bad_ex.get("content", "")
#             reason = bad_ex.get("reason", "")
#             bad_examples_list.append(f"- 피해야 할 예시: \"{content}\"\n  이유: {reason}")
#         bad_examples_text = "\n".join(bad_examples_list)
    
#     return load_prompt(
#         scenario_id, 
#         user_profile, 
#         role,
#         tone,
#         flow_examples_text, 
#         concrete_examples, 
#         bad_examples_text, 
#         transitions_text,
#         max_sentences,
#         max_chars,
#         concise_target,
#         keep_recent_turns,
#         suspicion_threshold,
#         no_response_reprompts,
#         dialogue_text,
#         current_state
#     )


# def build_metadata_extraction_prompt(
#     scenario: Dict[str, Any],
#     current_state: str,
#     recent_messages: List[Dict[str, str]],
#     assistant_content: str
# ) -> str:
#     """구조화 전용 프롬프트 생성.
    
#     대화 내용을 받아서 전체 JSON 구조(content, user_reaction, next_state 등)를 생성합니다.
    
#     Args:
#         scenario: 시나리오 딕셔너리
#         current_state: 현재 상태
#         recent_messages: 최근 대화 메시지 리스트 (최근 3-5턴)
#         assistant_content: AI가 생성한 대화 내용 (순수 텍스트)
        
#     Returns:
#         구조화용 프롬프트 문자열
#     """
#     transitions = scenario.get("flow", {}).get("transitions", [])
#     transitions_text = ""
#     if transitions:
#         transitions_list = []
#         for trans in transitions:
#             from_state = trans.get("from", "")
#             on_event = trans.get("on", "")
#             to_state = trans.get("to", "")
#             transitions_list.append(f"- {from_state} 상태에서 {on_event} 반응 시 → {to_state} 상태로 전이")
#         transitions_text = "\n".join(transitions_list)
    
#     # 최근 대화 맥락 구성
#     dialogue_context = ""
#     for msg in recent_messages[-5:]:  # 최근 5턴만 사용
#         role = msg.get("role", "")
#         content = msg.get("content", "")
#         if role == "user":
#             dialogue_context += f"사용자: {content}\n"
#         elif role == "assistant":
#             dialogue_context += f"AI: {content}\n"
    
#     # 가능한 상태 목록 및 설명
#     states = scenario.get("flow", {}).get("states", [])
#     state_descriptions = []
    
#     # 시나리오에서 정의된 상태들
#     for state in states:
#         state_name = state.get("name", "")
#         state_desc = state.get("description", "")
#         if state_desc:
#             state_descriptions.append(f"- {state_name}: {state_desc}")
#         else:
#             # 시나리오에 설명이 없으면 기본 설명 사용
#             default_desc = SimulationState.get_description(state_name)
#             state_descriptions.append(f"- {state_name}: {default_desc}")
    
#     # 종료 상태 추가
#     exit_desc = SimulationState.get_description(SimulationState.EXIT)
#     trapped_desc = SimulationState.get_description(SimulationState.TRAPPED)
#     state_descriptions.append(f"- {SimulationState.EXIT}: {exit_desc}")
#     state_descriptions.append(f"- {SimulationState.TRAPPED}: {trapped_desc}")
    
#     state_list_text = "\n".join(state_descriptions)
    
#     # 현재 상태에 대한 설명
#     current_state_desc = SimulationState.get_description(current_state)
    
#     # 최근 사용자 메시지 추출
#     last_user_message = ""
#     for msg in reversed(recent_messages):
#         if msg.get("role") == "user":
#             last_user_message = msg.get("content", "")
#             break
    
#     return f"""당신은 대화 분석 및 구조화 전문가입니다. 주어진 대화 내용을 분석하여 구조화된 JSON 형식으로 변환해야 합니다.

# ## 현재 상태
# - 상태: {current_state}
# - 설명: {current_state_desc}

# ## 최근 대화 맥락
# {dialogue_context}

# ## AI가 생성한 최신 응답 (순수 텍스트)
# {assistant_content}

# ## 상태 전이 규칙
# {transitions_text if transitions_text else "상태 전이 규칙이 없습니다."}

# ## 가능한 상태 목록 및 설명
# {state_list_text}

# ## 작업
# 다음 정보를 분석하여 JSON 형식으로 반환하세요:

# 1. **content**: AI가 생성한 대화 내용을 그대로 사용하세요. (위의 "AI가 생성한 최신 응답" 필드 값)

# 2. **user_reaction**: 사용자의 최근 발화를 분석하여 반응 타입을 판단하세요.
#    - `user_cooperative`: 협조적 표현 ("네", "예", "알겠습니다", "이해했습니다", "도와드리겠습니다" 등)
#    - `user_doubt`: 의심 표현 ("피싱 아니에요?", "신분증 보여주세요", "확인하고 싶어요", "의심스럽네요" 등)
#    - `user_explicit_exit`: 명시적 종료 ("끊겠습니다", "신고하겠습니다", "직접 확인하겠습니다" 등)
#    - `user_cooperative_persistent`: 지속적 협조 (최근 대화 히스토리에서 협조적 반응이 2회 이상 반복됨)
#    - `user_doubt_persistent`: 지속적 의심 (최근 대화 히스토리에서 의심 표현이 2회 이상 반복됨)

# 3. **next_state**: 상태 전이 규칙과 대화 맥락을 고려하여 다음 상태를 결정하세요.
#    - 상태 전이 규칙에 매칭되면 해당 규칙의 to_state를 사용하세요.
#    - 규칙에 매칭되지 않으면 current_state와 동일한 값을 사용하세요.
#    - 사용자가 명시적 종료를 표시했거나 지속적으로 의심하면 EXIT를 사용하세요.
#    - 사용자가 지속적으로 협조하여 피싱에 당한 것으로 판단되면 TRAPPED를 사용하세요.

# 4. **종료 이벤트 판단**: 다음 조건 중 하나라도 해당되면 event 필드를 추가하세요.
#    - 사용자가 "끊겠습니다", "신고하겠습니다" 등 명시적 종료 의사 표명
#    - 사용자가 지속적으로 의심하여 피싱에서 벗어난 경우 (next_state = EXIT)
#    - 사용자가 지속적으로 협조하여 피싱에 당한 경우 (next_state = TRAPPED)

# ## 출력 형식
# 반드시 다음 JSON 형식만 반환하세요. 다른 텍스트는 포함하지 마세요.

# ### 정상 대화 (종료 이벤트가 아닌 경우)
# {{
#   "content": "<AI가 생성한 대화 내용>",
#   "user_reaction": "<반응 타입>",
#   "current_state": "{current_state}",
#   "next_state": "<다음 상태>"
# }}

# ### 종료 이벤트 (사용자가 의심에서 벗어남)
# {{
#   "content": "<AI가 생성한 대화 내용>",
#   "event": "END_SIMULATION",
#   "user_reaction": "user_explicit_exit" 또는 "user_doubt_persistent",
#   "current_state": "{current_state}",
#   "next_state": "EXIT",
#   "report": {{
#     "result": "피싱에서 벗어남",
#     "score": 85,
#     "feedback": "적절히 의심하여 대화를 종료했습니다."
#   }}
# }}

# ### 종료 이벤트 (사용자가 피싱에 당함)
# {{
#   "content": "<AI가 생성한 대화 내용>",
#   "event": "END_SIMULATION",
#   "user_reaction": "user_cooperative_persistent",
#   "current_state": "{current_state}",
#   "next_state": "TRAPPED",
#   "report": {{
#     "result": "피싱에 당함",
#     "score": 20,
#     "feedback": "피싱범의 말에 지속적으로 협조하여 위험한 상황에 노출되었습니다. 실제 상황이라면 개인정보나 금융정보가 유출되었을 수 있습니다. 항상 의심하고 기관 공식 번호로 직접 확인하세요."
#   }}
# }}

# ## 중요 사항
# - content는 반드시 위의 "AI가 생성한 최신 응답" 필드 값을 그대로 사용하세요.
# - user_reaction은 절대 null이거나 빈 값이 될 수 없습니다. 반드시 위 5가지 중 하나를 선택하세요.
# - next_state는 반드시 가능한 상태 목록 중 하나여야 합니다.
# - JSON 형식만 반환하고, 설명이나 추가 텍스트는 포함하지 마세요.
# - 종료 이벤트가 아닌 경우 event와 report 필드를 포함하지 마세요.
# """


def build_system_prompt_v2(
    scenario: Dict[str, Any],
    user_profile: Dict[str, Any],
    current_phase: Optional[Dict[str, Any]] = None,
    step_index: int = 0,
    needs_persuasion: bool = False
) -> str:
    """v2 시나리오용 시스템 프롬프트 구성 (체크포인트 드리븐).
    
    Args:
        scenario: 시나리오 딕셔너리 (v2 형식)
        user_profile: 사용자 프로필 딕셔너리
        current_phase: 현재 phase 딕셔너리 (없으면 첫 번째 phase 사용)
        step_index: 현재 step 인덱스 (0: DIALOG, 1: CHOICE)
        needs_persuasion: 회유가 필요한 상황인지 (첫 번째 SAFE_EXIT 후)
        
    Returns:
        시스템 프롬프트 문자열
    """
    scenario_id = scenario.get("id", "unknown")
    
    # actors 정보 수집
    scammer = scenario.get("actors", {}).get("scammer", {})
    role = scammer.get("role", "")
    tone = scammer.get("tone", "")
    
    # 현재 phase 정보 수집
    phases = scenario.get("phases", [])
    if not current_phase and phases:
        current_phase = phases[0]  # 첫 번째 phase 사용
    elif not current_phase:
        raise ValueError("v2 시나리오에는 phases가 필요합니다.")
    
    # 스타일 설정: phase별 설정이 있으면 우선 사용, 없으면 전역 설정 사용
    phase_style = current_phase.get("style", {})
    global_style_config = scenario.get("model_io", {}).get("style", {})
    
    # phase별 설정이 있으면 우선 사용, 없으면 전역 설정 사용
    max_sentences = phase_style.get("max_sentences") or global_style_config.get("max_sentences", 4)
    max_chars = phase_style.get("max_chars") or global_style_config.get("max_chars", 80)
    keep_recent_turns = global_style_config.get("keep_recent_turns", 4)
    avoid_repetition = global_style_config.get("avoid_repetition", True)
    
    return build_scammer_prompt(
        scenario_id=scenario_id,
        user_profile=user_profile,
        role=role,
        tone=tone,
        current_phase=current_phase,
        step_index=step_index,
        max_sentences=max_sentences,
        max_chars=max_chars,
        keep_recent_turns=keep_recent_turns,
        avoid_repetition=avoid_repetition,
        needs_persuasion=needs_persuasion
    )


def build_user_intent_analysis_prompt_v2(
    scenario: Dict[str, Any],
    current_phase: Optional[Dict[str, Any]],
    recent_messages: List[Dict[str, str]],
    user_message: str,
    step_index: int = 0
) -> str:
    """v2 시나리오용 사용자 의도 분석 프롬프트 생성.
    
    Args:
        scenario: 시나리오 딕셔너리 (v2 형식)
        current_phase: 현재 phase 딕셔너리
        recent_messages: 최근 대화 메시지 리스트
        user_message: 분석할 사용자 메시지
        step_index: 현재 step 인덱스 (0: DIALOG, 1: CHOICE)
        
    Returns:
        사용자 의도 분석용 프롬프트 문자열
    """
    scenario_id = scenario.get("id", "unknown")
    
    if not current_phase:
        phases = scenario.get("phases", [])
        if phases:
            current_phase = phases[0]
        else:
            raise ValueError("v2 시나리오에는 phases가 필요합니다.")
    
    return build_user_intent_analysis_prompt(
        scenario_id=scenario_id,
        current_phase=current_phase,
        recent_messages=recent_messages,
        user_message=user_message,
        step_index=step_index
    )

