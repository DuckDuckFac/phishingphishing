"""GMS/OpenAI 모델 호출 유틸리티.

환경 변수로 설정된 키/엔드포인트를 사용해 선택적으로 모델을 호출합니다.
키가 없거나 에러면 None을 반환해 상위 로직이 폴백하도록 합니다.
"""

from typing import Any, Optional, List, Dict
from config.app_config import GMS_API_KEY, GMS_API_URL, GMS_API_MODEL

try:
    from openai import OpenAI  # type: ignore
    _OPENAI_AVAILABLE = True
except Exception:
    _OPENAI_AVAILABLE = False


def get_client() -> Optional[Any]:  # type: ignore
    """유효한 설정이 있는 경우 OpenAI 호환 클라이언트를 생성."""
    if not _OPENAI_AVAILABLE:
        print("[GMS] openai 패키지를 찾을 수 없습니다. requirements 설치 확인 필요")
        return None
    if not GMS_API_KEY:
        print("[GMS] GMS_API_KEY 미설정: .env 또는 환경변수 확인 필요")
        return None
    if not GMS_API_MODEL:
        print("[GMS] GMS_API_MODEL 미설정: 모델명 설정 필요 (예: gpt-4o-mini)")
        return None
    client = OpenAI(api_key=GMS_API_KEY, base_url=GMS_API_URL or None)  # type: ignore
    print(f"[GMS] 클라이언트 생성 성공: base_url={GMS_API_URL or 'default'}, model={GMS_API_MODEL}")
    return client


def messages_to_string(messages: List[Dict[str, str]]) -> str:
    """messages 리스트를 전체 대화 맥락이 포함된 문자열로 변환.
    
    system 메시지는 제외하고, user와 assistant 메시지를 대화 형식으로 변환합니다.
    """
    if not messages:
        return ""
    
    dialogue_parts = []
    for msg in messages:
        role = msg.get("role", "")
        content = msg.get("content", "").strip()
        
        # system 메시지는 제외 (프롬프트에 이미 포함되어 있음)
        if role == "system":
            continue
        
        # user와 assistant 메시지만 포함
        if role == "user":
            dialogue_parts.append(f"사용자: {content}")
        elif role == "assistant":
            dialogue_parts.append(f"AI: {content}")
    
    # 대화를 줄바꿈으로 구분하여 반환
    return "\n".join(dialogue_parts) if dialogue_parts else ""


def chat_completion(client: Any, messages: List[Dict[str, str]]) -> Optional[str]:  # type: ignore
    """Chat Completions API 또는 Responses API를 호출해 응답 텍스트를 반환.

    gpt-5/gpt-5-mini/gpt-5-nano 모델은 temparature와 max_tokens 파라미터를 사용하지 않습니다.
    실패 시 None을 반환합니다.
    """
    # gpt-5 계열 모델인지 확인
    is_gpt5_model = GMS_API_MODEL and GMS_API_MODEL.startswith("gpt-5")
    
    try:
        if is_gpt5_model:
            resp = client.chat.completions.create(
                model=GMS_API_MODEL,
                messages=messages,
            )
            print(f"[GMS][RAW OUT FULL] {resp}")
            out = resp.choices[0].message.content  # type: ignore
            try:
                preview = out if isinstance(out, str) else str(out)
                print(f"[GMS][RAW OUT] {preview[:300]}")
                print(f"[GMS][RAW OUT FULL] {preview}")
                if isinstance(out, str) and out.strip().startswith('{'):
                    print("[GMS] Model likely returned JSON")
                else:
                    print("[GMS] Model returned TEXT")
            except Exception:
                pass
            return out
        else:
            resp = client.chat.completions.create(
                model=GMS_API_MODEL,
                messages=messages,
                temperature=0.7,
                # max_tokens=200,
            )
            print(f"[GMS][RAW OUT FULL] {resp}")
            out = resp.choices[0].message.content  # type: ignore
            try:
                preview = out if isinstance(out, str) else str(out)
                print(f"[GMS][RAW OUT] {preview[:300]}")
                print(f"[GMS][RAW OUT FULL] {preview}")
                if isinstance(out, str) and out.strip().startswith('{'):
                    print("[GMS] Model likely returned JSON")
                else:
                    print("[GMS] Model returned TEXT")
            except Exception:
                pass
            return out
    except Exception as e:
        print(f"[GMS] chat.completions 예외: {e!r}")
        return None


