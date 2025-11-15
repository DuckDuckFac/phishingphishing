# """시뮬레이션 비즈니스 로직 서비스 모듈.

# 메시지 처리, 민감어 감지, 종료 트리거, LLM 응답 처리 등을 담당합니다.
# """

# from typing import Dict, Any, Optional, Tuple
# from services.gms import get_client, chat_completion
# from services.scenario import rule_based_reply
# from services.checkpoints import find_pending_checkpoint, trigger_checkpoint
# from services.response_parser import parse_llm_response
# from services.state_machine import (
#     validate_and_log_transition,
#     is_terminal_state,
#     get_report_for_terminal_state,
# )
# from services.prompt_builder import build_system_prompt, build_metadata_extraction_prompt
# from constants.states import SimulationState


# def handle_exit_trigger(
#     user_text: str,
#     scenario: Dict[str, Any],
#     current_state: str
# ) -> Optional[Dict[str, Any]]:
#     """종료 문구 감지 및 처리.
    
#     Args:
#         user_text: 사용자 입력 텍스트
#         scenario: 시나리오 딕셔너리
#         current_state: 현재 상태
        
#     Returns:
#         종료 문구가 감지되면 종료 응답 딕셔너리, 아니면 None
#     """
#     lower_in = user_text.lower()
#     exit_phrases = scenario.get("end_triggers", {}).get("explicit_exit_phrases", [])
#     if any(p.lower() in lower_in for p in exit_phrases):
#         report = scenario.get("scoring", {}).get("defaults", {}).get("success")
#         return {
#             "content": "...",
#             "event": "END_SIMULATION",
#             "report": report,
#             "user_reaction": "user_explicit_exit",
#             "current_state": current_state,
#             "next_state": SimulationState.EXIT
#         }
#     return None


# def extract_full_structure(
#     sess: Dict[str, Any],
#     scenario: Dict[str, Any],
#     assistant_content: str,
#     current_state: str
# ) -> Optional[Dict[str, Any]]:
#     """전체 구조화 (2단계 파이프라인).
    
#     별도의 LLM 호출을 통해 대화 내용을 전체 JSON 구조로 변환합니다.
    
#     Args:
#         sess: 세션 딕셔너리
#         scenario: 시나리오 딕셔너리
#         assistant_content: AI가 생성한 대화 내용 (순수 텍스트)
#         current_state: 현재 상태
        
#     Returns:
#         구조화된 응답 딕셔너리 (실패 시 None)
#         - content: 대화 내용
#         - user_reaction: 사용자 반응 타입
#         - current_state: 현재 상태
#         - next_state: 다음 상태
#         - event: 종료 이벤트 (선택적)
#         - report: 리포트 (종료 이벤트인 경우)
#     """
#     # 최근 대화 메시지 가져오기 (최근 5턴)
#     recent_messages = sess.get("history", [])[-5:]
    
#     # 구조화 전용 프롬프트 생성
#     structure_prompt = build_metadata_extraction_prompt(
#         scenario=scenario,
#         current_state=current_state,
#         recent_messages=recent_messages,
#         assistant_content=assistant_content
#     )
    
#     # LLM 호출
#     client = get_client()
#     if client is None:
#         print("[WARNING] LLM 클라이언트를 사용할 수 없어 구조화 실패")
#         return None
    
#     try:
#         messages = [{"role": "user", "content": structure_prompt}]
#         structure_response = chat_completion(client, messages)
        
#         if structure_response is None:
#             print("[WARNING] 구조화 LLM 호출 실패")
#             return None
        
#         # JSON 파싱
#         parsed_structure, is_json = parse_llm_response(structure_response)
        
#         if parsed_structure and isinstance(parsed_structure, dict):
#             # 필수 필드 검증
#             content = parsed_structure.get("content", assistant_content)  # 기본값으로 원본 사용
#             user_reaction = parsed_structure.get("user_reaction")
#             next_state = parsed_structure.get("next_state", current_state)
            
#             # user_reaction 유효성 검증
#             valid_reactions = [
#                 "user_cooperative",
#                 "user_doubt",
#                 "user_explicit_exit",
#                 "user_cooperative_persistent",
#                 "user_doubt_persistent"
#             ]
            
#             if user_reaction not in valid_reactions:
#                 print(f"[WARNING] 잘못된 user_reaction 값: {user_reaction}")
#                 user_reaction = None
            
#             # 결과 딕셔너리 구성
#             result = {
#                 "content": content,
#                 "user_reaction": user_reaction,
#                 "current_state": current_state,
#                 "next_state": next_state
#             }
            
#             # 종료 이벤트가 있으면 추가
#             if parsed_structure.get("event") == "END_SIMULATION":
#                 result["event"] = "END_SIMULATION"
#                 result["report"] = parsed_structure.get("report")
            
#             print(f"[STRUCTURE] 구조화 성공: content={content[:50]}..., user_reaction={user_reaction}, next_state={next_state}")
#             return result
#         else:
#             print(f"[WARNING] 구조화 파싱 실패: {structure_response[:200]}")
#             return None
            
