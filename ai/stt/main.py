from fastapi import FastAPI, File, UploadFile, HTTPException, BackgroundTasks, Header, Depends, Request
from fastapi.responses import JSONResponse, FileResponse
from pydantic import BaseModel
import os
import tempfile
import subprocess
import httpx
from pathlib import Path
import logging
import json
from typing import Optional
from dotenv import load_dotenv
from slowapi import Limiter, _rate_limit_exceeded_handler
from slowapi.util import get_remote_address
from slowapi.errors import RateLimitExceeded

# 환경 변수 로드
load_dotenv()

# 로깅 설정
logging.basicConfig(level=logging.INFO)
logger = logging.getLogger(__name__)

# Rate Limiter 설정 (IP 기반)
# 같은 와이파이를 사용하는 여러 사용자를 고려하여 여유있게 설정
limiter = Limiter(key_func=get_remote_address, default_limits=["200/hour"])

app = FastAPI(
    title="M4A STT & Voice Phishing Detection Service",
    description="안드로이드에서 받은 손상된 .m4a 파일을 복원하고 STT를 수행한 후 보이스 피싱 탐지를 수행하는 서비스",
    version="2.0.0",
    root_path="/ai"  # Caddy의 /ai/stt/* 경로와 매핑 (Swagger UI도 자동 적용)
)

# Rate Limit 초과 에러 핸들러 등록
app.state.limiter = limiter
app.add_exception_handler(RateLimitExceeded, _rate_limit_exceeded_handler)

# 스크립트 디렉토리 (main.py가 있는 위치)
SCRIPT_DIR = Path(__file__).parent.absolute()

# 환경 변수
STT_API_KEY = os.getenv("STT_API_KEY")
STT_API_URL = os.getenv("STT_API_URL", "https://gms.ssafy.io/gmsapi/api.openai.com/v1/audio/transcriptions")
PHISHING_DETECT_API_URL = os.getenv("PHISHING_DETECT_API_URL", "https://gms.ssafy.io/gmsapi/api.openai.com/v1/chat/completions")
PHISHING_DETECT_MODEL = os.getenv("PHISHING_DETECT_MODEL", "gpt-5-mini")
# 스크립트 디렉토리 기준 상대 경로 (어디서 실행해도 동일하게 동작)
REFERENCE_M4A_PATH = os.getenv("REFERENCE_M4A_PATH", str(SCRIPT_DIR / "reference.m4a"))
# STT 서비스 보호용 API Key
STT_SERVICE_API_KEY = os.getenv("STT_SERVICE_API_KEY")

# 임시 파일 저장 디렉토리 (스크립트 디렉토리 기준)
TEMP_DIR = SCRIPT_DIR / "temp"
TEMP_DIR.mkdir(exist_ok=True)


# Pydantic 모델
class PhishingDetectionRequest(BaseModel):
    """보이스 피싱 탐지 요청 모델"""
    text: str


async def verify_api_key(x_api_key: str = Header(..., description="API Key for authentication")):
    """
    API Key 검증 함수

    Args:
        x_api_key: 요청 헤더의 X-API-Key 값

    Raises:
        HTTPException: API Key가 유효하지 않은 경우
    """
    if not STT_SERVICE_API_KEY:
        logger.warning("STT_SERVICE_API_KEY not configured - API is unprotected!")
        return  # API Key가 설정되지 않았으면 인증 스킵 (개발 환경)

    if x_api_key != STT_SERVICE_API_KEY:
        logger.warning(f"Invalid API key attempt: {x_api_key[:10]}...")
        raise HTTPException(
            status_code=401,
            detail="Invalid API key"
        )

    return True


