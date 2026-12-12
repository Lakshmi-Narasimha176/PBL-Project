from datetime import date
from typing import Literal

from pydantic import BaseModel, Field, model_validator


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
    festival_calendar_event: str | None = Field(default=None, min_length=1, max_length=120)
    festival_demand_factor: float | None = Field(default=None, ge=0.1, le=10)
    festival_days_until: int | None = Field(default=None, ge=0, le=365)
    festival_duration_days: int | None = Field(default=None, ge=1, le=91)
    festival_confidence: Literal["low", "medium", "high"] | None = None

    @model_validator(mode="after")
    def validate_festival_context(self):
        context = (self.festival_calendar_event, self.festival_demand_factor,
                   self.festival_days_until, self.festival_duration_days, self.festival_confidence)
        if any(value is not None for value in context) and any(value is None for value in context):
            raise ValueError("Festival context requires event name, factor, days until, and duration together.")
        return self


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
    reason: str


class ProcurementRecommendationsRequest(BaseModel):
    products: list[ProductContext] = Field(max_length=500)
    horizon_days: int = Field(default=30, ge=1, le=365)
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
