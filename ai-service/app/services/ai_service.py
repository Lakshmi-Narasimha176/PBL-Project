from __future__ import annotations

from datetime import date, datetime, timezone
from decimal import Decimal, ROUND_DOWN
from math import ceil, sqrt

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
    if not grouped:
        return []
    first_day, last_day = min(grouped), max(grouped)
    return [
        (day, grouped.get(day, 0.0))
        for day in (first_day.fromordinal(value) for value in range(first_day.toordinal(), last_day.toordinal() + 1))
    ]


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
            "accuracy_status": "unvalidated_predictive_accuracy",
            "reason": (
                "At least 14 distinct or aggregated daily observations are required for model training. "
                "No sales history was fabricated."
            ),
        }

    quantities = np.array([quantity for _, quantity in observations], dtype=float)
    day_numbers = np.arange(len(observations), dtype=float).reshape(-1, 1)

    test_size = max(2, ceil(len(quantities) * 0.2))
    split_index = len(quantities) - test_size
    train_days = day_numbers[:split_index]
    train_quantities = quantities[:split_index]
    test_days = day_numbers[split_index:]
    actual = quantities[split_index:]

    evaluation_model = LinearRegression()
    evaluation_model.fit(train_days, train_quantities)
    held_out = np.maximum(evaluation_model.predict(test_days), 0.0)
    baseline = np.full(len(actual), float(np.mean(train_quantities)))
    absolute_errors = np.abs(actual - held_out)
    mae = float(np.mean(absolute_errors))
    rmse = float(sqrt(float(np.mean((actual - held_out) ** 2))))
    wape = float(np.sum(absolute_errors) / max(float(np.sum(actual)), 1e-9))
    baseline_mae = float(np.mean(np.abs(actual - baseline)))
    baseline_rmse = float(sqrt(float(np.mean((actual - baseline) ** 2))))

    model = LinearRegression()
    model.fit(day_numbers, quantities)
    future_days = np.arange(len(observations), len(observations) + request.horizon_days, dtype=float).reshape(-1, 1)
    predictions = np.maximum(model.predict(future_days), 0.0)
    predicted = [round(float(value), 4) for value in predictions]

    return {
        "product_id": request.product.product_id,
        "forecast_horizon_days": request.horizon_days,
        "predicted_daily_quantities": predicted,
        "predicted_total_quantity": round(float(sum(predictions)), 4),
        "uncertainty": f"Chronological holdout RMSE: {rmse:.4f}",
        "confidence": "medium" if len(observations) >= 30 else "low",
        "data_sufficiency": "sufficient" if len(observations) >= 30 else "limited",
        "model_or_rule": "linear_regression_time_trend",
        "evaluation_metrics": {
            "mae": round(mae, 4),
            "rmse": round(rmse, 4),
            "wape": round(wape, 4),
            "baseline_mae": round(baseline_mae, 4),
            "baseline_rmse": round(baseline_rmse, 4),
        },
        "accuracy_status": "unvalidated_predictive_accuracy",
        "reason": (
            f"Forecast uses aggregated daily sales history. Metrics use the final {test_size} "
            "chronological observations as a holdout; a training-mean baseline is reported for comparison."
        ),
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

        if forecast["data_sufficiency"] == "insufficient":
            suggested = max(
                product.low_stock_threshold - product.current_stock - product.on_order_quantity,
                0.0,
            )
            recommendation_type = "insufficient_data" if suggested == 0 else "replenish"
            confidence = "low"
        else:
            lead_time = product.lead_time_days
            if lead_time is None:
                suggested = max(
                    product.low_stock_threshold - product.current_stock - product.on_order_quantity,
                    0.0,
                )
                recommendation_type = "insufficient_data" if suggested == 0 else "replenish"
                confidence = "low"
            else:
                required = daily_demand * lead_time
                safety_stock = 0.0
                rmse = forecast["evaluation_metrics"]["rmse"]
                if rmse is not None:
                    safety_stock = rmse * sqrt(lead_time)
                required += safety_stock
                suggested = max(
                    required - product.current_stock - product.on_order_quantity,
                    0.0,
                )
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
            "Available purchasing budget constrains the suggested procurement quantity to affordable limits."
            if recommendation_type == "budget_constrained"
            else "Current stock is at or below zero, indicating critical stockout risk."
            if recommendation_type == "stockout_risk"
            else "Sales history is insufficient for demand-based procurement. "
            "A threshold-only quantity is used only when the threshold is above current stock."
            if forecast["data_sufficiency"] == "insufficient"
            else "No replenishment is suggested by the available demand and lead-time context."
            if recommendation_type == "no_action"
            else "Lead-time demand and forecast residual safety stock exceed current stock."
            if recommendation_type == "replenish"
            else "Insufficient lead-time or demand context is available."
        )
        if product.on_order_quantity > 0:
            reason += (
                f" Open orders of {product.on_order_quantity:g} {product.unit} are deducted "
                "from the replenishment need."
            )

        recommendations.append(ProcurementRecommendation(
            product_id=product.product_id,
            recommendation_type=recommendation_type,
            current_stock=product.current_stock,
            forecast_demand=round(daily_demand * request.horizon_days, 4) if daily_demand is not None else None,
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

    result = {
        "analyzed_at": datetime.now(timezone.utc).isoformat(),
        "recommendations": recommendations,
    }
    if request.available_budget is not None:
        products_by_id = {product.product_id: product for product in request.products}
        candidates = [
            recommendation for recommendation in recommendations
            if recommendation.suggested_quantity is not None and recommendation.suggested_quantity > 0
        ]
        candidates.sort(key=lambda recommendation: (
            0 if recommendation.current_stock <= 0 else 1,
            recommendation.current_stock / max(
                products_by_id[recommendation.product_id].low_stock_threshold,
                1.0,
            ),
            recommendation.product_id,
        ))

        remaining_budget = Decimal(str(request.available_budget))
        for recommendation in candidates:
            product = products_by_id[recommendation.product_id]
            price = product.purchase_price
            if price is None or price <= 0:
                recommendation.suggested_quantity = 0.0
                recommendation.recommendation_type = "budget_constrained"
                recommendation.reason = (
                    "The shop-wide budget cannot be enforced because this product has no valid purchase price; "
                    "no quantity is recommended."
                )
                continue

            proposed = Decimal(str(recommendation.suggested_quantity))
            unit_price = Decimal(str(price))
            affordable = (remaining_budget / unit_price).quantize(
                Decimal("0.0001"),
                rounding=ROUND_DOWN,
            )
            allocated = min(proposed, affordable)
            if allocated < proposed:
                recommendation.recommendation_type = "budget_constrained"
                recommendation.reason = (
                    "The recommendation is prioritized within the shop-wide purchasing budget; "
                    f"{allocated:g} {product.unit} is affordable at the recorded unit cost."
                )
                if product.on_order_quantity > 0:
                    recommendation.reason += (
                        f" Open orders of {product.on_order_quantity:g} {product.unit} are already deducted."
                    )
            recommendation.suggested_quantity = float(allocated)
            remaining_budget -= allocated * unit_price
    return result