async def repair_m4a_with_untrunc(corrupted_file_path: str, reference_file_path: str, output_file_path: str) -> bool:
    """
    untrunc를 사용하여 손상된 m4a 파일을 복원합니다.

    Args:
        corrupted_file_path: 손상된 파일 경로
        reference_file_path: 참조용 정상 m4a 파일 경로
        output_file_path: 복원된 파일을 저장할 경로

    Returns:
        bool: 복원 성공 여부
    """
    temp_mp4_file = None
    try:
        logger.info(f"Repairing {corrupted_file_path} with reference {reference_file_path}")

        # ponchio/untrunc 실행: untrunc <reference_file> <corrupted_file>
        # 출력 파일은 자동으로 <corrupted_file>_fixed.mp4 형태로 생성됨
        result = subprocess.run(
            ["untrunc", reference_file_path, corrupted_file_path],
            capture_output=True,
            text=True,
            timeout=300  # 5분 타임아웃
        )

        if result.returncode != 0:
            logger.error(f"Untrunc failed with return code {result.returncode}")
            return False

        # ponchio/untrunc는 확장자를 제거하고 _fixed.mp4를 붙임
        # 예: /path/file.m4a -> /path/file_fixed.mp4
        base_path = os.path.splitext(corrupted_file_path)[0]
        temp_mp4_file = f"{base_path}_fixed.mp4"
        if not os.path.exists(temp_mp4_file):
            logger.error(f"Repaired file not found at {temp_mp4_file}")
            return False

        # stdout에서 실제 복원 성공 여부 확인
        # "Could not open file" 또는 에러 메시지 확인
        if result.stdout and ("Could not open file" in result.stdout or "Error" in result.stdout):
            logger.warning("Untrunc failed to repair file")
            return False

        # ffmpeg로 오디오만 추출 (비디오 트랙 제거)
        # -vn: 비디오 제외, -acodec copy: 오디오 재인코딩 없이 복사
        logger.info(f"Extracting audio from {temp_mp4_file} to {output_file_path}")
        ffmpeg_result = subprocess.run(
            ["ffmpeg", "-i", temp_mp4_file, "-vn", "-acodec", "copy", output_file_path, "-y"],
            capture_output=True,
            text=True,
            timeout=60
        )

        if ffmpeg_result.returncode != 0:
            logger.error(f"FFmpeg audio extraction failed: {ffmpeg_result.stderr}")
            return False

        if not os.path.exists(output_file_path):
            logger.error(f"Audio extraction failed - output file not found at {output_file_path}")
            return False

        logger.info(f"Successfully repaired and extracted audio: {output_file_path}")
        return True

    except subprocess.TimeoutExpired:
        logger.error("Process timed out")
        return False
    except Exception as e:
        logger.error(f"Error during file repair: {str(e)}")
        return False
    finally:
        # 임시 MP4 파일 정리
        if temp_mp4_file and os.path.exists(temp_mp4_file):
            try:
                os.remove(temp_mp4_file)
                logger.info(f"Cleaned up temp file: {temp_mp4_file}")
            except Exception as e:
                logger.warning(f"Failed to cleanup temp file {temp_mp4_file}: {str(e)}")


async def transcribe_with_gms_whisper(audio_file_path: str) -> Optional[dict]:
    """
    GMS API를 통해 OpenAI Whisper STT를 수행합니다.

    Args:
        audio_file_path: 오디오 파일 경로

    Returns:
        dict: STT 결과 또는 None
    """
    try:
        if not STT_API_KEY:
            raise ValueError("STT_API_KEY가 설정되지 않았습니다.")

        logger.info(f"Transcribing {audio_file_path} with GMS Whisper API")

        async with httpx.AsyncClient(timeout=300.0) as client:
            with open(audio_file_path, "rb") as audio_file:
                # 파일 확장자에 따라 mime type 결정
                file_ext = Path(audio_file_path).suffix.lower()
                mime_type = {
                    '.m4a': 'audio/m4a',
                    '.mp4': 'video/mp4',
                    '.wav': 'audio/wav',
                    '.mp3': 'audio/mpeg'
                }.get(file_ext, 'application/octet-stream')

                files = {
                    "file": (os.path.basename(audio_file_path), audio_file, mime_type),
                }
                data = {
                    "model": "whisper-1"
                }
                headers = {
                    "Authorization": f"Bearer {STT_API_KEY}"
                }

                response = await client.post(
                    STT_API_URL,
                    files=files,
                    data=data,
                    headers=headers
                )

                if response.status_code != 200:
                    logger.error(f"GMS API error: {response.status_code} - {response.text}")
                    return None

                result = response.json()
                logger.info(f"Transcription successful: {result}")
                return result

    except Exception as e:
        logger.error(f"Error during transcription: {str(e)}")
        return None


