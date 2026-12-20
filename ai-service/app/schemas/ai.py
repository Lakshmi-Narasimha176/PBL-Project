from datetime import date
from typing import Literal

from pydantic import AliasChoices, BaseModel, Field, model_validator


class SupplierQuoteContext(BaseModel):
    supplier_id: int = Field(gt=0)
    supplier_name: str = Field(min_length=1, max_length=150)
    unit_price: float = Field(ge=0)
    available_quantity: float = Field(ge=0)
    lead_time_days: int = Field(ge=1, le=365)
    quote_date: date
    valid_until: date | None = None
    reliability_score: float | None = Field(default=None, ge=0, le=100)
    reliability_sample_size: int | None = Field(default=None, ge=5)
    average_actual_delivery_days: float | None = Field(default=None, ge=0)
    delivery_duration_sample_size: int | None = Field(default=None, ge=1)


class MarketPriceObservation(BaseModel):
    date: date
    price: float = Field(ge=0)


class RegionalMarketObservation(MarketPriceObservation):
    area: str = Field(min_length=1, max_length=120)
    market_name: str = Field(min_length=1, max_length=150)
    source: str = Field(min_length=1, max_length=150)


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
    outstanding_purchase_quantity: float = Field(
        default=0,
        ge=0,
        validation_alias=AliasChoices("outstanding_purchase_quantity", "on_order_quantity"),
    )
    market_price: float | None = Field(default=None, ge=0)
    market_price_date: date | None = None
    market_price_source: str | None = Field(default=None, max_length=150)
    market_area: str | None = Field(default=None, max_length=120)
    market_area_fallback: bool = False
    market_area_fallback_reason: str | None = Field(default=None, max_length=500)
    market_name: str | None = Field(default=None, max_length=150)
    market_price_is_stale: bool = False
    market_price_history: list[MarketPriceObservation] = Field(default_factory=list, max_length=90)
    regional_market_history: list[RegionalMarketObservation] = Field(default_factory=list, max_length=450)
    supplier_quotes: list[SupplierQuoteContext] = Field(default_factory=list, max_length=100)
    supplier_quote_excluded_count: int = Field(default=0, ge=0)
    expiry_risk_quantity: float = Field(default=0, ge=0)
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
    stockout_constrained: bool = False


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
    accuracy_status: Literal["unvalidated_predictive_accuracy"]
    reason: str


class ProcurementRecommendationsRequest(BaseModel):
    news_locality: str | None = Field(default=None, max_length=120)
    products: list[ProductContext] = Field(max_length=500)
    horizon_days: int = Field(default=30, ge=1, le=365)
    available_budget: float | None = Field(default=None, ge=0)
    observations: dict[str, list[DemandObservation]] = Field(default_factory=dict)
    festivals: list["FestivalContext"] = Field(default_factory=list, max_length=100)


class FestivalContext(BaseModel):
    name: str = Field(min_length=1, max_length=150)
    start_date: date
    end_date: date
    demand_uplift: float = Field(ge=0, le=10)
    product_ids: list[int] = Field(default_factory=list, max_length=100)


class NewsSignal(BaseModel):
    headline: str
    url: str
    source: str
    published_at: str
    retrieved_at: str
    category: str
    region: str
    relevance_score: float
    local_match: bool


class ProcurementOpportunity(BaseModel):
    status: Literal["consider_early_purchase", "review", "no_signal"]
    confidence: Literal["low", "medium"]
    reported_regions: list[str]
    producing_regions: list[str] = Field(default_factory=list)
    local_observed_change_percent: float | None
    estimated_transmission_days: int | None
    stock_coverage_days: float | None
    supplier_lead_days: int | None
    evidence: list[str]
    limitations: list[str]


