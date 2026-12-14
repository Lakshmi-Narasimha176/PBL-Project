from fastapi import APIRouter, Depends

from app.auth import require_internal_token
from app.schemas.ai import (
    DemandForecastRequest,
    DemandForecastResponse,
    InventoryInsightsRequest,
    InventoryInsightsResponse,
    MarketIntelligenceRequest,
    MarketIntelligenceResponse,
    ProcurementRecommendationsRequest,
    ProcurementRecommendationsResponse,
)
from app.services.ai_service import (
    demand_forecast,
    inventory_insights,
    procurement_recommendations,
)
from app.services.market_intelligence import analyze_market_intelligence

router = APIRouter(prefix="/ai", tags=["ai"], dependencies=[Depends(require_internal_token)])


@router.get("/status")
def ai_status() -> dict[str, object]:
    return {
        "status": "ok",
        "supported_capabilities": [
            "inventory-insights",
            "demand-forecast",
            "procurement-recommendations",
            "market-intelligence",
        ],
    }


@router.post("/inventory-insights", response_model=InventoryInsightsResponse)
def get_inventory_insights(request: InventoryInsightsRequest) -> InventoryInsightsResponse:
    return InventoryInsightsResponse(**inventory_insights(request))


@router.post("/demand-forecast", response_model=DemandForecastResponse)
def get_demand_forecast(request: DemandForecastRequest) -> DemandForecastResponse:
    return DemandForecastResponse(**demand_forecast(request))


@router.post("/procurement-recommendations", response_model=ProcurementRecommendationsResponse)
def get_procurement_recommendations(
    request: ProcurementRecommendationsRequest,
) -> ProcurementRecommendationsResponse:
    return ProcurementRecommendationsResponse(
        **procurement_recommendations(request, request.observations)
    )


@router.post("/market-intelligence", response_model=MarketIntelligenceResponse)
def get_market_intelligence(request: MarketIntelligenceRequest) -> MarketIntelligenceResponse:
    return MarketIntelligenceResponse(**analyze_market_intelligence(request))
