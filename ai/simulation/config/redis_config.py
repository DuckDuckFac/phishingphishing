# config/redis_config.py
import os
from dotenv import load_dotenv
import redis

load_dotenv()

def redis_config():
    # 환경 변수에서 값 읽기 (기본값도 같이 지정해두면 더 안전)
    REDIS_HOST = os.getenv("REDIS_HOST", "localhost")
    REDIS_PORT = int(os.getenv("REDIS_PORT", "6379"))
    REDIS_DATABASE = int(os.getenv("REDIS_DATABASE", "0"))

    try:
        rd = redis.Redis(
            host=REDIS_HOST,
            port=REDIS_PORT,
            db=REDIS_DATABASE,
            decode_responses=True,  # 문자열로 받으면 편함
        )

        # 연결 테스트(선택이지만 있으면 좋음)
        rd.ping()

        return rd

    except redis.RedisError as e:
        # 개발 단계에서는 print, 나중엔 로깅 + 예외 다시 던지기
        print("redis connection failure:", e)
        # 여기서 None 리턴하면 또 같은 문제 → 예외를 그냥 다시 올리는 게 낫다
        raise
