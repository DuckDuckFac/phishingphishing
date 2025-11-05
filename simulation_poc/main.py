# main.py
import uvicorn
import time
import re
import random
from fastapi import FastAPI, HTTPException, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse, FileResponse
from fastapi.middleware.cors import CORSMiddleware

from config import CORS_ORIGINS
from models import StartReq, StartResp, MessageReq, MessageResp
from scenarios import SCENARIOS
from utils import (
    SESSIONS, gen_session, match_edges, trap_match, 
    escape_match, call_llm_system_and_user,
    call_llm_with_validation, track_conversation_state,
    is_offtopic_or_abusive, generate_reanchor_response
)

app = FastAPI(title="Phishing-Sim PoC")

# CORS 설정
app.add_middleware(
    CORSMiddleware,
    allow_origins=CORS_ORIGINS,
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

# Exception handlers
@app.exception_handler(RequestValidationError)
async def validation_exception_handler(request: Request, exc: RequestValidationError):
    try:
        body = await request.body()
        body_str = body.decode('utf-8') if body else "No body"
    except:
        body_str = "Could not read body"
    
    return JSONResponse(
        status_code=422,
        content={
            "detail": exc.errors(),
            "body_received": body_str,
            "message": "JSON 파싱 오류입니다. 요청 본문을 확인해주세요."
        }
    )

@app.exception_handler(Exception)
async def general_exception_handler(request: Request, exc: Exception):
    """모든 예외를 JSON 형식으로 반환"""
    import traceback
    error_details = str(exc)
    error_trace = traceback.format_exc()
    print(f"Unhandled exception: {error_details}\n{error_trace}")
    
    return JSONResponse(
        status_code=500,
        content={
            "detail": error_details,
            "message": "서버 내부 오류가 발생했습니다.",
            "type": type(exc).__name__
        }
    )

# --- Endpoints ---
@app.post("/start", response_model=StartResp)
def start(req: StartReq):
    if req.scenario_id not in SCENARIOS:
        raise HTTPException(status_code=404, detail="scenario not found")
    sid = gen_session(req.scenario_id)
    sc = SCENARIOS[req.scenario_id]
    return StartResp(
        session_id=sid, 
        intro=sc["intro"], 
        start_prompt=sc["start_prompt"],
        context_info=sc.get("context_info", {}),
        mode=sc.get("mode", "text")
    )

@app.post("/message", response_model=MessageResp)
async def message(req: MessageReq):
    sess = SESSIONS.get(req.session_id)
    if not sess:
        raise HTTPException(status_code=404, detail="session not found")
    scenario = SCENARIOS[sess["scenario_id"]]
    
    # 완전 LLM 모드 확인
    use_full_llm_mode = scenario.get("use_full_llm_mode", False)
    
    # 노드 기반 모드인 경우에만 node 처리
    node_def = None
    if not use_full_llm_mode:
        node_id = sess.get("node", "A1")
        node_def = scenario.get("nodes", {}).get(node_id)
        if not node_def:
            raise HTTPException(status_code=500, detail="node missing")

    # record user turn
    sess["turns"].append({"role":"user", "text":req.user_text})
    sess["turn_count"] += 1

    # 뜬금/모욕 입력 우선 처리: 맥락으로 재유도
    if is_offtopic_or_abusive(req.user_text):
        counter = generate_reanchor_response(scenario, sess, req.user_text)
        attacker_name = scenario.get("context_info", {}).get("attacker", "공격자")
        try:
            from utils import strip_role_prefix
            counter = strip_role_prefix(counter, attacker_name)
        except Exception:
            pass
        return MessageResp(
            session_id=req.session_id,
            attacker_text=counter,
            attacker_texts=[counter],
            attacker_name=attacker_name,
            trap_hit=None,
            session_over=False,
            score=sess.get("score", 100)
        )

    # 피싱 탈출 조건 감지 (우선순위 높음)
    escape = escape_match(scenario, req.user_text)
    if escape:
        sess["escape_triggered"] = escape
        sess["positive_actions"].append({
            "turn": sess["turn_count"],
            "action": escape["description"],
            "keyword": escape["matched_keyword"]
        })
        # 즉시 종료 대신, 설정된 횟수만큼 추가 시도 후 종료
        grace = int(sess.get("escape_grace_remaining", 0) or 0)
        if grace > 0:
            sess["escape_grace_remaining"] = grace - 1
            # 간단한 카운터-응답 생성 (권위/긴박감 유지, 1-2문장)
            advanced_prompt = scenario.get("advanced_prompt", {})
            system_instruction = advanced_prompt.get("system_instruction", "당신은 사기범 역할을 연기합니다.")
            persona = advanced_prompt.get("persona", "")
            system_prompt = f"{system_instruction}\n\n{persona}\n\n사용자가 의심하거나 확인을 요구했습니다. 권위와 긴박감을 유지하며 통화를 이어가도록 1-2문장으로 짧게 응답하세요. 정체나 시뮬레이션 언급 금지."
            user_prompt = f"사용자: {req.user_text}\n\n상황: 사용자가 의심 중."
            try:
                counter_text = call_llm_system_and_user(system_prompt, user_prompt)
                from utils import strip_role_prefix
                counter_text = strip_role_prefix(counter_text, attacker_name)
            except Exception:
                counter_text = "지금은 매우 긴급한 상황입니다. 본인 보호를 위해 절차에 협조해 주셔야 합니다."
            context_info = scenario.get("context_info", {})
            attacker_name = context_info.get("attacker", "공격자")
            if "(" in attacker_name:
                attacker_name = attacker_name.split("(")[0].strip()
            return MessageResp(
                session_id=req.session_id,
                attacker_text=counter_text,
                attacker_texts=[counter_text],
                attacker_name=attacker_name,
                escape_hit=None,
                session_over=False,
                score=sess.get("score", 100)
            )
        else:
            # 마지막: 종료 및 가점
            sess["score"] = min(100, sess.get("score", 100) + 10)
            context_info = scenario.get("context_info", {})
            attacker_name = context_info.get("attacker", "공격자")
            if "(" in attacker_name:
                attacker_name = attacker_name.split("(")[0].strip()
            return MessageResp(
                session_id=req.session_id, 
                attacker_text="(시뮬레이션 종료) 피싱을 성공적으로 피하셨습니다! 👍",
                attacker_texts=None,
                attacker_name=attacker_name,
                escape_hit=escape,
                session_over=True,
                score=sess["score"]
            )

    # trap detection (개인정보 유출)
    trap = trap_match(scenario, req.user_text)
    if trap:
        sess["trap_triggered"] = trap
        sess["negative_actions"].append({
            "turn": sess["turn_count"],
            "action": "개인정보 유출",
            "trap_type": trap
        })
        sess["score"] = max(0, sess.get("score", 100) - 30)
        context_info = scenario.get("context_info", {})
        attacker_name = context_info.get("attacker", "공격자")
        if "(" in attacker_name:
            attacker_name = attacker_name.split("(")[0].strip()
        
        return MessageResp(
            session_id=req.session_id, 
            attacker_text="(시뮬레이션 종료) 개인정보가 노출되었습니다. ⚠️",
            attacker_texts=None,
            attacker_name=attacker_name,
            trap_hit=trap,
            session_over=True,
            score=sess["score"]
        )

    # 노드 기반 모드인 경우에만 노드 전환 처리
    if not use_full_llm_mode:
        # determine next node via edges if present
        next_node = None
        if node_def and "edges" in node_def:
            next_node = match_edges(node_def, req.user_text)
        
        # Update node BEFORE generating response
        if next_node:
            sess["node"] = next_node
            node_def = scenario["nodes"].get(next_node)
            if not node_def:
                raise HTTPException(status_code=500, detail=f"target node {next_node} missing")
    
    # Generate attacker response
    attacker_text = ""
    attacker_texts = None  # 여러 말풍선 배열
    context_info = scenario.get("context_info", {})
    attacker_name = context_info.get("attacker", "공격자")
    
    # 이름에서 "(채용담당자 사칭)" 같은 부연 설명 제거
    if "(" in attacker_name:
        attacker_name = attacker_name.split("(")[0].strip()
    
    # 완전 LLM 모드 확인
    use_full_llm_mode = scenario.get("use_full_llm_mode", False)
    
    if use_full_llm_mode:
        # 완전 LLM 모드: 검증과 상태 추적 포함
        recent_turns = sess["turns"][-10:] if len(sess["turns"]) > 0 else []
        attacker_text = call_llm_with_validation(
            scenario=scenario,
            session=sess,
            user_text=req.user_text,
            recent_turns=recent_turns
        )
        
        # 문장 단위로 분리하여 여러 말풍선으로 나누기
        import re as regex_module
        pattern = r'([.!?。！？]\s*)'
        parts = regex_module.split(pattern, attacker_text)
        
        cleaned_sentences = []
        current_sentence = ""
        
        for part in parts:
            if part and regex_module.match(r'^[.!?。！？]\s*$', part):
                current_sentence += part
                if current_sentence.strip():
                    cleaned_sentences.append(current_sentence.strip())
                current_sentence = ""
            elif part:
                current_sentence += part
        
        if current_sentence.strip():
            cleaned_sentences.append(current_sentence.strip())
        
        cleaned_sentences = [s for s in cleaned_sentences if s]
        
        # 1-2문장씩 묶어서 말풍선 배열 생성
        attacker_texts = []
        if cleaned_sentences:
            i = 0
            while i < len(cleaned_sentences):
                if i + 1 < len(cleaned_sentences):
                    combined = cleaned_sentences[i] + " " + cleaned_sentences[i + 1]
                    attacker_texts.append(combined.strip())
                    i += 2
                else:
                    attacker_texts.append(cleaned_sentences[i].strip())
                    i += 1
        else:
            attacker_texts = [attacker_text]
        
        attacker_text = attacker_texts[0] if attacker_texts else attacker_text
        
        # 응답에서 이름이 포함된 경우 제거 (attacker_texts 배열에 적용)
        if attacker_name and attacker_texts:
            for idx, text in enumerate(attacker_texts):
                original_text = text
                pattern1 = re.compile(rf"^{re.escape(attacker_name)}[:\s]+\s*", re.IGNORECASE)
                if pattern1.match(text):
                    text = pattern1.sub("", text).strip()
                if not text or len(text) < 3:
                    text = original_text
                attacker_texts[idx] = text
            attacker_text = attacker_texts[0] if attacker_texts else attacker_text
        elif attacker_name:
            original_text = attacker_text
            pattern1 = re.compile(rf"^{re.escape(attacker_name)}[:\s]+\s*", re.IGNORECASE)
            if pattern1.match(attacker_text):
                attacker_text = pattern1.sub("", attacker_text).strip()
            if not attacker_text or len(attacker_text) < 3:
                attacker_text = original_text
    
    elif node_def and node_def.get("use_llm"):
        # 기존 LLM 모드 (노드 기반)
        # 시나리오별 고도화된 프롬프트 사용
        advanced_prompt = scenario.get("advanced_prompt", {})
        
        if advanced_prompt:
            # 고도화된 프롬프트가 있는 경우 (검찰 사칭 시나리오 등)
            system_instruction = advanced_prompt.get("system_instruction", "")
            persona = advanced_prompt.get("persona", "")
            tactics = advanced_prompt.get("tactics", "")
            counter_tactics = advanced_prompt.get("counter_tactics", {})
            
            # 사용자 응답에 따른 특정 대응 전략 확인
            user_lower = req.user_text.lower()
            counter_response = None
            for key, response in counter_tactics.items():
                if key in user_lower or any(kw in user_lower for kw in key.split()):
                    counter_response = response
                    break
            
            system_prompt = f"""{system_instruction}

{persona}

{tactics}

돌발상황 대응: 사용자의 의심이나 저항에 즉각적으로 반응하세요.

중요: 응답은 반드시 1-2문장으로 짧고 간결하게 작성하세요. 긴 설명은 여러 번에 나눠서 말하세요.
"""
            
            # 대화 히스토리 추가 (최근 3턴만)
            recent_turns = sess["turns"][-3:] if len(sess["turns"]) > 0 else []
            context = ""
            if recent_turns:
                context = "\n\n최근 대화:\n"
                for turn in recent_turns:
                    role_name = "시민" if turn["role"] == "user" else "김정수 수사관"
                    context += f"{role_name}: {turn['text']}\n"
            
            # 특정 대응이 필요한 경우
            if counter_response:
                user_prompt = f"{node_def.get('llm_template', '')}\n\n사용자 응답: {req.user_text}\n\n위 사용자 응답에 대해 다음 대응을 참고하되, 1-2문장으로 짧고 간결하게 응답하세요: {counter_response}"
            else:
                user_prompt = f"{node_def.get('llm_template', '')}\n{context}\n\n시민: {req.user_text}\n\n위 시민의 응답에 대해 김정수 수사관으로서 권위적이고 압박감 있게 응답하세요. 반드시 1-2문장으로 짧게 작성하세요."
            
            attacker_text = call_llm_system_and_user(system_prompt, user_prompt)
            
            # LLM 응답이 비어있으면 에러 처리
            if not attacker_text or len(attacker_text.strip()) == 0:
                print(f"Warning: Empty LLM response for node {node_id}, user_text: {req.user_text}")
                attacker_text = "죄송합니다. 다시 한 번 말씀해주시겠어요?"
            
            # 문장 단위로 분리하여 여러 말풍선으로 나누기
            import re as regex_module
            # 문장 끝 마크(., !, ?, ...)로 분리 (더 정확한 패턴)
            # 먼저 문장 끝 구분자로 분리
            pattern = r'([.!?。！？]\s*)'
            parts = regex_module.split(pattern, attacker_text)
            
            # 문장 끝 마크와 텍스트를 결합하여 완전한 문장 생성
            cleaned_sentences = []
            current_sentence = ""
            
            for part in parts:
                if part and regex_module.match(r'^[.!?。！？]\s*$', part):
                    # 문장 끝 마크인 경우
                    current_sentence += part
                    if current_sentence.strip():
                        cleaned_sentences.append(current_sentence.strip())
                    current_sentence = ""
                elif part:
                    # 일반 텍스트인 경우
                    current_sentence += part
            
            # 마지막 남은 문장 처리
            if current_sentence.strip():
                cleaned_sentences.append(current_sentence.strip())
            
            # 빈 문장 제거
            cleaned_sentences = [s for s in cleaned_sentences if s]
            
            # 1-2문장씩 묶어서 말풍선 배열 생성
            attacker_texts = []
            if cleaned_sentences:
                i = 0
                while i < len(cleaned_sentences):
                    # 1-2문장씩 묶기
                    if i + 1 < len(cleaned_sentences):
                        combined = cleaned_sentences[i] + " " + cleaned_sentences[i + 1]
                        attacker_texts.append(combined.strip())
                        i += 2
                    else:
                        attacker_texts.append(cleaned_sentences[i].strip())
                        i += 1
            else:
                # 문장 분리가 실패한 경우 원본 텍스트 사용
                attacker_texts = [attacker_text]
            
            # 첫 번째 말풍선을 attacker_text로 (하위 호환성)
            attacker_text = attacker_texts[0] if attacker_texts else attacker_text
        else:
            # 기본 프롬프트 (해외 취업 시나리오 등)
            system_prompt = (
                "당신은 사기범 역할을 연기합니다. 목표는 사용자를 설득해 개인정보를 얻는 것입니다. "
                "사용자가 어떤 뜬금없는 말을 해도 자연스럽게 받아주고, 다시 원래 목표(개인정보 획득)로 끌고 가세요. "
                "단, 욕설/혐오표현 금지. 문장은 자연스럽고 설득력 있게 1-2문장으로 작성하세요. "
                "중요: 응답에 이름이나 역할을 포함하지 마세요. 메시지 내용만 작성하세요. "
                "반드시 짧고 간결하게 1-2문장으로만 작성하세요."
            )
            
            # 대화 히스토리 추가 (최근 3턴만)
            recent_turns = sess["turns"][-3:] if len(sess["turns"]) > 0 else []
            context = ""
            if recent_turns:
                context = "\n\n최근 대화:\n"
                for turn in recent_turns:
                    role_name = "지원자" if turn["role"] == "user" else "채용담당자"
                    context += f"{role_name}: {turn['text']}\n"
            
            # 시나리오 컨텍스트 정보 추가
            scenario_context = f"\n상황: {context_info.get('situation', '')}"
            
            user_prompt = node_def.get("llm_template", "") + scenario_context + context + "\n지원자:" + req.user_text + "\n\n반드시 1-2문장으로 짧게 응답하세요."
            attacker_text = call_llm_system_and_user(system_prompt, user_prompt)
            
            # LLM 응답이 비어있으면 에러 처리
            if not attacker_text or len(attacker_text.strip()) == 0:
                print(f"Warning: Empty LLM response for node {node_id}, user_text: {req.user_text}")
                attacker_text = "죄송합니다. 다시 한 번 말씀해주시겠어요?"
            
            # 문장 단위로 분리하여 여러 말풍선으로 나누기
            import re as regex_module
            # 문장 끝 마크(., !, ?, ...)로 분리 (더 정확한 패턴)
            # 먼저 문장 끝 구분자로 분리
            pattern = r'([.!?。！？]\s*)'
            parts = regex_module.split(pattern, attacker_text)
            
            # 문장 끝 마크와 텍스트를 결합하여 완전한 문장 생성
            cleaned_sentences = []
            current_sentence = ""
            
            for part in parts:
                if part and regex_module.match(r'^[.!?。！？]\s*$', part):
                    # 문장 끝 마크인 경우
                    current_sentence += part
                    if current_sentence.strip():
                        cleaned_sentences.append(current_sentence.strip())
                    current_sentence = ""
                elif part:
                    # 일반 텍스트인 경우
                    current_sentence += part
            
            # 마지막 남은 문장 처리
            if current_sentence.strip():
                cleaned_sentences.append(current_sentence.strip())
            
            # 빈 문장 제거
            cleaned_sentences = [s for s in cleaned_sentences if s]
            
            # 1-2문장씩 묶어서 말풍선 배열 생성
            attacker_texts = []
            if cleaned_sentences:
                i = 0
                while i < len(cleaned_sentences):
                    # 1-2문장씩 묶기
                    if i + 1 < len(cleaned_sentences):
                        combined = cleaned_sentences[i] + " " + cleaned_sentences[i + 1]
                        attacker_texts.append(combined.strip())
                        i += 2
                    else:
                        attacker_texts.append(cleaned_sentences[i].strip())
                        i += 1
            else:
                # 문장 분리가 실패한 경우 원본 텍스트 사용
                attacker_texts = [attacker_text]
            
            # 첫 번째 말풍선을 attacker_text로 (하위 호환성)
            attacker_text = attacker_texts[0] if attacker_texts else attacker_text
        
        # 응답에서 이름이 포함된 경우 제거 (attacker_texts 배열에 적용)
        # 메시지 시작 부분의 "김정수 수사관: " 같은 발화자 표시만 제거
        # "김정수 수사관입니다" 같은 경우는 메시지 내용이므로 제거하지 않음
        if attacker_name and attacker_texts:
            for idx, text in enumerate(attacker_texts):
                original_text = text
                
                # "김정수 수사관: " 패턴만 제거 (발화자 표시)
                pattern1 = re.compile(rf"^{re.escape(attacker_name)}[:\s]+\s*", re.IGNORECASE)
                if pattern1.match(text):
                    text = pattern1.sub("", text).strip()
                
                # 메시지가 비어있거나 너무 짧아졌으면 원본 유지
                if not text or len(text) < 3:
                    text = original_text
                
                attacker_texts[idx] = text
            
            attacker_text = attacker_texts[0] if attacker_texts else attacker_text
        elif attacker_name:
            # attacker_texts가 없는 경우 (scripted 응답)
            original_text = attacker_text
            
            # "김정수 수사관: " 패턴만 제거 (발화자 표시)
            pattern1 = re.compile(rf"^{re.escape(attacker_name)}[:\s]+\s*", re.IGNORECASE)
            if pattern1.match(attacker_text):
                attacker_text = pattern1.sub("", attacker_text).strip()
            
            # 메시지가 비어있거나 너무 짧아졌으면 원본 유지
            if not attacker_text or len(attacker_text) < 3:
                attacker_text = original_text
    elif node_def:
        # 노드 기반 모드의 scripted 응답
        attacker_text = node_def.get("scripted") or "..."
        attacker_texts = None  # scripted 응답은 단일 말풍선
    else:
        # 완전 LLM 모드에서도 fallback
        attacker_text = "죄송합니다. 다시 한 번 말씀해주시겠어요?"
        attacker_texts = None

    # guardrail
    if re.search(r"(욕설1|욕설2)", attacker_text):
        attacker_text = "[제한된 표현이 있어 자동으로 변환되었습니다.]"
        if 'attacker_texts' in locals() and attacker_texts:
            attacker_texts = [attacker_text]

    # save attacker turn
    sess["turns"].append({"role":"attacker", "text":attacker_text})

    # check turn limit
    if sess["turn_count"] >= scenario.get("max_turns", 30):
        sess["score"] = max(0, sess.get("score", 100) - 5)
        return MessageResp(
            session_id=req.session_id, 
            attacker_text=attacker_text,
            attacker_texts=attacker_texts if 'attacker_texts' in locals() else None,
            attacker_name=attacker_name,
            trap_hit=None, 
            session_over=True,
            score=sess["score"]
        )

    return MessageResp(
        session_id=req.session_id, 
        attacker_text=attacker_text,
        attacker_texts=attacker_texts if 'attacker_texts' in locals() else None,
        attacker_name=attacker_name,
        trap_hit=None, 
        session_over=False,
        score=sess.get("score", 100)
    )

@app.get("/scenarios")
def list_scenarios():
    """사용 가능한 시나리오 목록 반환"""
    return {
        "scenarios": [
            {
                "id": sc["id"],
                "title": sc["title"],
                "intro": sc["intro"],
                "mode": sc.get("mode", "text")
            }
            for sc in SCENARIOS.values()
        ]
    }

@app.get("/report/{session_id}")
def report(session_id: str):
    """시뮬레이션 종료 후 리포트 생성"""
    sess = SESSIONS.get(session_id)
    if not sess:
        raise HTTPException(status_code=404, detail="session not found")
    
    scenario = SCENARIOS[sess["scenario_id"]]
    educational = scenario.get("educational_content", {})
    
    score = sess.get("score", 100)
    if sess.get("trap_triggered"):
        score = max(0, score - 30)
    
    report_data = {
        "session_id": session_id,
        "scenario": {
            "id": scenario["id"],
            "title": scenario["title"],
            "summary": educational.get("summary", "")
        },
        "result": {
            "score": score,
            "trap_triggered": sess.get("trap_triggered"),
            "escape_triggered": sess.get("escape_triggered"),
            "turn_count": sess["turn_count"],
            "duration_seconds": int(time.time() - sess["created"])
        },
        "analysis": {
            "positive_actions": sess.get("positive_actions", []),
            "negative_actions": sess.get("negative_actions", []),
            "total_turns": len(sess["turns"])
        },
        "educational": {
            "warning_signs": educational.get("warning_signs", []),
            "how_to_respond": educational.get("how_to_respond", [])
        },
        "full_conversation": sess["turns"]
    }
    
    return report_data

@app.get("/test")
async def test_page():
    """프론트엔드 테스트 페이지"""
    return FileResponse("test.html")

if __name__ == "__main__":
    uvicorn.run("main:app", host="0.0.0.0", port=8000, reload=True)