async def detect_phishing_with_gpt(transcribed_text: str) -> Optional[dict]:
    """
    GMS API를 통해 GPT 모델로 보이스 피싱 탐지를 수행합니다.

    Args:
        transcribed_text: STT 결과 텍스트

    Returns:
        dict: 피싱 탐지 결과 또는 None
        {
            "is_phishing": bool,
            "confidence": float,
            "risk_level": str,
            "reason": str,
            "detected_patterns": list
        }
    """
    try:
        if not STT_API_KEY:
            raise ValueError("STT_API_KEY가 설정되지 않았습니다.")

        if not transcribed_text or not transcribed_text.strip():
            logger.warning("Empty transcribed text provided for phishing detection")
            return {
                "is_phishing": False,
                "confidence": 0.0,
                "risk_level": "UNKNOWN",
                "reason": "텍스트가 비어있어 분석할 수 없습니다.",
                "detected_patterns": []
            }

        logger.info(f"Analyzing text for voice phishing with {PHISHING_DETECT_MODEL}")

        # 보이스 피싱 탐지를 위한 프롬프트
        system_prompt = """당신은 보이스 피싱 탐지 전문가입니다.
통화 내용을 분석하여 보이스 피싱 여부를 판단하고 위험도를 평가합니다.

다음과 같은 패턴들을 중점적으로 탐지해야 합니다:
1. 금융 정보 요구 (계좌번호, 비밀번호, OTP, 카드번호 등)
2. 긴급성 강조 (즉시, 지금 바로, 빨리 등)
3. 신분 사칭 (검찰, 경찰, 금융기관, 공공기관 등)
4. 협박 또는 불안 조성 (체포, 범죄 연루, 계좌 정지 등)
5. 돈 이체 요구 (안전계좌, 송금, 입금 등)
6. 개인정보 요구 (주민등록번호, 주소, 가족 정보 등)
7. 통화 비밀 유지 요구 (누구에게도 말하지 말 것 등)
8. 앱 설치 또는 원격 조작 요구

응답은 반드시 다음 JSON 형식으로만 출력하세요:
{
  "is_phishing": true/false,
  "confidence": 0.0-1.0 사이의 숫자,
  "risk_level": "SAFE" | "LOW" | "MEDIUM" | "HIGH" | "CRITICAL",
  "reason": "판단 근거 설명",
  "detected_patterns": ["탐지된 패턴들의 배열"]
}"""

        user_prompt = f"""다음 통화 내용을 분석하여 보이스 피싱 여부를 판단해주세요:

통화 내용:
{transcribed_text}

위 내용을 분석하여 JSON 형식으로 결과를 반환해주세요."""

        async with httpx.AsyncClient(timeout=60.0) as client:
            headers = {
                "Authorization": f"Bearer {STT_API_KEY}",
                "Content-Type": "application/json"
            }

            payload = {
                "model": PHISHING_DETECT_MODEL,
                "messages": [
                    {"role": "system", "content": system_prompt},
                    {"role": "user", "content": user_prompt}
                ],
                # "temperature": 0.3,
                "response_format": {"type": "json_object"}
            }

            response = await client.post(
                PHISHING_DETECT_API_URL,
                headers=headers,
                json=payload
            )

            if response.status_code != 200:
                logger.error(f"GPT API error: {response.status_code} - {response.text}")
                return None

            result = response.json()
            logger.info(f"GPT API response: {result}")

            # GPT 응답에서 실제 메시지 추출
            if "choices" in result and len(result["choices"]) > 0:
                content = result["choices"][0]["message"]["content"]
                # JSON 파싱
                analysis = json.loads(content)
                logger.info(f"Phishing detection result: {analysis}")
                return analysis
            else:
                logger.error("Invalid response format from GPT API")
                return None

    except Exception as e:
        logger.error(f"Error during phishing detection: {str(e)}")
        return None


