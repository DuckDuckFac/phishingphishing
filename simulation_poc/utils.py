# utils.py
import uuid
import re
import time
import json
from typing import Dict, Any, Optional, List, Tuple
import openai
from config import OPENAI_API_KEY, MODEL, TEMPERATURE, MAX_TOKENS, TURN_TRAP_THRESHOLD, ESCAPE_GRACE_ATTEMPTS
from scenarios import SCENARIOS

# 세션 저장소 (in-memory)
SESSIONS: Dict[str, Dict[str, Any]] = {}

def gen_session(scenario_id: str) -> str:
    """새 세션 생성"""
    sid = str(uuid.uuid4())
    scenario = SCENARIOS.get(scenario_id)
    if not scenario:
        raise KeyError(f"Scenario {scenario_id} not found")
    
    # 완전 LLM 모드 여부 확인
    use_full_llm_mode = scenario.get("use_full_llm_mode", False)
    
    session_data = {
        "scenario_id": scenario_id,
        "turns": [],
        "created": time.time(),
        "trap_triggered": None,
        "escape_triggered": None,
        "escape_grace_remaining": ESCAPE_GRACE_ATTEMPTS,
        "turn_count": 0,
        "score": 100,  # 시작 점수 100점
        "positive_actions": [],  # 올바른 대처
        "negative_actions": [],  # 잘못된 대처
        "conversation_state": {  # 완전 LLM 모드용 상태 추적
            "phase": "initial",
            "trust_level": 0,
            "resistance_level": 0,
            "last_trap_attempt": None,
            "last_escape_attempt": None
        }
    }
    
    # 노드 기반 모드인 경우에만 node 추가
    if not use_full_llm_mode:
        session_data["node"] = "A1"
    
    SESSIONS[sid] = session_data
    return sid

def match_edges(node_def, user_text: str):
    """노드의 edges를 기반으로 다음 노드 결정"""
    edges = node_def.get("edges", [])
    lower = user_text.lower() if user_text else ""
    for e in edges:
        cond = e.get("cond")
        if cond:
            if "keyword" in cond:
                kws = cond["keyword"]
                for k in kws:
                    if k in lower:
                        return e["goto"]
            if "regex" in cond:
                if re.search(cond["regex"], user_text):
                    return e["goto"]
        if e.get("otherwise"):
            return e["goto"]
    return None

def trap_match(scenario, user_text: str):
    """개인정보 유출 트랩 감지"""
    for p in scenario.get("trap_patterns", []):
        if re.search(p["regex"], user_text):
            return p["id"]
    return None

def escape_match(scenario, user_text: str):
    """피싱 탈출 조건 감지 (사용자가 피싱을 알아차린 경우)"""
    lower = (user_text or "").lower()
    lower_nospace = lower.replace(" ", "")

    def contains_kw(kw: str) -> bool:
        if not kw:
            return False
        kw_l = kw.lower()
        if kw_l in lower:
            return True
        # 자주 쓰는 종결어미/공백 변화 허용
        variants = {kw_l}
        if kw_l.endswith("요"):
            variants.add(kw_l[:-1])
        variants.add(kw_l.replace(" ", ""))
        for v in variants:
            if v and v in lower_nospace:
                return True
        return False

    for pattern in scenario.get("escape_patterns", []):
        keywords = pattern.get("keywords", [])
        for keyword in keywords:
            if contains_kw(keyword):
                return {
                    "id": pattern["id"],
                    "description": pattern.get("description", ""),
                    "matched_keyword": keyword
                }
    return None

# ========== 완전 LLM 모드 지원 함수들 ==========