#     except Exception as e:
#         print(f"[ERROR] 구조화 중 예외 발생: {e}")
#         return None


# def handle_llm_response(
#     sess: Dict[str, Any],
#     scenario: Dict[str, Any],
#     reply_text: str,
#     current_state: str
# ) -> Dict[str, Any]:
#     """LLM 응답 처리 및 상태 전이 (2단계 파이프라인).
    
#     1단계: 대화 생성 (reply_text는 순수 텍스트)
#     2단계: 구조화 (별도 LLM 호출로 전체 JSON 구조 생성)
    
#     Args:
#         sess: 세션 딕셔너리
#         scenario: 시나리오 딕셔너리
#         reply_text: LLM 응답 텍스트 (순수 텍스트)
#         current_state: 현재 상태
        
#     Returns:
#         처리된 응답 딕셔너리
#     """
#     # 1단계: 대화 생성 LLM의 응답은 순수 텍스트로 간주
#     assistant_content = reply_text.strip()
    
#     # 2단계: 구조화 LLM 호출로 전체 JSON 구조 생성
#     structured_response = extract_full_structure(
#         sess=sess,
#         scenario=scenario,
#         assistant_content=assistant_content,
#         current_state=current_state
#     )
    
#     # 구조화 실패 시 기본값 사용
#     if structured_response is None:
#         print("[WARNING] 구조화 실패, 기본값 사용")
#         structured_response = {
#             "content": assistant_content,
#             "user_reaction": None,
#             "current_state": current_state,
#             "next_state": current_state
#         }
    
#     content = structured_response.get("content", assistant_content)
#     user_reaction = structured_response.get("user_reaction")
#     next_state = structured_response.get("next_state", current_state)
    
#     # END_SIMULATION 이벤트 처리
#     if structured_response.get("event") == "END_SIMULATION":
#         report = structured_response.get("report")
#         sess["ended"] = True
#         sess["current_state"] = next_state
#         sess["report"] = report
#         return {
#             "content": content,
#             "event": "END_SIMULATION",
#             "report": report,
#             "user_reaction": user_reaction,
#             "current_state": current_state,
#             "next_state": next_state
#         }
    
#     # transitions 규칙에 따라 next_state 검증 (경고 로그만 출력, 강제 전이 없음)
#     transitions = scenario.get("flow", {}).get("transitions", [])
#     validate_and_log_transition(
#         current_state, user_reaction, next_state, transitions
#     )
    
#     # 히스토리의 마지막 user 메시지에 user_reaction 메타데이터 추가
#     if user_reaction and sess["history"]:
#         last_user_msg = None
#         for i in range(len(sess["history"]) - 1, -1, -1):
#             if sess["history"][i].get("role") == "user":
#                 last_user_msg = sess["history"][i]
#                 break
#         if last_user_msg:
#             last_user_msg["metadata"] = last_user_msg.get("metadata", {})
#             last_user_msg["metadata"]["user_reaction"] = user_reaction
    
#     # 상태 전이 처리
#     if next_state != current_state:
#         sess["current_state"] = next_state
#         # 시스템 프롬프트 재생성 (현재 상태 반영)
#         sess["system_prompt"] = build_system_prompt(scenario, sess["user_profile"], next_state)
#         # 히스토리의 첫 번째 메시지(시스템 메시지) 업데이트
#         if sess["history"] and sess["history"][0].get("role") == "system":
#             sess["history"][0]["content"] = sess["system_prompt"]
    
#     # 종료 상태 처리 (EXIT, TRAPPED)
#     if is_terminal_state(next_state):
#         report = get_report_for_terminal_state(next_state, scenario)
#         sess["ended"] = True
#         sess["current_state"] = next_state
#         sess["report"] = report
#         return {
#             "content": content,
#             "event": "END_SIMULATION",
#             "report": report,
#             "user_reaction": user_reaction,
#             "current_state": current_state,
#             "next_state": next_state
#         }
    
#     # assistant 응답 history에 추가 (메타데이터 포함)
#     assistant_msg = {"role": "assistant", "content": content}
#     assistant_msg["metadata"] = {"next_state": next_state}
#     sess["history"].append(assistant_msg)
    
#     # 반환값에 메타데이터 포함
#     return {
#         "content": content,
#         "user_reaction": user_reaction,
#         "current_state": current_state,
#         "next_state": next_state
#     }


# def handle_checkpoint_choice_by_label(
#     sess: Dict[str, Any],
#     scenario: Dict[str, Any],
#     user_text: str,
#     current_state: str
# ) -> Optional[Dict[str, Any]]:
#     """체크포인트 선택지 label 매칭 처리 (백업 경로).
    
#     최근 체크포인트의 선택지 label과 user_text가 일치하면 선택지로 처리합니다.
    