@app.get("/")
async def root():
    """서버 상태 확인"""
    return {
        "service": "M4A STT & Voice Phishing Detection Service",
        "status": "running",
        "version": "2.0.0",
        "endpoints": {
            "health": "/health",
            "repair_only": "/stt/repair",
            "stt_only": "/stt/repair-and-transcribe",
            "phishing_detection": "/stt/detect-phishing",
            "full_pipeline": "/stt/repair-transcribe-detect"
        }
    }


@app.get("/health")
async def health_check():
    """헬스 체크 엔드포인트 (인증 불필요)"""
    return {
        "status": "healthy",
        "stt_api_configured": STT_API_KEY is not None,
        "reference_file_exists": os.path.exists(REFERENCE_M4A_PATH),
        "api_key_protection": STT_SERVICE_API_KEY is not None
    }


def cleanup_file(file_path: str):
    """백그라운드에서 파일을 정리하는 함수"""
    try:
        if os.path.exists(file_path):
            os.remove(file_path)
            logger.info(f"Background cleanup: {file_path}")
    except Exception as e:
        logger.warning(f"Failed to cleanup {file_path}: {str(e)}")


@app.post("/stt/repair", dependencies=[Depends(verify_api_key)])
@limiter.limit("30/minute")  # IP당 분당 30회 제한 (같은 와이파이 사용자 고려)
async def repair_only(request: Request, background_tasks: BackgroundTasks, file: UploadFile = File(...)):
    """
    손상된 .m4a 파일을 untrunc로 복원만 수행하는 엔드포인트

    Args:
        background_tasks: FastAPI 백그라운드 작업
        file: 손상된 .m4a 파일

    Returns:
        FileResponse: 복원된 .m4a 파일
    """
    # 파일 확장자 확인
    file_ext = Path(file.filename).suffix.lower()
    if file_ext != '.m4a':
        raise HTTPException(
            status_code=400,
            detail=f"Unsupported file format: {file_ext}. Only .m4a files are supported for repair"
        )

    uploaded_file_path = None
    repaired_file_path = None

    try:
        # 1. 업로드된 파일 저장
        uploaded_file_path = TEMP_DIR / f"uploaded_{file.filename}"
        content = await file.read()
        with open(uploaded_file_path, "wb") as f:
            f.write(content)

        logger.info(f"Saved uploaded file for repair: {uploaded_file_path}")

        # 2. 참조 파일 확인
        if not os.path.exists(REFERENCE_M4A_PATH):
            raise HTTPException(
                status_code=500,
                detail=f"Reference m4a file not found at {REFERENCE_M4A_PATH}"
            )

        # 3. untrunc로 파일 복원 (ffmpeg로 오디오 추출)
        repaired_file_path = TEMP_DIR / f"repaired_{file.filename}"
        logger.info(f"Attempting to repair m4a file with untrunc")

        repair_success = await repair_m4a_with_untrunc(
            str(uploaded_file_path),
            REFERENCE_M4A_PATH,
            str(repaired_file_path)
        )

        if not repair_success:
            raise HTTPException(status_code=500, detail="Failed to repair m4a file with untrunc")

        logger.info(f"File repair successful: {repaired_file_path}")

        # 4. 업로드된 파일 즉시 정리
        if uploaded_file_path and os.path.exists(uploaded_file_path):
            os.remove(uploaded_file_path)
            logger.info(f"Cleaned up uploaded file: {uploaded_file_path}")

        # 5. 복원된 파일 반환 (백그라운드에서 정리)
        background_tasks.add_task(cleanup_file, str(repaired_file_path))

        # 파일명 생성 (확장자 제거)
        base_filename = Path(file.filename).stem

        return FileResponse(
            path=str(repaired_file_path),
            media_type="audio/m4a",
            filename=f"repaired_{base_filename}.m4a"
        )

    except HTTPException:
        # HTTPException 발생 시 임시 파일 정리
        if uploaded_file_path and os.path.exists(uploaded_file_path):
            try:
                os.remove(uploaded_file_path)
                logger.info(f"Cleaned up: {uploaded_file_path}")
            except Exception as e:
                logger.warning(f"Failed to clean up {uploaded_file_path}: {str(e)}")
        if repaired_file_path and os.path.exists(repaired_file_path):
            try:
                os.remove(repaired_file_path)
                logger.info(f"Cleaned up: {repaired_file_path}")
            except Exception as e:
                logger.warning(f"Failed to clean up {repaired_file_path}: {str(e)}")
        raise

    except Exception as e:
        logger.error(f"Unexpected error: {str(e)}", exc_info=True)

        # 에러 발생 시 임시 파일 정리
        if uploaded_file_path and os.path.exists(uploaded_file_path):
            try:
                os.remove(uploaded_file_path)
            except Exception:
                pass
        if repaired_file_path and os.path.exists(repaired_file_path):
            try:
                os.remove(repaired_file_path)
            except Exception:
                pass

        raise HTTPException(status_code=500, detail=f"Internal server error: {str(e)}")


