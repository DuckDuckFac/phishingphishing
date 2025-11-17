from fastapi import FastAPI, File, UploadFile, HTTPException
from fastapi.responses import JSONResponse
import os
import tempfile
import subprocess
import httpx
from pathlib import Path
import logging
from typing import Optional
from dotenv import load_dotenv

# 환경 변수 로드
load_dotenv()

# 로깅 설정
logging.basicConfig(level=logging.INFO)
logger = logging.getLogger(__name__)

app = FastAPI(
    title="M4A STT Service",
    description="안드로이드에서 받은 손상된 .m4a 파일을 복원하고 STT를 수행하는 서비스",
    version="1.0.0"
)

# 스크립트 디렉토리 (main.py가 있는 위치)
SCRIPT_DIR = Path(__file__).parent.absolute()

# 환경 변수
STT_API_KEY = os.getenv("STT_API_KEY")
STT_API_URL = os.getenv("STT_API_URL", "https://gms.ssafy.io/gmsapi/api.openai.com/v1/audio/transcriptions")
# 스크립트 디렉토리 기준 상대 경로 (어디서 실행해도 동일하게 동작)
REFERENCE_M4A_PATH = os.getenv("REFERENCE_M4A_PATH", str(SCRIPT_DIR / "reference.m4a"))

# 임시 파일 저장 디렉토리 (스크립트 디렉토리 기준)
TEMP_DIR = SCRIPT_DIR / "temp"
TEMP_DIR.mkdir(exist_ok=True)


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
    try:
        logger.info(f"Repairing {corrupted_file_path} with reference {reference_file_path}")

        # untrunc 실행: untrunc [reference_file] [corrupted_file] -o [output_file]
        # 또는 untrunc -r [reference_file] [corrupted_file]
        # untrunc 버전에 따라 명령어가 다를 수 있음

        # 최신 버전의 untrunc 사용 (출력 파일 지정)
        result = subprocess.run(
            ["untrunc", "-r", reference_file_path, corrupted_file_path, "-o", output_file_path],
            capture_output=True,
            text=True,
            timeout=300  # 5분 타임아웃
        )

        if result.returncode != 0:
            logger.error(f"Untrunc failed: {result.stderr}")
            return False

        # 복원된 파일이 생성되었는지 확인
        if not os.path.exists(output_file_path):
            logger.error(f"Repaired file not found at {output_file_path}")
            return False

        logger.info(f"Successfully repaired file: {output_file_path}")
        return True

    except subprocess.TimeoutExpired:
        logger.error("Untrunc process timed out")
        return False
    except Exception as e:
        logger.error(f"Error during file repair: {str(e)}")
        return False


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
                files = {
                    "file": (os.path.basename(audio_file_path), audio_file, "audio/m4a"),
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


@app.get("/")
async def root():
    """서버 상태 확인"""
    return {
        "service": "M4A STT Service",
        "status": "running",
        "version": "1.0.0"
    }


@app.get("/health")
async def health_check():
    """헬스 체크 엔드포인트"""
    return {
        "status": "healthy",
        "stt_api_configured": STT_API_KEY is not None,
        "reference_file_exists": os.path.exists(REFERENCE_M4A_PATH)
    }


@app.post("/stt/repair-and-transcribe")
async def repair_and_transcribe(file: UploadFile = File(...)):
    """
    손상된 .m4a 파일을 복원하고 STT를 수행하는 엔드포인트

    Args:
        file: 손상된 .m4a 파일

    Returns:
        JSONResponse: STT 결과
    """
    # 파일 확장자 확인
    if not file.filename.endswith('.m4a'):
        raise HTTPException(status_code=400, detail="Only .m4a files are supported")

    corrupted_file_path = None
    repaired_file_path = None

    try:
        # 1. 업로드된 파일 저장
        corrupted_file_path = TEMP_DIR / f"corrupted_{file.filename}"
        with open(corrupted_file_path, "wb") as f:
            content = await file.read()
            f.write(content)

        logger.info(f"Saved corrupted file: {corrupted_file_path}")

        # 2. 참조 파일 확인
        if not os.path.exists(REFERENCE_M4A_PATH):
            raise HTTPException(
                status_code=500,
                detail=f"Reference m4a file not found at {REFERENCE_M4A_PATH}"
            )

        # 3. untrunc로 파일 복원
        repaired_file_path = TEMP_DIR / f"repaired_{file.filename}"
        repair_success = await repair_m4a_with_untrunc(
            str(corrupted_file_path),
            REFERENCE_M4A_PATH,
            str(repaired_file_path)
        )

        if not repair_success:
            raise HTTPException(status_code=500, detail="Failed to repair m4a file")

        # 4. GMS API를 통한 Whisper STT 수행
        transcription_result = await transcribe_with_gms_whisper(str(repaired_file_path))

        if transcription_result is None:
            raise HTTPException(status_code=500, detail="Failed to transcribe audio")

        # 5. 결과 반환
        return JSONResponse(
            content={
                "success": True,
                "filename": file.filename,
                "transcription": transcription_result
            }
        )

    except HTTPException:
        raise
    except Exception as e:
        logger.error(f"Unexpected error: {str(e)}", exc_info=True)
        raise HTTPException(status_code=500, detail=f"Internal server error: {str(e)}")

    finally:
        # 6. 임시 파일 정리
        if corrupted_file_path and os.path.exists(corrupted_file_path):
            try:
                os.remove(corrupted_file_path)
                logger.info(f"Cleaned up: {corrupted_file_path}")
            except Exception as e:
                logger.warning(f"Failed to clean up {corrupted_file_path}: {str(e)}")

        if repaired_file_path and os.path.exists(repaired_file_path):
            try:
                os.remove(repaired_file_path)
                logger.info(f"Cleaned up: {repaired_file_path}")
            except Exception as e:
                logger.warning(f"Failed to clean up {repaired_file_path}: {str(e)}")


if __name__ == "__main__":
    import uvicorn
    uvicorn.run(app, host="0.0.0.0", port=8000)