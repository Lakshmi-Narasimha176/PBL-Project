from __future__ import annotations

from datetime import date, datetime, timezone
from math import sqrt

import numpy as np
from sklearn.linear_model import LinearRegression

from app.schemas.ai import (
    DemandForecastRequest,
    DemandObservation,
    InventoryInsightsRequest,
    InventoryRisk,
    ProcurementRecommendation,
)


def inventory_insights(request: InventoryInsightsRequest) -> dict:
    risks: list[InventoryRisk] = []
    low_stock_count = 0
    out_of_stock_count = 0

    for product in request.products:
        if product.current_stock <= 0:
            risk_type = "out_of_stock"
            out_of_stock_count += 1
        elif product.current_stock <= product.low_stock_threshold:
            risk_type = "approaching_threshold"
            low_stock_count += 1
        else:
            risk_type = "healthy"

        risks.append(InventoryRisk(
            product_id=product.product_id,
            product_name=product.product_name,
            sku=product.sku,
            unit=product.unit,
            current_stock=product.current_stock,
            low_stock_threshold=product.low_stock_threshold,
            risk_type=risk_type,
            stock_coverage_days=None,
            forecast_demand=None,
            reason=(
                "Stock is at or below zero."
                if risk_type == "out_of_stock"
                else "Stock is at or below the configured low-stock threshold."
                if risk_type == "approaching_threshold"
                else "Stock is above the configured low-stock threshold."
            ),
            confidence="high",
            data_sufficiency="sufficient",
        ))

    return {
        "analyzed_at": datetime.now(timezone.utc).isoformat(),
        "product_count": len(request.products),
        "low_stock_count": low_stock_count,
        "out_of_stock_count": out_of_stock_count,
        "risks": risks,
    }


def _clean_observations(observations: list[DemandObservation]) -> list[tuple[date, float]]:
    grouped: dict[date, float] = {}
    for observation in observations:
        grouped[observation.date] = grouped.get(observation.date, 0.0) + observation.quantity
    return sorted(grouped.items())


def demand_forecast(request: DemandForecastRequest) -> dict:
    observations = _clean_observations(request.observations)
    if len(observations) < 14:
        recent_average = sum(quantity for _, quantity in observations) / len(observations) if observations else 0.0
        daily = round(recent_average, 4) if observations else 0.0
        return {
            "product_id": request.product.product_id,
            "forecast_horizon_days": request.horizon_days,
            "predicted_daily_quantities": [daily] * request.horizon_days,
            "predicted_total_quantity": round(daily * request.horizon_days, 4),
            "uncertainty": "Insufficient observations for a trained forecast.",
            "confidence": "low",
            "data_sufficiency": "insufficient",
            "model_or_rule": "baseline_recent_average",
            "evaluation_metrics": {"mae": None, "rmse": None, "wape": None},
            "reason": (
                "At least 14 distinct or aggregated daily observations are required for model training. "
                "No sales history was fabricated."
            ),
        }

    quantities = np.array([quantity for _, quantity in observations], dtype=float)
    day_numbers = np.arange(len(observations), dtype=float).reshape(-1, 1)

    model = LinearRegression()
    model.fit(day_numbers, quantities)
    fitted = model.predict(day_numbers)
    residual = quantities - fitted
    mae = float(np.mean(np.abs(residual)))
    rmse = float(sqrt(float(np.mean(residual ** 2))))
    wape = float(mae / max(float(np.mean(quantities)), 1e-9))
    future_days = np.arange(len(observations), len(observations) + request.horizon_days, dtype=float).reshape(-1, 1)
    predictions = np.maximum(model.predict(future_days), 0.0)
    predicted = [round(float(value), 4) for value in predictions]

    return {
        "product_id": request.product.product_id,
        "forecast_horizon_days": request.horizon_days,
        "predicted_daily_quantities": predicted,
        "predicted_total_quantity": round(float(sum(predictions)), 4),
        "uncertainty": f"Training residual RMSE: {rmse:.4f}",
        "confidence": "medium" if len(observations) >= 30 else "low",
        "data_sufficiency": "sufficient" if len(observations) >= 30 else "limited",
        "model_or_rule": "linear_regression_time_trend",
        "evaluation_metrics": {
            "mae": round(mae, 4),
            "rmse": round(rmse, 4),
            "wape": round(wape, 4),
        },
        "reason": "Forecast uses verified aggregated sales history only.",
    }