class ProcurementRecommendation(BaseModel):
    opportunity: ProcurementOpportunity | None = None
    news_signals: list[NewsSignal] = Field(default_factory=list)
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
    market_area_fallback: bool = False
    market_area_fallback_reason: str | None = None
    suggested_supplier_id: int | None = None
    suggested_supplier: str | None = None
    supplier_quote_price: float | None = None
    supplier_lead_time_days: int | None = None
    supplier_quote_valid_until: date | None = None
    supplier_reliability_score: float | None = None
    supplier_reliability_sample_size: int | None = None
    forecast_model: str | None = None
    forecast_validation_wape: float | None = None
    forecast_validation_bias: float | None = None
    market_price_forecast: float | None = None
    market_price_change_percent: float | None = None
    market_price_forecast_confidence: Literal["low", "medium"] | None = None
    market_price_timing: Literal[
        "consider_purchase_before_projected_increase", "monitor_for_projected_decline", "no_significant_projected_change",
        "insufficient_recent_market_history",
    ] = "insufficient_recent_market_history"
    supplier_average_actual_delivery_days: float | None = None
    supplier_delivery_duration_sample_size: int | None = None


class ProcurementRecommendationsResponse(BaseModel):
    analyzed_at: str
    recommendations: list[ProcurementRecommendation]


class MarketPricePoint(BaseModel):
    commodity: str = Field(min_length=1, max_length=150)
    market_area: str = Field(min_length=1, max_length=120)
    market_name: str | None = Field(default=None, max_length=150)
    price: float = Field(ge=0)
    min_price: float | None = Field(default=None, ge=0)
    max_price: float | None = Field(default=None, ge=0)
    arrival_quantity: float | None = Field(default=None, ge=0)
    unit: str = Field(min_length=1, max_length=32)
    price_date: date
    source: str = Field(min_length=1, max_length=150)
    source_timestamp: str | None = None
    product_type: Literal["COMMODITY", "PACKAGED"] = "COMMODITY"
    price_definition: str = Field(default="UNSPECIFIED", max_length=64)
    currency: str = Field(default="INR", min_length=3, max_length=3)


class MarketBulletinInput(BaseModel):
    commodity: str = Field(min_length=1, max_length=150)
    market_area: str = Field(min_length=1, max_length=120)
    bulletin_type: str = Field(min_length=1, max_length=40)
    severity: Literal["LOW", "MEDIUM", "HIGH", "CRITICAL", "WARNING", "INFORMATION"] = "MEDIUM"
    arrival_change_percent: float | None = None
    summary: str = Field(min_length=1, max_length=500)


class MarketIntelligenceRequest(BaseModel):
    observations: list[MarketPricePoint] = Field(max_length=5000)
    bulletins: list[MarketBulletinInput] = Field(default_factory=list, max_length=500)
    festivals: list[FestivalContext] = Field(default_factory=list, max_length=100)
    horizon_days: int = Field(default=14, ge=3, le=60)


class UnusualPriceMovement(BaseModel):
    commodity: str
    market_area: str
    market_name: str | None = None
    price_date: date
    observed_price: float
    baseline_price: float
    percent_deviation: float
    z_score: float
    direction: Literal["SPIKE", "DROP"]
    severity: Literal["WARNING", "CRITICAL"]
    source: str
    reason: str


class MarketPricePredictionResult(BaseModel):
    commodity: str
    market_area: str
    market_name: str | None = None
    unit: str
    current_price: float
    predicted_price: float
    predicted_direction: Literal["INCREASE", "DECREASE", "STABLE"]
    predicted_change_percent: float
    estimated_days_to_increase: int | None = None
    expected_increase_date: date | None = None
    increase_window_summary: str
    confidence: Literal["high", "medium", "low"]
    data_sufficiency: Literal["sufficient", "limited", "insufficient"]
    freshness_hours: int
    stale: bool
    latest_price_date: date
    sources: list[str]
    evidence: list[str]
    backtest_directional_accuracy: float | None = None
    backtest_mae_percent: float | None = None
    backtest_windows: int = 0
    accuracy_status: Literal["evaluated_on_history", "unvalidated_insufficient_history"]


class MarketIntelligenceResponse(BaseModel):
    analyzed_at: str
    series_analyzed: int
    anomalies: list[UnusualPriceMovement]
    predictions: list[MarketPricePredictionResult]


ProcurementRecommendationsRequest.model_rebuild()