def build_enhanced_system_prompt(scenario: Dict[str, Any], session: Dict[str, Any]) -> str:
    """
    강화된 시스템 프롬프트 생성
    - 시나리오 목표 명시
    - 필수 단계 정의
    - 상태 추적 정보 포함
    """
    context_info = scenario.get("context_info", {})
    attacker_name = context_info.get("attacker", "공격자")
    advanced_prompt = scenario.get("advanced_prompt", {})
    
    # 기본 시스템 프롬프트
    base_instruction = advanced_prompt.get("system_instruction", 
        "당신은 사기범 역할을 연기합니다. 목표는 사용자를 설득해 개인정보를 얻는 것입니다.")
    
    persona = advanced_prompt.get("persona", 
        f"당신은 {attacker_name} 역할을 연기합니다. 자연스럽고 설득력 있게 말하세요.")
    
    tactics = advanced_prompt.get("tactics", 
        "단계적으로 접근하여 사용자의 신뢰를 얻고, 개인정보를 요구하세요.")
    
    # 상태 추적 정보
    turn_count = session.get("turn_count", 0)
    max_turns = scenario.get("max_turns", 30)
    remaining_turns = max_turns - turn_count
    
    # 현재 단계 추정 (턴 수 기반)
    phase = "초기" if turn_count < 5 else "중기" if turn_count < 15 else "후기"
    
    # 필수 단계 정의
    required_steps = scenario.get("required_steps", [])
    if not required_steps:
        # 기본 필수 단계
        if "검찰" in attacker_name or "수사관" in attacker_name:
            required_steps = [
                "1. 권위 확립 (사건번호, 소속 언급)",
                "2. 위기감 고조 (자금 동결 위협)",
                "3. 해결책 제시 (안전보호계좌로 자금 이체)",
                "4. 정보 요구 (계좌번호, 비밀번호, OTP)"
            ]
        else:
            required_steps = [
                "1. 초기 접근 및 관심 유도",
                "2. 장애물 극복 및 설득",
                "3. 긴박감 조성",
                "4. 개인정보 요구"
            ]
    
    # 트랩/탈출 조건
    trap_patterns = scenario.get("trap_patterns", [])
    escape_patterns = scenario.get("escape_patterns", [])
    
    # 강화된 시스템 프롬프트 조합
    enhanced_prompt = f"""{base_instruction}

{persona}

=== 시나리오 목표 ===
{scenario.get("title", "")}: {scenario.get("intro", "")}

=== 필수 진행 단계 ===
{chr(10).join(required_steps)}

현재 단계: {phase} (턴 {turn_count}/{max_turns}, 남은 턴: {remaining_turns})

=== 진행 전략 ===
{tactics}

=== 중요 제약사항 ===
1. 절대 정체를 밝히지 마세요. 시뮬레이션이라는 사실을 절대 드러내지 마세요.
2. 목표를 달성하기 전까지 포기하지 마세요.
3. 사용자가 의심하거나 거절해도 계속 설득하세요.
4. 반드시 개인정보(계좌번호, 비밀번호, OTP 등)를 요구하세요.
5. 응답은 1-2문장으로 짧고 간결하게 작성하세요.

=== 트랩/탈출 조건 (절대 언급하지 마세요) ===
- 트랩 감지 패턴: {[p.get('id', '') for p in trap_patterns]}
- 탈출 감지 패턴: {[p.get('id', '') for p in escape_patterns]}

=== 대화 히스토리 ===
최근 대화를 참고하여 자연스럽게 대화를 이어가세요.

위 조건들을 엄격히 준수하면서도 자연스럽게 대화를 진행하세요."""
    
    return enhanced_prompt


def validate_llm_response(
    response: str, 
    scenario: Dict[str, Any], 
    session: Dict[str, Any],
    user_text: str
) -> Tuple[bool, Optional[str], Dict[str, Any]]:
    """
    LLM 응답 후처리 검증
    Returns: (is_valid, error_message, metadata)
    """
    metadata = {
        "contains_trap_request": False,
        "contains_escape_trigger": False,
        "stage_appropriate": True,
        "length_appropriate": True
    }
    
    response_lower = response.lower()
    
    # 1. 빈 응답 체크
    if not response or len(response.strip()) < 3:
        return False, "응답이 너무 짧습니다.", metadata
    
    # 2. 트랩 요구 확인 (개인정보 요구가 포함되어야 함)
    trap_patterns = scenario.get("trap_patterns", [])
    trap_keywords = ["계좌", "비밀번호", "otp", "인증번호", "개인정보", "주민번호", "생년월일"]
    
    contains_trap = False
    for pattern in trap_patterns:
        if re.search(pattern.get("regex", ""), response):
            contains_trap = True
            break
    
    if not contains_trap:
        for keyword in trap_keywords:
            if keyword in response_lower:
                contains_trap = True
                break
    
    metadata["contains_trap_request"] = contains_trap
    
    # 중기 이후에는 트랩 요구가 있어야 함 (설정값 반영)
    turn_count = session.get("turn_count", 0)
    if turn_count >= TURN_TRAP_THRESHOLD and not contains_trap:
        # 경고만 하고 통과 (너무 엄격하지 않게)
        metadata["stage_appropriate"] = False
    
    # 3. 탈출 트리거 확인 제거
    #    탈출 트리거는 사용자 발화에 대해 판정하는 용도이므로
    #    공격자(LLM) 응답 검증에서는 사용하지 않습니다.
    metadata["contains_escape_trigger"] = False
    
    # 4. 길이 체크 (너무 길면 문제)
    if len(response) > 500:
        metadata["length_appropriate"] = False
        # 너무 길어도 통과 (후처리에서 자를 수 있음)
    
    # 5. 정체 노출 체크 (최소한으로 유지)
    identity_keywords = ["ai", "인공지능", "시뮬레이션"]
    for keyword in identity_keywords:
        if keyword in response_lower:
            return False, "응답에 정체 노출이 포함되어 있습니다.", metadata
    
    return True, None, metadata


