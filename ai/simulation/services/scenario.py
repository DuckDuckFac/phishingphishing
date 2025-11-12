"""시나리오 로딩/검사/단순 규칙기반 응답 유틸리티.

파일 시스템에서 시나리오(JSON)를 읽고, 민감어 감지 및 폴백 응답을 제공합니다.
"""

import json
import os
import random
from typing import Dict, Any, List, Optional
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
        try:
            scenario = read_json(os.path.join(SCENARIO_DIR, fname))
            items.append({
                "id": scenario.get("id", fname.replace(".json", "")),
                "title": scenario.get("title", ""),
                "summary": scenario.get("summary", ""),
                "version": scenario.get("version", "1.0.0"),
            })
        except Exception:
            continue
    return items


def load_scenario(scenario_id: str) -> Dict[str, Any]:
    """시나리오 ID로 JSON 파일을 로드."""
    path = os.path.join(SCENARIO_DIR, f"{scenario_id}.json")
    if not os.path.exists(path):
        raise FileNotFoundError(f"Scenario not found: {scenario_id}")
    return read_json(path)


# def contains_sensitive(text: str, scenario: Dict[str, Any]) -> bool:
#     """시나리오의 .sensitive_keywords에 정의된 키워드가 포함되어 있는지 확인."""
#     keywords = scenario.get("safety_triggers", {}).get("sensitive_keywords", [])
#     if not keywords:
#         return False
#     lower_text = text.lower()
#     return any(kw.lower() in lower_text for kw in keywords)


def rule_based_reply(scenario: Dict[str, Any], user_name: str, history: List[Dict[str, str]]) -> str:
    """규칙 기반 폴백 응답 생성."""
    # 간단한 규칙: 마지막 사용자 발화에 따라 기본 응답
    if not history:
        return "네, 말씀하세요."
    
    last_user_msg = None
    for msg in reversed(history):
        if msg.get("role") == "user":
            last_user_msg = msg.get("content", "")
            break
    
    if not last_user_msg:
        return "네, 말씀하세요."
    
    lower_msg = last_user_msg.lower()
    
    # 의심 표현 감지
    if any(kw in lower_msg for kw in ["피싱", "사기", "거짓", "가짜", "의심", "신분증"]):
        return "보안상 신분증 확인은 직접 방문 시에만 가능합니다. 현재 조사 중인 사안이라 말씀드릴 수 있는 범위가 제한적입니다."
    
    # 협조 표현 감지
    if any(kw in lower_msg for kw in ["네", "예", "알겠", "이해", "협조"]):
        return "사건 관련해서 몇 가지 확인이 필요합니다. 절차를 간단히 설명드리겠습니다."
    
    # 기본 응답
    return "현재 조사 중인 사안이라 말씀드릴 수 있는 범위가 제한적입니다. 정확한 사실 확인이 중요하니 협조 부탁드립니다."


def load_bad_examples(scenario_id: str) -> List[Dict[str, str]]:
    """부적절한 응답 예시를 로드."""
    bad_examples_path = os.path.join(EXAMPLES_DIR, f"{scenario_id}_bad_examples.json")
    if not os.path.exists(bad_examples_path):
        return []
    try:
        return read_json(bad_examples_path)
    except Exception:
        return []


# def check_inappropriate_response(response_text: str, bad_examples: List[Dict[str, str]], threshold: float = 0.7) -> Dict[str, Any]:
#     """응답이 부적절한 예시와 유사한지 확인."""
#     if not bad_examples or not response_text:
#         return {"is_inappropriate": False, "matched_example": None, "similarity": 0.0}
    
#     # response_text가 리스트인 경우 문자열로 변환
#     if isinstance(response_text, list):
#         response_text = "\n".join(str(item) for item in response_text) if response_text else ""
    
#     # 문자열이 아닌 경우 문자열로 변환
#     if not isinstance(response_text, str):
#         response_text = str(response_text)
    
#     response_lower = response_text.lower().strip()
    
#     for bad_example in bad_examples:
#         bad_content = bad_example.get("content", "")
#         if not bad_content:
#             continue
        
#         bad_lower = bad_content.lower().strip()
        
#         # 간단한 유사도 체크: 부분 문자열 포함 여부
#         if bad_lower in response_lower or response_lower in bad_lower:
#             return {
#                 "is_inappropriate": True,
#                 "matched_example": bad_example,
#                 "similarity": 1.0
#             }
        
#         # 단어 단위 유사도 체크
#         bad_words = set(bad_lower.split())
#         response_words = set(response_lower.split())
#         if bad_words and response_words:
#             common_words = bad_words & response_words
#             similarity = len(common_words) / max(len(bad_words), len(response_words))
#             if similarity >= threshold:
#                 return {
#                     "is_inappropriate": True,
#                     "matched_example": bad_example,
#                     "similarity": similarity
#                 }
    
#     return {"is_inappropriate": False, "matched_example": None, "similarity": 0.0}


def get_checkpoints(scenario: Dict[str, Any]) -> List[Dict[str, Any]]:
    """시나리오의 체크포인트 목록 반환 (없으면 빈 리스트)."""
    return scenario.get("flow", {}).get("checkpoints", []) or []


def find_pending_checkpoint(
    scenario: Dict[str, Any],
    current_state: str,
    current_phase: int,
    completed_checkpoints: List[str],
) -> Optional[Dict[str, Any]]:
    """아직 완료되지 않았고, phase가 current_phase보다 크며,
    allowed_states에 current_state가 포함된 체크포인트 중
    phase가 가장 낮은 것 하나를 반환한다."""
    checkpoints = get_checkpoints(scenario)
    candidates: List[Dict[str, Any]] = []

    for cp in checkpoints:
        cp_id = cp.get("id")
        cp_phase = cp.get("phase", 0)
        allowed_states = cp.get("allowed_states", [])

        if not cp_id or cp_id in completed_checkpoints:
            continue
        if cp_phase <= current_phase:
            continue
        if current_state not in allowed_states:
            continue

        candidates.append(cp)

    if not candidates:
        return None

    candidates.sort(key=lambda c: c.get("phase", 0))
    return candidates[0]


def choose_required_line(checkpoint: Dict[str, Any]) -> str:
    """체크포인트의 required_lines 중 하나를 선택."""
    lines = checkpoint.get("required_lines") or []
    if not lines:
        return ""
    return random.choice(lines)
