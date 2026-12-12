from datetime import date
from typing import Literal

from pydantic import BaseModel, Field


class ProductContext(BaseModel):
    product_id: int = Field(gt=0)
    product_name: str = Field(min_length=1, max_length=150)
    sku: str | None = Field(default=None, max_length=100)
    unit: str = Field(min_length=1, max_length=32)
    current_stock: float = Field(ge=0)
    low_stock_threshold: float = Field(ge=0)
    purchase_price: float | None = Field(default=None, ge=0)
    lead_time_days: int | None = Field(default=None, ge=1, le=365)
    budget: float | None = Field(default=None, ge=0)
    outstanding_purchase_quantity: float = Field(default=0, ge=0)
    market_price: float | None = Field(default=None, ge=0)
    market_price_date: date | None = None
    market_price_source: str | None = Field(default=None, max_length=150)
    market_area: str | None = Field(default=None, max_length=120)
    market_name: str | None = Field(default=None, max_length=150)
    market_price_is_stale: bool = False
    expiry_risk_quantity: float = Field(default=0, ge=0)


class DemandObservation(BaseModel):
    date: date
    quantity: float = Field(ge=0)


class InventoryBatchContext(BaseModel):
    batch_number: str | None = Field(default=None, max_length=100)
    expiry_date: date
    quantity: float = Field(ge=0)


class InventoryInsightsRequest(BaseModel):
    products: list[ProductContext] = Field(max_length=500)
    observations: dict[str, list[DemandObservation]] = Field(default_factory=dict)
    batches: dict[str, list[InventoryBatchContext]] = Field(default_factory=dict)


class InventoryRisk(BaseModel):
    product_id: int
    product_name: str
    sku: str | None
    unit: str
    current_stock: float
    low_stock_threshold: float
    risk_type: Literal["out_of_stock", "approaching_threshold", "healthy", "insufficient_data"]
    stock_coverage_days: float | None = None
    forecast_demand: float | None = None
    reason: str
    confidence: Literal["high", "medium", "low"]
    data_sufficiency: Literal["sufficient", "limited", "insufficient"]
    predicted_stockout_date: date | None = None
    movement_status: Literal["fast_moving", "steady", "slow_moving", "non_moving", "unknown"] = "unknown"
    excess_quantity: float | None = None
    expiry_risk_quantity: float = 0
    estimated_wastage_cost: float | None = None
    expiry_risks: list[dict] = Field(default_factory=list)
    actionable_alerts: list[str] = Field(default_factory=list)
    capi_risk_cost: float | None = None


class InventoryInsightsResponse(BaseModel):
    analyzed_at: str
    product_count: int
    low_stock_count: int
    out_of_stock_count: int
    risks: list[InventoryRisk]


class DemandForecastRequest(BaseModel):
    product: ProductContext
    horizon_days: int = Field(default=30, ge=1, le=365)
    observations: list[DemandObservation] = Field(default_factory=list, max_length=3650)


class DemandForecastResponse(BaseModel):
    product_id: int
    forecast_horizon_days: int
    predicted_daily_quantities: list[float]
    predicted_total_quantity: float
    uncertainty: str
    confidence: Literal["high", "medium", "low"]
    data_sufficiency: Literal["sufficient", "limited", "insufficient"]
    model_or_rule: str
    evaluation_metrics: dict[str, float | None | dict[str, float | None]]
    reason: str


class ProcurementRecommendationsRequest(BaseModel):
    products: list[ProductContext] = Field(max_length=500)
    horizon_days: int = Field(default=30, ge=1, le=365)
    observations: dict[str, list[DemandObservation]] = Field(default_factory=dict)
    festivals: list["FestivalContext"] = Field(default_factory=list, max_length=100)


class FestivalContext(BaseModel):
    name: str = Field(min_length=1, max_length=150)
    start_date: date
    end_date: date
    demand_uplift: float = Field(ge=0, le=10)


class ProcurementRecommendation(BaseModel):
    product_id: int
    recommendation_type: Literal[
        "replenish",
        "no_action",
        "insufficient_data",
        "stockout_risk",
        "excess_stock",
        "budget_constrained",
    ]
    current_stock: float
    forecast_demand: float | None
    suggested_quantity: float | None
    reason: str
    confidence: Literal["high", "medium", "low"]
    data_sufficiency: Literal["sufficient", "limited", "insufficient"]
    model_or_rule: str
    expected_cost: float | None = None
    stock_coverage_days: float | None = None
    capi_objective_value: float | None = None
    suggested_market: str | None = None


class ProcurementRecommendationsResponse(BaseModel):
    analyzed_at: str
    recommendations: list[ProcurementRecommendation]


ProcurementRecommendationsRequest.model_rebuild()
