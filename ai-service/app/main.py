from fastapi import FastAPI
from contextlib import asynccontextmanager
from app.services.news import start_collector

from app.routers.health import router as health_router
from app.routers.ai import router as ai_router

@asynccontextmanager
async def lifespan(app):
    stop, thread = start_collector()
    try:
        yield
    finally:
        stop.set()


app = FastAPI(
    lifespan=lifespan,
    title="SmartStock Analytical Service",
    version="0.1.0",
    docs_url=None,
    redoc_url=None,
)
app.include_router(health_router)
app.include_router(health_router, prefix="/api/v1")
app.include_router(ai_router, prefix="/api/v1")
