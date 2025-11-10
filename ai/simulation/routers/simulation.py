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
from services.scenario import list_scenarios, load_scenario, contains_sensitive, rule_based_reply, load_bad_examples, check_inappropriate_response
from services.session import get_session, save_session
from services.gms import get_client, chat_completion
from prompt.prompt import load_prompt

router = APIRouter()

def _build_system_prompt(scenario: Dict[str, Any], user_profile: Dict[str, Any]) -> str:
    """시나리오/프로필 기반 시스템 프롬프트 구성."""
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
        dialogue_text
    )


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
        "system_prompt": _build_system_prompt(scenario, user_profile),
        "history": [],
        "current_state": "INIT",  # 상태 머신: 현재 상태 추적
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
        return {"content": "", "event": "END_SIMULATION", "report": sess.get("report")}

    scenario = sess["scenario"]

    # 민감어 감지
    if contains_sensitive(req.user_text, scenario):
        report = scenario.get("safety_triggers", {}).get("on_detect", {}).get("report")
        if not report:
            report = scenario.get("scoring", {}).get("defaults", {}).get("blocked")
        sess["ended"] = True
        sess["report"] = report
        # 변경된 세션 저장
        save_session(req.session_id, sess)
        return {"content": "", "event": "END_SIMULATION", "report": report}

    # 유저 발화 history에 추가
    sess["history"].append({"role": "user", "content": req.user_text})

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

    # 부적절한 응답 검증
    bad_examples = load_bad_examples(sess["scenario_id"])
    if bad_examples and reply_text:
        validation_result = check_inappropriate_response(reply_text, bad_examples)
        if validation_result.get("is_inappropriate"):
            # 부적절한 응답이 감지되면 폴백 응답 사용
            matched_example = validation_result.get("matched_example", {})
            reason = matched_example.get("reason", "부적절한 응답 패턴 감지")
            # 로그 출력 (나중에 모니터링에 활용 가능)
            print(f"[WARNING] 부적절한 응답 감지: {reply_text[:50]}... 이유: {reason}")
            # 폴백 응답으로 대체
            reply_text = rule_based_reply(
                scenario,
                sess["user_profile"].get("name", "고객"),
                sess["history"],
            )

    # 모델이 JSON 문자열 형태로 반환하는 경우 파싱하여 content/event/response를 반영
    if isinstance(reply_text, str) and reply_text.strip().startswith("{"):
        try:
            parsed = json.loads(reply_text)
            if isinstance(parsed, dict):
                # END_SIMULATION 이벤트를 그대로 전달
                if parsed.get("event") == "END_SIMULATION":
                    report = parsed.get("report")
                    sess["ended"] = True
                    sess["report"] = report
                    return {"content": "", "event": "END_SIMULATION", "report": report}
                # 일반 content만 있으면 content 값만 사용
                if "content" in parsed:
                    reply_text = str(parsed.get("content") or "")
        except Exception:
            # 파싱 실패 시 원문 문자열 사용
            pass

    # 종료 문구 감지
    lower_in = req.user_text.lower()
    exit_phrases = scenario.get("end_triggers", {}).get("explicit_exit_phrases", [])
    if any(p.lower() in lower_in for p in exit_phrases):
        report = scenario.get("scoring", {}).get("defaults", {}).get("success")
        sess["ended"] = True
        sess["report"] = report
        return {"content": "", "event": "END_SIMULATION", "report": report}

    # assistant 응답 history에 추가
    sess["history"].append({"role": "assistant", "content": reply_text})
    # 변경된 세션 저장
    save_session(req.session_id, sess)

    return {"content": reply_text}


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
