"""간단한 인메모리 세션 저장소.

운영 환경에서는 외부 저장소(예: Redis, DB)로 대체하는 것을 권장합니다.
프로세스 재시작 시 데이터가 사라집니다.
"""

from typing import Dict, Any


# 매우 단순한 인메모리 세션 저장소
SESSIONS: Dict[str, Dict[str, Any]] = {}


