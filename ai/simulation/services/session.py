# sessions.py (예: 세션 관련 모듈)

from typing import Dict, Any, Optional
import json

from config.redis_config import redis_config

# 한 번만 만들고 재사용
redis_client = redis_config()

SESSION_PREFIX = "session:"          # Redis에 저장할 키 prefix
SESSION_TTL_SECONDS = 60 * 60 * 5    # 5시간 (원하면 변경)

def get_session_key(session_id: str) -> str:
    return f"{SESSION_PREFIX}{session_id}"


def get_session(session_id: str) -> Dict[str, Any]:
    """
    세션 ID로 세션 데이터 조회.
    없으면 빈 dict 반환.
    """
    key = get_session_key(session_id)
    raw = redis_client.get(key)
    if raw is None:
        return {}

    if isinstance(raw, bytes):  # bytes → str로 바꿔주려고 있는 안전장치
        raw = raw.decode("utf-8")

    # Redis에서 문자열(또는 bytes)로 가져온 값을 dict로 변환 (Redis는 기본적으로 문자열(또는 바이트)만 저장)
    try:
        return json.loads(raw)  # JSON 문자열을 파이썬 객체로 변환
    except json.JSONDecodeError:
        return {}


def save_session(session_id: str, data: Dict[str, Any], ttl: Optional[int] = None) -> None:
    """
    세션 저장 또는 업데이트.
    ttl(초)을 넘기면 그 시간 후 자동 만료.
    """
    key = get_session_key(session_id)
    payload = json.dumps(data, ensure_ascii=False) #파이썬 객체(예: dict, list)를 JSON 형식의 문자열(str) 로 변환. 한글깨지지 않는 설정 추가.

    expire = ttl if ttl is not None else SESSION_TTL_SECONDS
    # setex: 값 + TTL 함께 설정
    redis_client.setex(key, expire, payload)


def delete_session(session_id: str) -> None:
    """
    세션 삭제.
    """
    key = get_session_key(session_id)
    redis_client.delete(key)