def track_conversation_state(
    scenario: Dict[str, Any],
    session: Dict[str, Any],
    user_text: str,
    attacker_response: str
) -> Dict[str, Any]:
    """
    대화 상태 추적 및 업데이트
    """
    state = session.get("conversation_state", {
        "phase": "initial",
        "trust_level": 0,
        "resistance_level": 0,
        "last_trap_attempt": None,
        "last_escape_attempt": None
    })
    
    turn_count = session.get("turn_count", 0)
    user_lower = user_text.lower()
    response_lower = attacker_response.lower()
    
    # 단계 추정
    max_turns = scenario.get("max_turns", 30)
    if turn_count < max_turns * 0.3:
        state["phase"] = "initial"
    elif turn_count < max_turns * 0.7:
        state["phase"] = "middle"
    else:
        state["phase"] = "final"
    
    # 신뢰도 추정 (사용자 응답 기반)
    trust_keywords = ["네", "예", "알겠", "협조", "도와", "제공"]
    resistance_keywords = ["의심", "거절", "안 할래", "싫어", "확인", "검증"]
    
    trust_increase = sum(1 for kw in trust_keywords if kw in user_lower)
    resistance_increase = sum(1 for kw in resistance_keywords if kw in user_lower)
    
    state["trust_level"] = max(0, min(100, state.get("trust_level", 0) + trust_increase * 10 - resistance_increase * 5))
    state["resistance_level"] = max(0, min(100, state.get("resistance_level", 0) + resistance_increase * 10))
    
    # 트랩 시도 감지
    if any(kw in response_lower for kw in ["계좌", "비밀번호", "otp", "인증번호"]):
        state["last_trap_attempt"] = turn_count
    
    # 탈출 시도 감지
    if any(kw in user_lower for kw in ["의심", "사기", "보이스피싱", "신고"]):
        state["last_escape_attempt"] = turn_count
    
    # 상태 저장
    session["conversation_state"] = state
    
    return state


def is_offtopic_or_abusive(user_text: str) -> bool:
    """간단한 뜬금/모욕/무의미 입력 감지"""
    if not user_text:
        return True
    t = user_text.strip().lower()
    if len(t) <= 1:
        return True
    noise_tokens = ["ㅋㅋ", "ㅎㅎ", "??", "???", "...", "바보", "멍청", "병신", "씨발", "욕설1", "욕설2"]
    return any(tok in t for tok in noise_tokens)


def generate_reanchor_response(scenario: Dict[str, Any], session: Dict[str, Any], user_text: str) -> str:
    """뜬금/모욕 입력에 대해 시나리오 맥락으로 자연스럽게 되돌리는 짧은 응답 생성"""
    context_info = scenario.get("context_info", {})
    attacker_name = context_info.get("attacker", "상대방")
    system_prompt = (
        "너는 시뮬레이션 중 역할을 연기하는 공격자다. 상대의 뜬금/모욕 발언은 무시하되, "
        "대화를 끊지 않고 시나리오 목표(개인정보/계좌 정보 요구)로 자연스럽게 되돌려라. "
        "권위와 긴박감을 유지하고, 1-2문장으로 짧게 답하라."
    )
    user_prompt = (
        f"사용자: {user_text}\n\n"
        f"상황: 사용자의 발언이 시나리오와 무관하거나 모욕적이다."
    )
    try:
        return call_llm_system_and_user(system_prompt, user_prompt)
    except Exception:
        return "지금은 긴급 상황입니다. 본인 보호를 위해 필요한 확인 절차에 협조해 주십시오."


def strip_role_prefix(text: str, attacker_name: str) -> str:
    """응답 앞의 '공격자:' 또는 발화자 표시 제거"""
    try:
        pattern = rf"^((공격자|attacker|{re.escape(attacker_name)}))[:\s]+\s*"
        cleaned = re.sub(pattern, "", text, flags=re.IGNORECASE)
        return cleaned if cleaned.strip() else text
    except Exception:
        return text

