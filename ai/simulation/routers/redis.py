from config.redis_config import redis_config
from fastapi import APIRouter

router = APIRouter()

# 실제 Redis 작업을 하는 내부 함수
async def redis_test_logic():
    rd = redis_config()
    rd.set("juice", "orange")  # set
    
    return {
        "data": rd.get("juice")  # get
    }

# 실제 API 엔드포인트
@router.get("/ai/api/v1/redis_test")
async def redis_test():
    res = await redis_test_logic()
    return {
        "res": res,
    }
