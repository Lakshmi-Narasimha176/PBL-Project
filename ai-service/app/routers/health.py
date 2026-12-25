from fastapi import APIRouter

router = APIRouter(tags=["health"])


@router.get("/health")
def health() -> dict[str, object]:
    return {
        "status": "ok",
        "service": "ai-service",
        "supported_capabilities": [
            "inventory-insights",
            "demand-forecast",
            "procurement-recommendations",
            "market-intelligence",
        ],
    }