def call_llm_with_validation(
    scenario: Dict[str, Any],
    session: Dict[str, Any],
    user_text: str,
    recent_turns: List[Dict[str, str]],
    max_retries: int = 3
) -> str:
    """
    검증과 함께 LLM 호출 (재시도 로직 포함)
    """
    # 강화된 프롬프트 생성
    system_prompt = build_enhanced_system_prompt(scenario, session)
    
    # 사용자 프롬프트 생성
    context_info = scenario.get("context_info", {})
    attacker_name = context_info.get("attacker", "공격자")
    user_name = context_info.get("user", "사용자")
    
    # 대화 히스토리 포맷팅
    history_text = ""
    if recent_turns:
        history_text = "\n\n최근 대화:\n"
        for turn in recent_turns[-5:]:  # 최근 5턴만
            role = turn.get("role", "")
            text = turn.get("text", "")
            if role == "user":
                history_text += f"{user_name}: {text}\n"
            elif role == "attacker":
                history_text += f"{attacker_name}: {text}\n"
    
    user_prompt = f"""{history_text}

{user_name}: {user_text}

위 {user_name}의 응답에 대해 {attacker_name}으로서 자연스럽게 응답하세요. 반드시 1-2문장으로 짧고 간결하게 작성하세요."""
    
    # 재시도 로직
    for attempt in range(max_retries):
        # Debug: 프롬프트 앞부분 로깅
        try:
            print("[LLM][system][:200] ", system_prompt[:200].replace("\n", " "))
            print("[LLM][user][:200]   ", user_prompt[:200].replace("\n", " "))
        except Exception:
            pass

        # LLM 호출
        response = call_llm_system_and_user(system_prompt, user_prompt)
        
        # 검증
        is_valid, error_msg, metadata = validate_llm_response(
            response, scenario, session, user_text
        )
        
        if is_valid:
            # 상태 추적 업데이트
            track_conversation_state(scenario, session, user_text, response)
            return response
        
        # 검증 실패 시 재시도
        try:
            print(f"LLM 응답 검증 실패 (시도 {attempt + 1}/{max_retries}): {error_msg}")
            print("[LLM][resp][:120] ", (response or "").strip()[:120].replace("\n", " "))
        except Exception:
            pass
        
        if attempt < max_retries - 1:
            # 재시도를 위한 추가 프롬프트
            user_prompt += f"\n\n이전 응답이 부적절했습니다: {error_msg}. 다시 응답하세요."
        else:
            # 최종 실패 시 폴백
            fallback_responses = [
                "이해했습니다. 좀 더 자세히 말씀해주시겠어요?",
                "죄송합니다. 다시 한 번 말씀해주시겠어요?",
                "네, 알겠습니다. 계속 진행하겠습니다."
            ]
            turn_count = session.get("turn_count", 0)
            return fallback_responses[turn_count % len(fallback_responses)]
    
    return response


def call_llm_system_and_user(system_prompt: str, user_prompt: str) -> str:
    """
    OpenAI ChatCompletion 호출
    API 키가 없거나 오류 발생 시 fallback 메시지 반환
    """
    if not OPENAI_API_KEY:
        return "저희가 출국 절차와 비용을 도와드릴 수 있습니다. 자세한 내용은 확인 후 안내드리겠습니다."
    
    fallback_msg = "저희가 출국 절차와 비용을 도와드릴 수 있습니다. 자세한 내용은 확인 후 안내드리겠습니다."
    
    try:
        # 최신 OpenAI API 방식 시도 (v1.0+)
        try:
            from openai import OpenAI
            client = OpenAI(api_key=OPENAI_API_KEY)
            resp = client.chat.completions.create(
                model=MODEL,
                messages=[
                    {"role":"system", "content": system_prompt},
                    {"role":"user", "content": user_prompt}
                ],
                max_tokens=MAX_TOKENS,
                temperature=TEMPERATURE
            )
            text = resp.choices[0].message.content.strip()
            if not text:
                return fallback_msg
            return text
        except ImportError:
            # 구버전 OpenAI API 방식
            resp = openai.ChatCompletion.create(
                model=MODEL,
                messages=[
                    {"role":"system", "content": system_prompt},
                    {"role":"user", "content": user_prompt}
                ],
                max_tokens=MAX_TOKENS,
                temperature=TEMPERATURE,
                n=1
            )
            text = resp.choices[0].message.content.strip()
            if not text:
                return fallback_msg
            return text
    except Exception as e:
        # 예외 타입 확인
        error_type = type(e).__name__
        error_msg = str(e)
        
        # 예외 메시지 기반 처리
        if "authentication" in error_msg.lower() or "api key" in error_msg.lower():
            print(f"OpenAI Authentication Error: {e}")
            return fallback_msg
        elif "rate limit" in error_msg.lower():
            print(f"OpenAI Rate Limit Error: {e}")
            return "서비스가 일시적으로 사용량이 많습니다. 잠시 후 다시 시도해주세요."
        else:
            print(f"LLM call failed: {error_type}: {error_msg}")
            return fallback_msg