def procurement_recommendations(request, observations: dict[str, list[DemandObservation]]) -> dict:
    recommendations: list[ProcurementRecommendation] = []
    for product in request.products:
        product_observations = observations.get(str(product.product_id), [])
        forecast = demand_forecast(
            DemandForecastRequest(
                product=product,
                horizon_days=request.horizon_days,
                observations=product_observations,
            )
        )
        daily_demand = (
            forecast["predicted_total_quantity"] / request.horizon_days
            if forecast["data_sufficiency"] != "insufficient"
            else None
        )
        event_factor = product.festival_demand_factor
        event_days_until = product.festival_days_until
        event_duration = min(product.festival_duration_days or 0, request.horizon_days)
        event_is_relevant = (
            daily_demand is not None
            and event_factor is not None
            and event_days_until is not None
            and event_days_until < request.horizon_days
        )
        event_days_in_horizon = (
            min(event_duration, request.horizon_days - event_days_until)
            if event_is_relevant else 0
        )
        forecast_total = forecast["predicted_total_quantity"] if daily_demand is not None else None
        if forecast_total is not None and event_days_in_horizon > 0:
            forecast_total += daily_demand * (event_factor - 1.0) * event_days_in_horizon

        if forecast["data_sufficiency"] == "insufficient":
            suggested = max(product.low_stock_threshold - product.current_stock, 0.0)
            recommendation_type = "insufficient_data" if suggested == 0 else "replenish"
            confidence = "low"
        else:
            lead_time = product.lead_time_days
            if lead_time is None:
                suggested = max(product.low_stock_threshold - product.current_stock, 0.0)
                recommendation_type = "insufficient_data" if suggested == 0 else "replenish"
                confidence = "low"
            else:
                required = daily_demand * lead_time
                event_days_in_lead_time = (
                    min(event_duration, lead_time - event_days_until)
                    if event_is_relevant and event_days_until < lead_time else 0
                )
                if event_days_in_lead_time > 0:
                    required += daily_demand * (event_factor - 1.0) * event_days_in_lead_time
                suggested = max(required - product.current_stock, 0.0)
                recommendation_type = "replenish" if suggested > 0 else "no_action"
                confidence = forecast["confidence"]

        if suggested is not None and product.budget is not None and product.purchase_price is not None and product.purchase_price > 0:
            affordable = product.budget / product.purchase_price
            if suggested > affordable:
                suggested = max(affordable, 0.0)
                recommendation_type = "budget_constrained"
        elif product.current_stock <= 0:
            recommendation_type = "stockout_risk"

        reason = (
            f"Historical {product.festival_calendar_event} sales indicate an event-period uplift of "
            f"{((event_factor - 1.0) * 100):.1f}%; this forecast accounts for the configured event dates. "
            if event_is_relevant and event_days_in_horizon > 0
            else ""
        ) + (
            "Available purchasing budget constrains the suggested procurement quantity to affordable limits."
            if recommendation_type == "budget_constrained"
            else "Current stock is at or below zero, indicating critical stockout risk."
            if recommendation_type == "stockout_risk"
            else "Sales history is insufficient for demand-based procurement. "
            "A threshold-only quantity is used only when the threshold is above current stock."
            if forecast["data_sufficiency"] == "insufficient"
            else "No replenishment is suggested by the available demand and lead-time context."
            if recommendation_type == "no_action"
            else "Lead-time demand exceeds current stock."
            if recommendation_type == "replenish"
            else "Insufficient lead-time or demand context is available."
        )
        if event_is_relevant and product.festival_confidence == "low":
            confidence = "low"

        recommendations.append(ProcurementRecommendation(
            product_id=product.product_id,
            recommendation_type=recommendation_type,
            current_stock=product.current_stock,
            forecast_demand=round(forecast_total, 4) if forecast_total is not None else None,
            suggested_quantity=round(suggested, 4) if suggested is not None else None,
            reason=reason,
            confidence=confidence,
            data_sufficiency=forecast["data_sufficiency"],
            model_or_rule=(
                "fixed_reorder_threshold"
                if forecast["data_sufficiency"] == "insufficient"
                else forecast["model_or_rule"] + "_plus_lead_time"
            ),
        ))

    return {
        "analyzed_at": datetime.now(timezone.utc).isoformat(),
        "recommendations": recommendations,
    }
