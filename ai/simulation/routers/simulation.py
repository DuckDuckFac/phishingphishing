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
from services.scenario import list_scenarios, load_scenario, rule_based_reply, load_bad_examples, find_pending_checkpoint, choose_required_line
# from services.scenario import list_scenarios, load_scenario, contains_sensitive, rule_based_reply, load_bad_examples, find_pending_checkpoint, choose_required_line
# from services.scenario import list_scenarios, load_scenario, contains_sensitive, rule_based_reply, load_bad_examples, check_inappropriate_response, find_pending_checkpoint, choose_required_line
from services.session import get_session, save_session
from services.gms import get_client, chat_completion
from prompt.prompt import load_prompt
from services.checkpoints import handle_checkpoint_choice

router = APIRouter()

def _validate_and_log_state_transition(
    current_state: str, 
    user_reaction: str, 
    llm_next_state: str, 
    transitions: list
) -> None:
    """transitions 규칙에 따라 next_state를 검증하고 경고 로그만 출력.
    
    Args:
        current_state: 현재 상태
        user_reaction: 사용자 반응 타입
        llm_next_state: LLM이 반환한 next_state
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
            if to_state != llm_next_state:
                # LLM이 반환한 상태와 규칙이 다르면 경고 로그만 출력
                print(f"[WARNING] 상태 전이 불일치: LLM={llm_next_state}, 규칙={to_state} (현재={current_state}, 반응={user_reaction})")
            return
    
    # 매칭되는 규칙이 없는데 상태가 변경되면 경고 로그
    if llm_next_state != current_state:
        print(f"[WARNING] 상태 전이 규칙 없음: LLM={llm_next_state}, 현재={current_state} (반응={user_reaction})")

def _build_system_prompt(scenario: Dict[str, Any], user_profile: Dict[str, Any], current_state: str = "INIT") -> str:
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
        dialogue_text,
        current_state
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
        "system_prompt": _build_system_prompt(scenario, user_profile, "INIT"),
        "history": [],
        "current_state": "INIT",  # 상태 머신: 현재 상태 추적
        "current_phase": 0,
        "completed_checkpoints": [],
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
        return {
            "content": "",
            "event": "END_SIMULATION",
            "report": sess.get("report"),
            "current_state": sess.get("current_state", "INIT"),
            "next_state": sess.get("current_state", "INIT")
        }

    scenario = sess["scenario"]
    current_state = sess.get("current_state", "INIT")

    # # 민감어 감지
    # if contains_sensitive(req.user_text, scenario):
    #     report = scenario.get("safety_triggers", {}).get("on_detect", {}).get("report")
    #     if not report:
    #         report = scenario.get("scoring", {}).get("defaults", {}).get("blocked")
    #     sess["ended"] = True
    #     sess["report"] = report
    #     # 변경된 세션 저장
    #     save_session(req.session_id, sess)
    #     return {
    #         "content": "",
    #         "event": "END_SIMULATION",
    #         "report": report,
    #         "current_state": current_state,
    #         "next_state": "EXIT"
    #     }

    # 선택지 처리: checkpoint_id와 choice_id가 오면 LLM 없이 즉시 처리
    if req.choice_id and req.checkpoint_id:
        try:
            resp = handle_checkpoint_choice(
                sess=sess,
                scenario=scenario,
                checkpoint_id=req.checkpoint_id,
                choice_id=req.choice_id,
            )
            save_session(req.session_id, sess)
            return resp
        except Exception as e:
            raise HTTPException(status_code=400, detail=str(e))

    # 선택지 처리: 최근 체크포인트의 선택지와 매칭 확인 (label 매칭 백업 경로)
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
            if choice.get("label") == req.user_text:
                selected_choice = choice
                break
    
    if selected_choice:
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
            sess["system_prompt"] = _build_system_prompt(scenario, sess["user_profile"], next_state)
            # 히스토리의 첫 번째 메시지(시스템 메시지) 업데이트
            if sess["history"] and sess["history"][0].get("role") == "system":
                sess["history"][0]["content"] = sess["system_prompt"]
        
        # 종료 상태 처리
        if next_state == "EXIT":
            report = scenario.get("scoring", {}).get("defaults", {}).get("success")
            sess["ended"] = True
            sess["current_state"] = next_state
            sess["report"] = report
            save_session(req.session_id, sess)
            return {
                "content": "",
                "event": "END_SIMULATION",
                "report": report,
                "user_reaction": user_reaction,
                "current_state": current_state,
                "next_state": next_state
            }
        elif next_state == "TRAPPED":
            report = scenario.get("scoring", {}).get("defaults", {}).get("trapped")
            sess["ended"] = True
            sess["current_state"] = next_state
            sess["report"] = report
            save_session(req.session_id, sess)
            return {
                "content": "",
                "event": "END_SIMULATION",
                "report": report,
                "user_reaction": user_reaction,
                "current_state": current_state,
                "next_state": next_state
            }
        
        # 정상 상태 전이: current_state 업데이트 반영 후 LLM 호출로 진행
        current_state = sess.get("current_state", current_state)
        save_session(req.session_id, sess)
    else:
        # 일반 사용자 메시지
        sess["history"].append({"role": "user", "content": req.user_text})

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
        # 이 턴은 LLM을 호출하지 않고, 체크포인트의 고정 멘트를 사용
        line = choose_required_line(pending_cp)
        
        # {name} 플레이스홀더 치환
        user_name = sess["user_profile"].get("name", "고객")
        line = line.replace("{name}", user_name)

        # phase 및 완료 체크포인트 업데이트
        new_phase = pending_cp.get("phase", current_phase)
        completed_checkpoints.append(pending_cp["id"])
        sess["current_phase"] = new_phase
        sess["completed_checkpoints"] = completed_checkpoints

        # history에 assistant 응답 추가 (metadata로 checkpoint 정보 포함)
        assistant_msg = {
            "role": "assistant",
            "content": line,
            "metadata": {
                "checkpoint_id": pending_cp["id"],
                "phase": new_phase,
                "next_state": current_state,
            },
        }
        sess["history"].append(assistant_msg)
        save_session(req.session_id, sess)

        # 프론트에서 채팅창을 비활성화하고 선택지 모달을 띄울 수 있도록
        # checkpoint 정보와 input_locked 플래그를 같이 내려준다.
        return {
            "content": line,
            "event": None,
            "report": None,
            "current_state": current_state,
            "next_state": current_state,
            "checkpoint": {
                "id": pending_cp["id"],
                "phase": new_phase,
                "choices": pending_cp.get("choices", []),
            },
            "input_locked": True
        }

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

    # # 부적절한 응답 검증
    # bad_examples = load_bad_examples(sess["scenario_id"])
    # if bad_examples and reply_text:
    #     validation_result = check_inappropriate_response(reply_text, bad_examples)
    #     if validation_result.get("is_inappropriate"):
    #         # 부적절한 응답이 감지되면 폴백 응답 사용
    #         matched_example = validation_result.get("matched_example", {})
    #         reason = matched_example.get("reason", "부적절한 응답 패턴 감지")
    #         # 로그 출력 (나중에 모니터링에 활용 가능)
    #         print(f"[WARNING] 부적절한 응답 감지: {reply_text[:50]}... 이유: {reason}")
    #         # 폴백 응답으로 대체
    #         reply_text = rule_based_reply(
    #             scenario,
    #             sess["user_profile"].get("name", "고객"),
    #             sess["history"],
    #         )

    # 모델이 JSON 문자열 형태로 반환하는 경우 파싱하여 content/event/response를 반영
    parsed_response = None
    # 디버깅: 원본 응답 로그
    try:
        raw_preview = reply_text if isinstance(reply_text, str) else str(reply_text)
        print(f"[DEBUG][LLM RAW] {raw_preview[:300]}")
        print(f"[DEBUG][LLM RAW FULL] {raw_preview}")
    except Exception:
        pass
    if isinstance(reply_text, str) and reply_text.strip().startswith("{"):
        try:
            parsed_response = json.loads(reply_text)
            print("[DEBUG] LLM returned JSON (direct parse)")
        except Exception:
            # JSON이 아닌 경우 또는 파싱 실패 시, 중괄호를 찾아서 JSON 추출 시도
            try:
                # 중괄호로 시작하는 부분 찾기
                start_idx = reply_text.find("{")
                if start_idx != -1:
                    # 중괄호 매칭하여 JSON 추출
                    brace_count = 0
                    end_idx = start_idx
                    for i in range(start_idx, len(reply_text)):
                        if reply_text[i] == "{":
                            brace_count += 1
                        elif reply_text[i] == "}":
                            brace_count -= 1
                            if brace_count == 0:
                                end_idx = i + 1
                                break
                    if end_idx > start_idx:
                        json_str = reply_text[start_idx:end_idx]
                        parsed_response = json.loads(json_str)
                        print("[DEBUG] LLM returned JSON (braces extracted)")
            except Exception:
                # 파싱 실패 시 원문 문자열 사용
                pass
    else:
        print("[DEBUG] LLM returned TEXT (non-JSON)")
    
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
            save_session(req.session_id, sess)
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
        _validate_and_log_state_transition(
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
            sess["system_prompt"] = _build_system_prompt(scenario, sess["user_profile"], next_state)
            # 히스토리의 첫 번째 메시지(시스템 메시지) 업데이트
            if sess["history"] and sess["history"][0].get("role") == "system":
                sess["history"][0]["content"] = sess["system_prompt"]
        
        # 종료 상태 처리 (EXIT, TRAPPED)
        if next_state == "EXIT":
            report = scenario.get("scoring", {}).get("defaults", {}).get("success")
            sess["ended"] = True
            sess["current_state"] = next_state
            sess["report"] = report
            save_session(req.session_id, sess)
            return {
                "content": content,
                "event": "END_SIMULATION",
                "report": report,
                "user_reaction": user_reaction,
                "current_state": response_current_state,
                "next_state": next_state
            }
        elif next_state == "TRAPPED":
            report = scenario.get("scoring", {}).get("defaults", {}).get("trapped")
            sess["ended"] = True
            sess["current_state"] = next_state
            sess["report"] = report
            save_session(req.session_id, sess)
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

    # 종료 문구 감지
    lower_in = req.user_text.lower()
    exit_phrases = scenario.get("end_triggers", {}).get("explicit_exit_phrases", [])
    if any(p.lower() in lower_in for p in exit_phrases):
        report = scenario.get("scoring", {}).get("defaults", {}).get("success")
        sess["ended"] = True
        sess["report"] = report
        return {
            "content": "",
            "event": "END_SIMULATION",
            "report": report,
            "user_reaction": "user_explicit_exit",
            "current_state": current_state,
            "next_state": "EXIT"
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
        # (LLM이 JSON 형식을 따르지 않았지만, 최소한 상태 정보는 보존)
        assistant_msg["metadata"] = {"next_state": current_state}
    
    sess["history"].append(assistant_msg)
    # 변경된 세션 저장
    save_session(req.session_id, sess)

    # 반환값에 메타데이터 포함
    return {
        "content": reply_text,
        **response_metadata
    }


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