@app.post("/stt/repair-and-transcribe", dependencies=[Depends(verify_api_key)])
@limiter.limit("30/minute")  # IP당 분당 30회 제한 (같은 와이파이 사용자 고려)
async def repair_and_transcribe(request: Request, file: UploadFile = File(...)):
    """
    손상된 오디오 파일을 복원하고 STT를 수행하는 엔드포인트

    Args:
        file: 오디오 파일 (.m4a 또는 .wav)
              - .wav: 바로 STT 수행
              - .m4a: untrunc로 복원 시도 후 STT 수행 (실패 시 원본으로 STT)

    Returns:
        JSONResponse: STT 결과
    """
    # 파일 확장자 확인
    file_ext = Path(file.filename).suffix.lower()
    if file_ext not in ['.m4a', '.wav']:
        raise HTTPException(
            status_code=400,
            detail=f"Unsupported file format: {file_ext}. Only .m4a and .wav files are supported"
        )

    uploaded_file_path = None
    repaired_file_path = None

    try:
        # 1. 업로드된 파일 저장
        uploaded_file_path = TEMP_DIR / f"uploaded_{file.filename}"
        content = await file.read()
        with open(uploaded_file_path, "wb") as f:
            f.write(content)

        logger.info(f"Saved uploaded file: {uploaded_file_path}")

        # 2. STT를 수행할 파일 결정
        file_to_transcribe = uploaded_file_path
        needs_repair = False

        # .m4a 파일인 경우 untrunc 시도
        if file_ext == '.m4a':
            # 참조 파일 확인
            if not os.path.exists(REFERENCE_M4A_PATH):
                logger.warning(f"Reference m4a file not found at {REFERENCE_M4A_PATH}, skipping repair")
            else:
                # untrunc로 파일 복원 시도
                # ponchio/untrunc는 MP4 컨테이너로 저장하므로 .mp4 확장자 사용
                base_filename = Path(file.filename).stem
                repaired_file_path = TEMP_DIR / f"repaired_{base_filename}.mp4"
                logger.info(f"Attempting to repair m4a file with untrunc")

                repair_success = await repair_m4a_with_untrunc(
                    str(uploaded_file_path),
                    REFERENCE_M4A_PATH,
                    str(repaired_file_path)
                )

                if repair_success:
                    logger.info("File repair successful, using repaired file for STT")
                    file_to_transcribe = repaired_file_path
                    needs_repair = True
                else:
                    logger.warning("File repair failed, using original file for STT (may already be complete)")
                    file_to_transcribe = uploaded_file_path

        # .wav 파일인 경우 바로 STT
        else:
            logger.info("WAV file detected, skipping repair and proceeding to STT")

        # 3. GMS API를 통한 Whisper STT 수행
        transcription_result = await transcribe_with_gms_whisper(str(file_to_transcribe))

        if transcription_result is None:
            raise HTTPException(status_code=500, detail="Failed to transcribe audio")

        # 4. 결과 반환
        return JSONResponse(
            content={
                "success": True,
                "filename": file.filename,
                "file_type": file_ext,
                "repaired": needs_repair,
                "transcription": transcription_result
            }
        )

    except HTTPException:
        raise
    except Exception as e:
        logger.error(f"Unexpected error: {str(e)}", exc_info=True)
        raise HTTPException(status_code=500, detail=f"Internal server error: {str(e)}")

    finally:
        # 5. 임시 파일 정리
        if uploaded_file_path and os.path.exists(uploaded_file_path):
            try:
                os.remove(uploaded_file_path)
                logger.info(f"Cleaned up: {uploaded_file_path}")
            except Exception as e:
                logger.warning(f"Failed to clean up {uploaded_file_path}: {str(e)}")

        if repaired_file_path and os.path.exists(repaired_file_path):
            try:
                os.remove(repaired_file_path)
                logger.info(f"Cleaned up: {repaired_file_path}")
            except Exception as e:
                logger.warning(f"Failed to clean up {repaired_file_path}: {str(e)}")


