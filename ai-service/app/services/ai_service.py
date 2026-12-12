from __future__ import annotations

from datetime import date, datetime, timedelta, timezone
from math import sqrt

import numpy as np
from sklearn.linear_model import LinearRegression

from app.schemas.ai import (
    DemandForecastRequest,
    DemandObservation,
    InventoryInsightsRequest,
    InventoryBatchContext,
    InventoryRisk,
    ProcurementRecommendation,
)
from app.services.capi import evaluate_capi_objective


def inventory_insights(request: InventoryInsightsRequest) -> dict:
    risks: list[InventoryRisk] = []
    low_stock_count = 0
    out_of_stock_count = 0

    today = datetime.now(timezone.utc).date()
    for product in request.products:
        all_observations = _clean_observations(request.observations.get(str(product.product_id), []))
        observations = [entry for entry in all_observations
                        if today - timedelta(days=89) <= entry[0] <= today]
        daily_values = dict(observations)
        daily_window = [daily_values.get(today - timedelta(days=offset), 0.0) for offset in range(30)]
        daily_rate = sum(daily_window) / 30 if observations else None
        coverage = (product.current_stock / daily_rate) if daily_rate and daily_rate > 0 else None
        stockout_date = today + timedelta(days=max(0, int(np.ceil(coverage)))) if coverage is not None else None
        recent_cutoff = today - timedelta(days=90)
        recent_sales = sum(q for day, q in observations if day >= recent_cutoff)
        if not all_observations:
            movement = "unknown"
        elif recent_sales <= 0:
            movement = "non_moving"
        elif coverage is not None and coverage > 90:
            movement = "slow_moving"
        elif coverage is not None and coverage <= 14:
            movement = "fast_moving"
        else:
            movement = "steady"

        expiring_batches = [batch for batch in request.batches.get(str(product.product_id), [])
                            if batch.quantity > 0 and batch.expiry_date <= today + timedelta(days=30)]
        expiry_qty = sum(batch.quantity for batch in expiring_batches)
        expiry_risks = [{
            "batch_number": batch.batch_number,
            "expiry_date": batch.expiry_date,
            "quantity": batch.quantity,
            "days_until_expiry": (batch.expiry_date - today).days,
            "estimated_wastage_quantity": (max(0.0, batch.quantity - (daily_rate or 0.0) * max(0, (batch.expiry_date - today).days))
                                           if daily_rate is not None else None),
        } for batch in expiring_batches]
        estimated_wastage = (product.purchase_price * sum(r["estimated_wastage_quantity"] or 0 for r in expiry_risks)
                             if product.purchase_price is not None else None)
        excess_qty = max(0.0, product.current_stock - daily_rate * 90) if daily_rate is not None else None
        alerts: list[str] = []
        if product.current_stock <= 0:
            risk_type = "out_of_stock"
            out_of_stock_count += 1
        elif product.current_stock <= product.low_stock_threshold:
            risk_type = "approaching_threshold"
            low_stock_count += 1
        else:
            risk_type = "healthy"

        if risk_type in ("out_of_stock", "approaching_threshold"):
            alerts.append("Replenish or verify incoming purchase orders.")
        if stockout_date is not None and stockout_date <= today + timedelta(days=14):
            alerts.append(f"Potential stockout by {stockout_date.isoformat()}.")
        if movement == "non_moving":
            alerts.append("No sales recorded in the last 90 days; review for delisting or promotion.")
        elif movement == "slow_moving":
            alerts.append("Stock exceeds 90 days of recent sales; pause or reduce replenishment.")
        if expiring_batches:
            alerts.append("Prioritize the listed batches for sale or transfer before expiry.")
        if excess_qty is not None and excess_qty > 0:
            alerts.append(f"Review {excess_qty:.2f} {product.unit} above the 90-day demand estimate.")

        risks.append(InventoryRisk(
            product_id=product.product_id,
            product_name=product.product_name,
            sku=product.sku,
            unit=product.unit,
            current_stock=product.current_stock,
            low_stock_threshold=product.low_stock_threshold,
            risk_type=risk_type,
            stock_coverage_days=round(coverage, 2) if coverage is not None else None,
            forecast_demand=round(daily_rate * 30, 4) if daily_rate is not None else None,
            reason=(
                "Stock is at or below zero."
                if risk_type == "out_of_stock"
                else "Stock is at or below the configured low-stock threshold."
                if risk_type == "approaching_threshold"
                else "Stock is above the configured low-stock threshold."
            ),
            confidence="medium" if len(observations) >= 30 else "low",
            data_sufficiency="sufficient" if len(observations) >= 30 else "limited" if observations else "insufficient",
            predicted_stockout_date=stockout_date,
            movement_status=movement,
            excess_quantity=round(excess_qty, 4) if excess_qty is not None else None,
            expiry_risk_quantity=round(expiry_qty, 4),
            estimated_wastage_cost=round(estimated_wastage, 4) if estimated_wastage is not None else None,
            expiry_risks=expiry_risks,
            actionable_alerts=alerts,
        capi_risk_cost=(evaluate_capi_objective(
            quantity=0.0,
            current_stock=product.current_stock,
            forecast_demand=(daily_rate * 30 if daily_rate is not None else None),
            purchase_price=product.purchase_price,
            expiry_risk_quantity=(sum(r["estimated_wastage_quantity"] or 0 for r in expiry_risks)
                                  if all(r["estimated_wastage_quantity"] is not None for r in expiry_risks) else None),
        ).objective_value_j),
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
    ordered = sorted(grouped.items())
    if not ordered:
        return []
    # Sales days with no transactions are zero demand, not missing calendar time.
    filled: list[tuple[date, float]] = []
    cursor = ordered[0][0]
    values = dict(ordered)
    while cursor <= ordered[-1][0]:
        filled.append((cursor, values.get(cursor, 0.0)))
        cursor += timedelta(days=1)
    return filled


def _error_metrics(actual: np.ndarray, predicted: np.ndarray) -> dict[str, float]:
    errors = actual - predicted
    return {
        "mae": float(np.mean(np.abs(errors))),
        "rmse": float(sqrt(float(np.mean(errors ** 2)))),
        "wape": float(np.sum(np.abs(errors)) / max(float(np.sum(np.abs(actual))), 1e-9)),
    }


def demand_forecast(request: DemandForecastRequest) -> dict:
    cutoff = datetime.now(timezone.utc).date()
    observations = [entry for entry in _clean_observations(request.observations) if entry[0] <= cutoff]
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
    holdout_size = min(max(2, request.horizon_days), len(quantities) - 7)
    split = len(quantities) - holdout_size
    train = quantities[:split]
    actual = quantities[split:]
    validation_model = LinearRegression().fit(np.arange(split, dtype=float).reshape(-1, 1), train)
    holdout_days = np.arange(split, len(quantities), dtype=float).reshape(-1, 1)
    holdout_prediction = np.maximum(validation_model.predict(holdout_days), 0.0)
    model_metrics = _error_metrics(actual, holdout_prediction)
    baseline_prediction = np.full(len(actual), float(np.mean(train[-min(7, len(train)):])) if len(train) else 0.0)
    baseline_metrics = _error_metrics(actual, baseline_prediction)

    day_numbers = np.arange(len(observations), dtype=float).reshape(-1, 1)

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
        "uncertainty": f"Chronological holdout RMSE: {model_metrics['rmse']:.4f}",
        "confidence": "medium" if len(observations) >= 30 else "low",
        "data_sufficiency": "sufficient" if len(observations) >= 30 else "limited",
        "model_or_rule": "linear_regression_time_trend",
        "evaluation_metrics": {
            **{key: round(value, 4) for key, value in model_metrics.items()},
            "baseline_mae": round(baseline_metrics["mae"], 4),
            "baseline_rmse": round(baseline_metrics["rmse"], 4),
            "baseline_wape": round(baseline_metrics["wape"], 4),
            "holdout_days": float(holdout_size),
        },
        "reason": (f"Forecast trains on {len(quantities)} chronological daily observations. Evaluation uses the final "
                   f"{holdout_size} days held out from training; baseline is the training-window trailing mean. "
                   "No future observations enter model fitting."),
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
                safety_stock = 0.0
                rmse = forecast["evaluation_metrics"]["rmse"]
                if rmse is not None:
                    safety_stock = rmse * sqrt(lead_time)
                required += safety_stock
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

    return {
        "analyzed_at": datetime.now(timezone.utc).isoformat(),
        "recommendations": recommendations,
    }
