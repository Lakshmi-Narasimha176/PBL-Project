from datetime import date
from typing import Literal

from pydantic import BaseModel, Field


class ProductContext(BaseModel):
    product_id: int = Field(gt=0)
    product_name: str = Field(min_length=1, max_length=150)
    sku: str | None = Field(default=None, max_length=100)
    unit: str = Field(min_length=1, max_length=32)
    current_stock: float = Field(ge=0)
    on_order_quantity: float = Field(default=0, ge=0)
    low_stock_threshold: float = Field(ge=0)
    purchase_price: float | None = Field(default=None, ge=0)
    lead_time_days: int | None = Field(default=None, ge=1, le=365)
    budget: float | None = Field(default=None, ge=0)


class DemandObservation(BaseModel):
    date: date
    quantity: float = Field(ge=0)


class InventoryInsightsRequest(BaseModel):
    products: list[ProductContext] = Field(max_length=500)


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
    evaluation_metrics: dict[str, float | None]
    accuracy_status: Literal["unvalidated_predictive_accuracy"]
    reason: str


class ProcurementRecommendationsRequest(BaseModel):
    products: list[ProductContext] = Field(max_length=500)
    horizon_days: int = Field(default=30, ge=1, le=365)
    available_budget: float | None = Field(default=None, ge=0)
    observations: dict[str, list[DemandObservation]] = Field(default_factory=dict)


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


class ProcurementRecommendationsResponse(BaseModel):
    analyzed_at: str
    recommendations: list[ProcurementRecommendation]