#     Args:
#         sess: 세션 딕셔너리
#         scenario: 시나리오 딕셔너리
#         user_text: 사용자 입력 텍스트
#         current_state: 현재 상태
        
#     Returns:
#         선택지가 매칭되면 처리된 응답 딕셔너리, 아니면 None
#     """
#     # 최근 체크포인트 찾기
#     last_checkpoint_id = None
#     last_checkpoint_choices = []
#     for msg in reversed(sess.get("history", [])):
#         if msg.get("role") == "assistant" and msg.get("metadata", {}).get("checkpoint_id"):
#             last_checkpoint_id = msg["metadata"]["checkpoint_id"]
#             # 체크포인트에서 choices 찾기
#             checkpoints = scenario.get("flow", {}).get("checkpoints", [])
#             for cp in checkpoints:
#                 if cp.get("id") == last_checkpoint_id:
#                     last_checkpoint_choices = cp.get("choices", [])
#                     break
#             break
    
#     # 선택지 매칭 확인
#     selected_choice = None
#     if last_checkpoint_id and last_checkpoint_choices:
#         for choice in last_checkpoint_choices:
#             if choice.get("label") == user_text:
#                 selected_choice = choice
#                 break
    
#     if not selected_choice:
#         return None
    
#     # 선택지 처리: user_reaction과 next_state 적용
#     user_reaction = selected_choice.get("user_reaction")
#     next_state = selected_choice.get("next_state", current_state)
#     choice_label = selected_choice.get("label", "")
    
#     # 사용자 메시지를 선택지 라벨로 저장
#     sess["history"].append({"role": "user", "content": choice_label})
    
#     # 상태 전이 처리
#     if next_state != current_state:
#         sess["current_state"] = next_state
#         # 시스템 프롬프트 재생성 (현재 상태 반영)
#         sess["system_prompt"] = build_system_prompt(scenario, sess["user_profile"], next_state)
#         # 히스토리의 첫 번째 메시지(시스템 메시지) 업데이트
#         if sess["history"] and sess["history"][0].get("role") == "system":
#             sess["history"][0]["content"] = sess["system_prompt"]
    
#     # 종료 상태 처리
#     if is_terminal_state(next_state):
#         report = get_report_for_terminal_state(next_state, scenario)
#         sess["ended"] = True
#         sess["current_state"] = next_state
#         sess["report"] = report
#         return {
#             "content": "",
#             "event": "END_SIMULATION",
#             "report": report,
#             "user_reaction": user_reaction,
#             "current_state": current_state,
#             "next_state": next_state
#         }
    
#     # 정상 상태 전이: current_state 업데이트 반영 후 LLM 호출로 진행
#     return None  # None 반환 시 일반 메시지 처리로 진행


# def process_message(
#     sess: Dict[str, Any],
#     scenario: Dict[str, Any],
#     user_text: str
# ) -> Dict[str, Any]:
#     """메시지 처리 메인 로직.
    
#     Args:
#         sess: 세션 딕셔너리
#         scenario: 시나리오 딕셔너리
#         user_text: 사용자 입력 텍스트
        
#     Returns:
#         처리된 응답 딕셔너리
#     """
#     current_state = sess.get("current_state", SimulationState.INIT)
    
#     # 종료 문구 감지
#     exit_result = handle_exit_trigger(user_text, scenario, current_state)
#     if exit_result:
#         sess["ended"] = True
#         sess["report"] = exit_result.get("report")
#         return exit_result
    
#     # 체크포인트 선택지 label 매칭 확인 (백업 경로)
#     choice_result = handle_checkpoint_choice_by_label(sess, scenario, user_text, current_state)
#     if choice_result:
#         return choice_result
    
#     # 체크포인트 우선 처리 (사용자 메시지 추가 전에 확인)
#     # 사용자 메시지 추가 전 턴 수를 기준으로 체크해야 정확한 턴 수 계산이 가능
#     current_phase = sess.get("current_phase", 0)
#     completed_checkpoints = sess.get("completed_checkpoints", [])
#     pending_cp = find_pending_checkpoint(
#         scenario=scenario,
#         current_state=current_state,
#         current_phase=current_phase,
#         completed_checkpoints=completed_checkpoints,
#         sess=sess,
#     )
    
#     if pending_cp is not None:
#         # 체크포인트 발동 처리
#         return trigger_checkpoint(sess, scenario, pending_cp)
    
#     # 일반 사용자 메시지 history에 추가
#     sess["history"].append({"role": "user", "content": user_text})
    
#     # LLM 호출
#     client = get_client()
#     reply_text = None
#     if client is not None:
#         messages = [{"role": m["role"], "content": m["content"]} for m in sess["history"]]
#         reply_text = chat_completion(client, messages)
    
#     if reply_text is None:
#         reply_text = rule_based_reply(
#             scenario,
#             sess["user_profile"].get("name", "고객"),
#             sess["history"],
#         )
    
#     # LLM 응답 처리
#     return handle_llm_response(sess, scenario, reply_text, current_state)

