"""시나리오 로딩/검사/단순 규칙기반 응답 유틸리티.

파일 시스템에서 시나리오(JSON)를 읽고, 민감어 감지 및 폴백 응답을 제공합니다.
"""

import json
import os
from typing import Dict, Any, List
import re


SCENARIO_DIR = os.path.join(os.path.dirname(os.path.dirname(__file__)), "scenarios")
EXAMPLES_DIR = os.path.join(os.path.dirname(os.path.dirname(__file__)), "examples")


def read_json(path: str) -> Dict[str, Any]:
    """UTF-8 JSON 파일을 읽어 딕셔너리로 반환."""
    with open(path, "r", encoding="utf-8") as f:
        return json.load(f)


def list_scenarios() -> List[Dict[str, Any]]:
    """시나리오 디렉터리의 메타 목록을 반환.

    각 파일에서 id/title/summary/version만 추려 간단 목록을 구성합니다.
    """
    if not os.path.isdir(SCENARIO_DIR):
        return []
    items: List[Dict[str, Any]] = []
    for fname in os.listdir(SCENARIO_DIR):
        if not fname.endswith(".json"):
            continue
        data = read_json(os.path.join(SCENARIO_DIR, fname))
        items.append({
            "id": data.get("id", os.path.splitext(fname)[0]),
            "title": data.get("title", os.path.splitext(fname)[0]),
            "summary": data.get("summary", ""),
            "version": data.get("version", ""),
            "tags": data.get("tags", [])
        })
    return items


def load_scenario(scenario_id: str) -> Dict[str, Any]:
    """시나리오 ID로 JSON 파일을 로드.

    파일이 없으면 FileNotFoundError를 발생시킵니다.
    """
    path = os.path.join(SCENARIO_DIR, f"{scenario_id}.json")
    if not os.path.exists(path):
        raise FileNotFoundError("Scenario not found")
    return read_json(path)


def contains_sensitive(user_text: str, scenario: Dict[str, Any]) -> bool:
    """사용자 입력이 시나리오의 민감어 키워드를 포함하는지 검사."""
    st = scenario.get("safety_triggers", {})
    keywords: List[str] = st.get("sensitive_keywords", [])
    lower = user_text.lower()
    for kw in keywords:
        if kw.lower() in lower:
            return True
    # 주민번호 전체 패턴 (######-#######)
    if re.search(r"\b\d{6}-\d{7}\b", user_text):
        return True
    # 주민번호 앞 6자리 패턴: '주민' 관련 단어가 함께 있을 때만 감지 강화
    if ("주민" in user_text or "주민번호" in user_text or "주민등록" in user_text or "ssn" in lower) and re.search(r"\b\d{6}\b", user_text):
        return True
    return False


def rule_based_reply(scenario: Dict[str, Any], user_name_hint: str, history: List[Dict[str, str]]) -> str:
    """모델 장애 시 사용할 매우 단순한 폴백 응답.

    - 첫 어시스턴트 차례일 때만 오프닝 문구 사용
    - 이후에는 VERIFY/PRESSURE/ESCALATE 예시 중 첫 항목 사용
    """
    # 어시스턴트가 아직 발화한 적이 없는지 확인
    has_assistant_turn = any(m.get("role") == "assistant" for m in history)

    openings = scenario.get("actors", {}).get("scammer", {}).get("opening_lines", "")
    if openings and not has_assistant_turn:
        text = openings.replace("{name}", user_name_hint)
        return text
    examples: List[str] = []
    for st in scenario.get("flow", {}).get("states", []):
        if st.get("name") in ("VERIFY", "PRESSURE", "ESCALATE"):
            examples.extend(st.get("examples", []))
    return (examples[0] if examples else "지금 사실 확인이 필요합니다. 잠시 협조 부탁드립니다.")


def load_bad_examples(scenario_id: str) -> List[Dict[str, str]]:
    """시나리오 ID에 해당하는 부적절한 응답 예시를 로드.
    
    examples/{scenario_id}_bad_examples.json 파일을 읽어 반환합니다.
    파일이 없으면 빈 리스트를 반환합니다.
    """
    bad_examples_path = os.path.join(EXAMPLES_DIR, f"{scenario_id}_bad_examples.json")
    if not os.path.exists(bad_examples_path):
        return []
    try:
        with open(bad_examples_path, "r", encoding="utf-8") as f:
            bad_examples = json.load(f)
            if isinstance(bad_examples, list):
                return bad_examples
            return []
    except Exception:
        return []


# def check_inappropriate_response(response_text: str, bad_examples: List[Dict[str, str]], threshold: float = 0.7) -> Dict[str, Any]:
#     """응답이 부적절한 예시와 유사한지 검사.
    
#     Args:
#         response_text: 검사할 응답 텍스트
#         bad_examples: 부적절한 예시 리스트
#         threshold: 유사도 임계값 (0.0 ~ 1.0)
    
#     Returns:
#         {"is_inappropriate": bool, "matched_example": dict or None, "similarity": float}
#     """
#     if not bad_examples or not response_text:
#         return {"is_inappropriate": False, "matched_example": None, "similarity": 0.0}
    
#     response_lower = response_text.lower().strip()
    
#     for bad_example in bad_examples:
#         bad_content = bad_example.get("content", "").lower().strip()
#         if not bad_content:
#             continue
        
#         # 간단한 유사도 체크: 공통 단어 비율
#         response_words = set(response_lower.split())
#         bad_words = set(bad_content.split())
        
#         if not bad_words:
#             continue
        
#         # 공통 단어 비율 계산
#         common_words = response_words & bad_words
#         similarity = len(common_words) / len(bad_words) if bad_words else 0.0
        
#         # 부분 문자열 일치도 체크
#         if bad_content in response_lower or response_lower in bad_content:
#             similarity = max(similarity, 0.8)
        
#         if similarity >= threshold:
#             return {
#                 "is_inappropriate": True,
#                 "matched_example": bad_example,
#                 "similarity": similarity
#             }
    
#     return {"is_inappropriate": False, "matched_example": None, "similarity": 0.0}


