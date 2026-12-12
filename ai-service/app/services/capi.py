from __future__ import annotations

from dataclasses import dataclass, field
from typing import Any


@dataclass
class CapiObjectiveWeights:
    """Configurable weights for CAPI optimization objective:
    Minimize J = alpha * Cp + beta * Ch + gamma * Cs + delta * Cw
    """
    alpha: float = 1.0   # Procurement cost weight
    beta: float = 0.15   # Holding cost weight
    gamma: float = 1.5   # Stockout & lost-sales cost weight
    delta: float = 0.5   # Expiry & wastage cost weight


@dataclass
class CapiCostBreakdown:
    procurement_cost: float | None = None
    holding_cost: float | None = None
    stockout_cost: float | None = None
    wastage_cost: float | None = None
    objective_value_j: float | None = None
    assumptions: list[str] = field(default_factory=list)


def evaluate_capi_objective(
    quantity: float,
    current_stock: float,
    forecast_demand: float | None,
    purchase_price: float | None,
    weights: CapiObjectiveWeights | None = None,
    holding_rate: float = 0.05,
    margin_rate: float = 0.20,
    expiry_risk_quantity: float | None = None,
) -> CapiCostBreakdown:
    """Calculates CAPI cost breakdown transparently.
    If unit prices or demand are unavailable, costs are reported as None rather than fabricated.
    """
    w = weights or CapiObjectiveWeights()
    breakdown = CapiCostBreakdown()

    if purchase_price is None or purchase_price <= 0:
        breakdown.assumptions.append("Purchase price is unavailable; procurement cost cannot be optimized.")
        return breakdown

    # Cp: Direct procurement cost
    cp = purchase_price * quantity
    breakdown.procurement_cost = round(cp, 4)

    # Ch: Inventory holding cost
    unit_holding_cost = purchase_price * holding_rate
    post_order_stock = current_stock + quantity
    ch = unit_holding_cost * post_order_stock
    breakdown.holding_cost = round(ch, 4)

    if forecast_demand is not None:
        # Cs: Stockout cost for expected unmet demand
        unmet_demand = max(forecast_demand - post_order_stock, 0.0)
        unit_lost_sale_penalty = purchase_price * (1.0 + margin_rate)
        cs = unit_lost_sale_penalty * unmet_demand
        breakdown.stockout_cost = round(cs, 4)

        if expiry_risk_quantity is None:
            cw = 0.0
            breakdown.assumptions.append(
                "Expiry risk quantity is unavailable; wastage cost is reported as zero without a verified batch risk."
            )
        else:
            cw = purchase_price * max(expiry_risk_quantity, 0.0)
        breakdown.wastage_cost = round(cw, 4)

        # Objective J = alpha * Cp + beta * Ch + gamma * Cs + delta * Cw
        j = (w.alpha * cp) + (w.beta * ch) + (w.gamma * cs) + (w.delta * cw)
        breakdown.objective_value_j = round(j, 4)
    else:
        breakdown.assumptions.append("Forecast demand is unavailable; stockout cost cannot be calculated.")

    return breakdown


@dataclass
class BaselineComparison:
    fixed_threshold_quantity: float
    velocity_lead_time_quantity: float | None
    capi_recommended_quantity: float
    comparison_notes: str


@dataclass
class ContextAwareExtensionPoints:
    """Extension points for future context sources.
    Keeps external context cleanly decoupled from verified internal records.
    """
    local_market_price: float | None = None
    seasonal_index: float | None = None
    festival_calendar_event: str | None = None
    festival_demand_factor: float | None = None
    weather_condition: str | None = None
    weather_impact_factor: float | None = None
    supplier_lead_time_days: int | None = None
    supplier_reliability_score: float | None = None
    shelf_life_days: int | None = None
    expiry_risk_factor: float | None = None
    available_working_capital: float | None = None

    def to_dict(self) -> dict[str, Any]:
        return {
            "local_market_price": self.local_market_price,
            "seasonal_index": self.seasonal_index,
            "festival_calendar_event": self.festival_calendar_event,
            "festival_demand_factor": self.festival_demand_factor,
            "weather_condition": self.weather_condition,
            "weather_impact_factor": self.weather_impact_factor,
            "supplier_lead_time_days": self.supplier_lead_time_days,
            "supplier_reliability_score": self.supplier_reliability_score,
            "shelf_life_days": self.shelf_life_days,
            "expiry_risk_factor": self.expiry_risk_factor,
            "available_working_capital": self.available_working_capital,
        }
