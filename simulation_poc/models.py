# models.py
from pydantic import BaseModel
from typing import Optional, Dict

class StartReq(BaseModel):
    scenario_id: str

class StartResp(BaseModel):
    session_id: str
    intro: str
    start_prompt: str
    context_info: Dict[str, str]
    mode: str

class MessageReq(BaseModel):
    session_id: str
    user_text: str

class MessageResp(BaseModel):
    session_id: str
    attacker_text: str
    attacker_texts: Optional[list[str]] = None  # 여러 말풍선으로 나눈 텍스트 배열
    attacker_name: Optional[str] = None  # 발신자 이름
    trap_hit: Optional[str] = None
    escape_hit: Optional[Dict[str, str]] = None
    session_over: bool = False
    score: Optional[int] = None

