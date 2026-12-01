from fastapi import FastAPI

from app.routers.health import router as health_router
from app.routers.ai import router as ai_router

app = FastAPI(
    title="SmartStock Analytical Service",
    version="0.1.0",
    docs_url=None,
    redoc_url=None,
)
app.include_router(health_router)
app.include_router(health_router, prefix="/api/v1")
app.include_router(ai_router, prefix="/api/v1")
