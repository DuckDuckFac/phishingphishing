"""프롬프트 빌더 모듈.

시나리오와 사용자 프로필을 기반으로 시스템 프롬프트를 생성합니다.
"""

import os
import json
from typing import Dict, Any
from prompt.prompt import load_prompt
from services.scenario import load_bad_examples


def build_system_prompt(
    scenario: Dict[str, Any],
    user_profile: Dict[str, Any],
    current_state: str = "INIT"
) -> str:
    """시나리오/프로필 기반 시스템 프롬프트 구성.
    
    Args:
        scenario: 시나리오 딕셔너리
        user_profile: 사용자 프로필 딕셔너리
        current_state: 현재 상태 (기본값: "INIT")
        
    Returns:
        시스템 프롬프트 문자열
    """
    scenario_id = scenario.get("id", "unknown")
    
    # actors 정보 수집
    scammer = scenario.get("actors", {}).get("scammer", {})
    role = scammer.get("role", "")
    tone = scammer.get("tone", "")
    
    # flow.states의 예시들을 수집하여 프롬프트에 사용
    flow_examples = []
    states = scenario.get("flow", {}).get("states", [])
    for state in states:
        state_name = state.get("name", "")
        state_desc = state.get("description", "")
        state_examples = state.get("examples", [])
        if state_examples:
            examples_text = "\n".join([f"  - {ex}" for ex in state_examples])
            flow_examples.append(f"- {state_name} ({state_desc}):\n{examples_text}")
    
    flow_examples_text = "\n".join(flow_examples) if flow_examples else ""
    
    # transitions 정보 수집
    transitions = scenario.get("flow", {}).get("transitions", [])
    transitions_text = ""
    if transitions:
        transitions_list = []
        for trans in transitions:
            from_state = trans.get("from", "")
            on_event = trans.get("on", "")
            to_state = trans.get("to", "")
            transitions_list.append(f"- {from_state} 상태에서 {on_event} 반응 시 → {to_state} 상태로 전이")
        transitions_text = "\n".join(transitions_list)
    
    # model_io.style 정보 수집
    style_config = scenario.get("model_io", {}).get("style", {})
    max_sentences = style_config.get("max_sentences", 3)
    max_chars = style_config.get("max_chars", 80)
    concise_target = style_config.get("concise_target", 40)
    keep_recent_turns = style_config.get("keep_recent_turns", 3)
    
    # end_triggers 정보 수집
    end_triggers = scenario.get("end_triggers", {})
    suspicion_threshold = end_triggers.get("suspicion_threshold", 2)
    no_response_reprompts = end_triggers.get("no_response_reprompts", 3)
    
    examples_config = scenario.get("examples", {})
    concrete_examples = ""
    
    # concrete_md_path가 있으면 파일에서 읽기
    md_path = examples_config.get("concrete_md_path")
    if md_path:
        try:
            base_dir = os.path.dirname(os.path.dirname(__file__))
            full_path = os.path.join(base_dir, md_path)
            if os.path.exists(full_path):
                with open(full_path, "r", encoding="utf-8") as f:
                    concrete_examples = f.read()
        except Exception:
            pass
    
    # dialogue 예시 수집
    dialogue_examples = examples_config.get("dialogue", [])
    dialogue_text = ""
    if dialogue_examples:
        dialogue_list = []
        for dialogue in dialogue_examples:
            user_msg = dialogue.get("user", "")
            model_msg = dialogue.get("model", "")
            note = dialogue.get("note", "")
            
            # model이 문자열이면 그대로, 딕셔너리면 JSON 형식으로
            if isinstance(model_msg, dict):
                model_str = json.dumps(model_msg, ensure_ascii=False, indent=2)
            else:
                model_str = model_msg
            
            dialogue_item = f"- 사용자: {user_msg}\n  AI: {model_str}"
            if note:
                dialogue_item += f"\n  (참고: {note})"
            dialogue_list.append(dialogue_item)
        dialogue_text = "\n".join(dialogue_list)
    
    # bad_examples 로드
    bad_examples = load_bad_examples(scenario_id)
    bad_examples_text = ""
    if bad_examples:
        bad_examples_list = []
        for bad_ex in bad_examples:
            content = bad_ex.get("content", "")
            reason = bad_ex.get("reason", "")
            bad_examples_list.append(f"- 피해야 할 예시: \"{content}\"\n  이유: {reason}")
        bad_examples_text = "\n".join(bad_examples_list)
    
    return load_prompt(
        scenario_id, 
        user_profile, 
        role,
        tone,
        flow_examples_text, 
        concrete_examples, 
        bad_examples_text, 
        transitions_text,
        max_sentences,
        max_chars,
        concise_target,
        keep_recent_turns,
        suspicion_threshold,
        no_response_reprompts,
        dialogue_text,
        current_state
    )

