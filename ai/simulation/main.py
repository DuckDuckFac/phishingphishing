"""FastAPI 앱 엔트리포인트.

책임:
- CORS 등 글로벌 미들웨어 설정
- 라우터 등록(비즈니스 로직은 routers/ 및 services/에 위치)
- 개발용 uvicorn 실행 진입점 제공
"""

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware
from config.app_config import HOST, PORT, CORS_ORIGINS
from routers.simulation import router as simulation_router
from routers.redis import router as redis_router


app = FastAPI(title="Phishing Simulation API")

# 전역 미들웨어(CORS 등) 설정
app.add_middleware(
    CORSMiddleware,
    allow_origins=CORS_ORIGINS,
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

# 시뮬레이션 API 라우터 등록
app.include_router(simulation_router)
app.include_router(redis_router)


# Health check endpoint for container orchestration
@app.get("/health")
async def health_check():
    """Health check endpoint for monitoring and load balancers."""
    return {"status": "healthy", "service": "phishing-simulation-api"}


if __name__ == "__main__":
    import uvicorn

    # 개발 편의를 위한 reload=True 실행
    uvicorn.run("main:app", host=HOST, port=PORT, reload=True)


