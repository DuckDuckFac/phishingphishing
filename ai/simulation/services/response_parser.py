"""LLM 응답 파서 모듈.

LLM이 반환한 텍스트를 JSON으로 파싱하고 구조화합니다.
"""

import json
import re
from typing import Dict, Any, Optional, Tuple


def parse_llm_response(reply_text: str) -> Tuple[Optional[Dict[str, Any]], bool]:
    """LLM 응답을 파싱하여 JSON dict와 파싱 성공 여부 반환.
    
    Args:
        reply_text: LLM이 반환한 원본 텍스트
        
    Returns:
        (parsed_response, is_json) 튜플
        - parsed_response: 파싱된 JSON 딕셔너리 (실패 시 None)
        - is_json: JSON 형식으로 파싱 성공 여부
    """
    if not isinstance(reply_text, str):
        return None, False
    
    # 디버깅: 원본 응답 로그
    try:
        raw_preview = reply_text if isinstance(reply_text, str) else str(reply_text)
        print(f"[DEBUG][LLM RAW] {raw_preview[:300]}")
        print(f"[DEBUG][LLM RAW FULL] {raw_preview}")
    except Exception:
        pass
    
    # 마크다운 코드 블록 제거 (```json ... ``` 또는 ``` ... ```)
    cleaned_text = reply_text.strip()
    # 정규식으로 마크다운 코드 블록 제거
    markdown_pattern = r'```(?:json)?\s*\n?(.*?)\n?```'
    match = re.search(markdown_pattern, cleaned_text, re.DOTALL)
    if match:
        cleaned_text = match.group(1).strip()
    
    # JSON으로 시작하는지 확인 (cleaned_text 사용)
    if not cleaned_text.startswith("{"):
        print("[DEBUG] LLM returned TEXT (non-JSON)")
        return None, False
    
    # 직접 JSON 파싱 시도 (cleaned_text 사용)
    try:
        parsed_response = json.loads(cleaned_text)
        print("[DEBUG] LLM returned JSON (direct parse)")
        return parsed_response, True
    except Exception:
        pass
    
    # JSON이 아닌 경우 또는 파싱 실패 시, 중괄호를 찾아서 JSON 추출 시도 (cleaned_text 사용)
    try:
        # 중괄호로 시작하는 부분 찾기
        start_idx = cleaned_text.find("{")
        if start_idx != -1:
            # 중괄호 매칭하여 JSON 추출
            brace_count = 0
            end_idx = start_idx
            for i in range(start_idx, len(cleaned_text)):
                if cleaned_text[i] == "{":
                    brace_count += 1
                elif cleaned_text[i] == "}":
                    brace_count -= 1
                    if brace_count == 0:
                        end_idx = i + 1
                        break
            if end_idx > start_idx:
                json_str = cleaned_text[start_idx:end_idx]
                parsed_response = json.loads(json_str)
                print("[DEBUG] LLM returned JSON (braces extracted)")
                return parsed_response, True
    except Exception:
        pass
    
    # 파싱 실패
    print("[DEBUG] LLM returned TEXT (non-JSON)")
    return None, False