@app.post("/stt/detect-phishing", dependencies=[Depends(verify_api_key)])
@limiter.limit("60/minute")
async def detect_phishing(request: Request, phishing_request: PhishingDetectionRequest):
    """
    STT 결과 텍스트를 분석하여 보이스 피싱을 탐지하는 엔드포인트

    Args:
        phishing_request: PhishingDetectionRequest
            - text: 분석할 텍스트 (STT 결과)

    Returns:
        JSONResponse: 피싱 탐지 결과
        {
            "success": bool,
            "text": str,
            "phishing_detection": {
                "is_phishing": bool,
                "confidence": float,
                "risk_level": str,
                "reason": str,
                "detected_patterns": list
            }
        }
    """
    try:
        if not phishing_request.text or not phishing_request.text.strip():
            raise HTTPException(
                status_code=400,
                detail="Text field is required and cannot be empty"
            )

        logger.info(f"Received phishing detection request for text: {phishing_request.text[:100]}...")

        # GPT 모델을 사용한 보이스 피싱 탐지
        detection_result = await detect_phishing_with_gpt(phishing_request.text)

        if detection_result is None:
            raise HTTPException(
                status_code=500,
                detail="Failed to analyze text for phishing detection"
            )

        return JSONResponse(
            content={
                "success": True,
                "text": phishing_request.text,
                "phishing_detection": detection_result
            }
        )

    except HTTPException:
        raise
    except Exception as e:
        logger.error(f"Unexpected error: {str(e)}", exc_info=True)
        raise HTTPException(status_code=500, detail=f"Internal server error: {str(e)}")


@app.post("/stt/repair-transcribe-detect", dependencies=[Depends(verify_api_key)])
@limiter.limit("30/minute")
async def repair_transcribe_and_detect(request: Request, file: UploadFile = File(...)):
    """
    손상된 오디오 파일을 복원하고 STT를 수행한 후 보이스 피싱 탐지를 수행하는 엔드포인트

    Args:
        file: 오디오 파일 (.m4a 또는 .wav)
              - .wav: 바로 STT 수행
              - .m4a: untrunc로 복원 시도 후 STT 수행 (실패 시 원본으로 STT)

    Returns:
        JSONResponse: STT 결과 및 피싱 탐지 결과
        {
            "success": bool,
            "filename": str,
            "file_type": str,
            "repaired": bool,
            "transcription": {
                "text": str
            },
            "phishing_detection": {
                "is_phishing": bool,
                "confidence": float,
                "risk_level": str,
                "reason": str,
                "detected_patterns": list
            }
        }
    """
    # 파일 확장자 확인
    file_ext = Path(file.filename).suffix.lower()
    if file_ext not in ['.m4a', '.wav']:
        raise HTTPException(
            status_code=400,
            detail=f"Unsupported file format: {file_ext}. Only .m4a and .wav files are supported"
        )

    uploaded_file_path = None
    repaired_file_path = None

    try:
        # 1. 업로드된 파일 저장
        uploaded_file_path = TEMP_DIR / f"uploaded_{file.filename}"
        content = await file.read()
        with open(uploaded_file_path, "wb") as f:
            f.write(content)

        logger.info(f"Saved uploaded file: {uploaded_file_path}")

        # 2. STT를 수행할 파일 결정
        file_to_transcribe = uploaded_file_path
        needs_repair = False

        # .m4a 파일인 경우 untrunc 시도
        if file_ext == '.m4a':
            # 참조 파일 확인
            if not os.path.exists(REFERENCE_M4A_PATH):
                logger.warning(f"Reference m4a file not found at {REFERENCE_M4A_PATH}, skipping repair")
            else:
                # untrunc로 파일 복원 시도
                base_filename = Path(file.filename).stem
                repaired_file_path = TEMP_DIR / f"repaired_{base_filename}.mp4"
                logger.info(f"Attempting to repair m4a file with untrunc")

                repair_success = await repair_m4a_with_untrunc(
                    str(uploaded_file_path),
                    REFERENCE_M4A_PATH,
                    str(repaired_file_path)
                )

                if repair_success:
                    logger.info("File repair successful, using repaired file for STT")
                    file_to_transcribe = repaired_file_path
                    needs_repair = True
                else:
                    logger.warning("File repair failed, using original file for STT (may already be complete)")
                    file_to_transcribe = uploaded_file_path

        # .wav 파일인 경우 바로 STT
        else:
            logger.info("WAV file detected, skipping repair and proceeding to STT")

        # 3. GMS API를 통한 Whisper STT 수행
        transcription_result = await transcribe_with_gms_whisper(str(file_to_transcribe))

        if transcription_result is None:
            raise HTTPException(status_code=500, detail="Failed to transcribe audio")

        # 4. STT 결과에서 텍스트 추출
        transcribed_text = transcription_result.get("text", "")

        if not transcribed_text or not transcribed_text.strip():
            logger.warning("Transcription resulted in empty text")
            return JSONResponse(
                content={
                    "success": True,
                    "filename": file.filename,
                    "file_type": file_ext,
                    "repaired": needs_repair,
                    "transcription": transcription_result,
                    "phishing_detection": {
                        "is_phishing": False,
                        "confidence": 0.0,
                        "risk_level": "UNKNOWN",
                        "reason": "STT 결과가 비어있어 분석할 수 없습니다.",
                        "detected_patterns": []
                    }
                }
            )

        # 5. 보이스 피싱 탐지 수행
        logger.info("Performing phishing detection on transcribed text")
        detection_result = await detect_phishing_with_gpt(transcribed_text)

        if detection_result is None:
            logger.error("Phishing detection failed")
            detection_result = {
                "is_phishing": False,
                "confidence": 0.0,
                "risk_level": "UNKNOWN",
                "reason": "보이스 피싱 탐지 중 오류가 발생했습니다.",
                "detected_patterns": []
            }

        # 6. 결과 반환
        return JSONResponse(
            content={
                "success": True,
                "filename": file.filename,
                "file_type": file_ext,
                "repaired": needs_repair,
                "transcription": transcription_result,
                "phishing_detection": detection_result
            }
        )

    except HTTPException:
        raise
    except Exception as e:
        logger.error(f"Unexpected error: {str(e)}", exc_info=True)
        raise HTTPException(status_code=500, detail=f"Internal server error: {str(e)}")

    finally:
        # 7. 임시 파일 정리
        if uploaded_file_path and os.path.exists(uploaded_file_path):
            try:
                os.remove(uploaded_file_path)
                logger.info(f"Cleaned up: {uploaded_file_path}")
            except Exception as e:
                logger.warning(f"Failed to clean up {uploaded_file_path}: {str(e)}")

        if repaired_file_path and os.path.exists(repaired_file_path):
            try:
                os.remove(repaired_file_path)
                logger.info(f"Cleaned up: {repaired_file_path}")
            except Exception as e:
                logger.warning(f"Failed to clean up {repaired_file_path}: {str(e)}")


if __name__ == "__main__":
    import uvicorn
    uvicorn.run(app, host="0.0.0.0", port=8000)