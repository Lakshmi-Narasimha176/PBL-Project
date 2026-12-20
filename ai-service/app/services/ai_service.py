from __future__ import annotations

from datetime import date, datetime, timedelta, timezone
from math import ceil, sqrt

import numpy as np
from sklearn.linear_model import LinearRegression

from app.schemas.ai import (
    DemandForecastRequest,
    DemandObservation,
    InventoryInsightsRequest,
    InventoryBatchContext,
    InventoryRisk,
    ProcurementRecommendation,
    FestivalContext,
)
from app.services.capi import evaluate_capi_objective
from app.services.market_price import forecast_market_price
from app.services.news import relevant_news
from app.services.opportunity import assess_opportunity


def inventory_insights(request: InventoryInsightsRequest) -> dict:
    risks: list[InventoryRisk] = []
    low_stock_count = 0
    out_of_stock_count = 0

    today = datetime.now(timezone.utc).date()
    for product in request.products:
        all_observations = _clean_forecast_observations(request.observations.get(str(product.product_id), []))
        observations = [entry for entry in all_observations
                        if today - timedelta(days=89) <= entry[0] <= today]
        daily_values = {day: (quantity, stockout) for day, quantity, stockout in observations}
        window = [daily_values.get(today - timedelta(days=offset), (0.0, False)) for offset in range(30)]
        known_window = [quantity for quantity, stockout in window if not stockout]
        daily_rate = sum(known_window) / len(known_window) if observations and known_window else None
        coverage = (product.current_stock / daily_rate) if daily_rate and daily_rate > 0 else None
        stockout_date = today + timedelta(days=max(0, int(np.ceil(coverage)))) if coverage is not None else None
        recent_cutoff = today - timedelta(days=90)
        known_observations = [(day, q) for day, q, stockout in observations if not stockout]
        recent_sales = sum(q for day, q in known_observations if day >= recent_cutoff)
        if not known_observations:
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
            confidence="medium" if len(known_observations) >= 30 else "low",
            data_sufficiency="sufficient" if len(known_observations) >= 30 else "limited" if known_observations else "insufficient",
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


def _clean_forecast_observations(
    observations: list[DemandObservation],
) -> list[tuple[date, float, bool]]:
    grouped: dict[date, tuple[float, bool]] = {}
    for observation in observations:
        quantity, stockout = grouped.get(observation.date, (0.0, False))
        grouped[observation.date] = (
            quantity + observation.quantity,
            stockout or observation.stockout_constrained,
        )
    if not grouped:
        return []
    filled: list[tuple[date, float, bool]] = []
    cursor = min(grouped)
    end = max(grouped)
    while cursor <= end:
        quantity, stockout = grouped.get(cursor, (0.0, False))
        filled.append((cursor, quantity, stockout))
        cursor += timedelta(days=1)
    return filled


def _error_metrics(actual: np.ndarray, predicted: np.ndarray) -> dict[str, float]:
    errors = actual - predicted
    total_actual = max(float(np.sum(np.abs(actual))), 1e-9)
    return {
        "mae": float(np.mean(np.abs(errors))),
        "rmse": float(sqrt(float(np.mean(errors ** 2)))),
        "wape": float(np.sum(np.abs(errors)) / total_actual),
        "bias": float(np.sum(predicted - actual) / total_actual),
    }


def _forecast_candidate(
    model_name: str,
    train_values: np.ndarray,
    train_stockouts: np.ndarray,
    horizon_days: int,
) -> np.ndarray:
    observed = np.flatnonzero(~train_stockouts)
    if not len(observed):
        return np.zeros(horizon_days, dtype=float)
    timeline = np.arange(len(train_values), dtype=float)
    recent_indices = np.flatnonzero(~train_stockouts[-7:])
    if len(recent_indices):
        recent_values = train_values[-7:][recent_indices]
    else:
        recent_values = train_values[observed[-min(7, len(observed)):]]
    trailing_mean = float(np.mean(recent_values))

    if model_name == "trailing_7_day_mean":
        return np.full(horizon_days, trailing_mean, dtype=float)
    if model_name == "weekly_seasonal_naive":
        predictions = []
        for target_index in range(len(train_values), len(train_values) + horizon_days):
            same_weekday = observed[(observed % 7) == (target_index % 7)]
            predictions.append(float(train_values[same_weekday[-1]]) if len(same_weekday) else trailing_mean)
        return np.maximum(np.asarray(predictions, dtype=float), 0.0)
    if model_name == "linear_regression_time_trend":
        fitted = LinearRegression().fit(timeline[observed].reshape(-1, 1), train_values[observed])
        future = np.arange(len(train_values), len(train_values) + horizon_days, dtype=float).reshape(-1, 1)
        return np.maximum(fitted.predict(future), 0.0)
    raise ValueError(f"Unsupported forecast candidate: {model_name}")


def _chronological_model_validation(
    quantities: np.ndarray,
    stockouts: np.ndarray,
) -> tuple[dict[str, dict[str, float]], int]:
    horizon = 7
    if len(quantities) < 3 * horizon + 14:
        return {}, 0
    candidate_names = (
        "trailing_7_day_mean",
        "weekly_seasonal_naive",
        "linear_regression_time_trend",
    )
    actual_parts: list[np.ndarray] = []
    prediction_parts: dict[str, list[np.ndarray]] = {name: [] for name in candidate_names}
    fold_count = 0
    for start in (len(quantities) - 3 * horizon, len(quantities) - 2 * horizon, len(quantities) - horizon):
        observed_train = int(np.count_nonzero(~stockouts[:start]))
        target_indices = np.arange(start, start + horizon)
        visible_targets = ~stockouts[target_indices]
        visible_actual = quantities[target_indices][visible_targets]
        if (observed_train < 14 or int(np.count_nonzero(visible_targets)) < 3
                or float(np.sum(visible_actual)) <= 1e-9):
            continue
        actual_parts.append(visible_actual)
        for name in candidate_names:
            predictions = _forecast_candidate(name, quantities[:start], stockouts[:start], horizon)
            prediction_parts[name].append(predictions[visible_targets])
        fold_count += 1
    if fold_count < 2 or sum(len(part) for part in actual_parts) < 14:
        return {}, fold_count
    actual = np.concatenate(actual_parts)
    scores = {
        name: _error_metrics(actual, np.concatenate(parts))
        for name, parts in prediction_parts.items()
    }
    for name in candidate_names:
        scores[name]["validation_folds"] = float(fold_count)
        scores[name]["validation_observations"] = float(len(actual))
    return scores, fold_count


def demand_forecast(request: DemandForecastRequest) -> dict:
    cutoff = datetime.now(timezone.utc).date()
    observations = [entry for entry in _clean_forecast_observations(request.observations) if entry[0] <= cutoff]
    quantities = np.asarray([quantity for _, quantity, _ in observations], dtype=float)
    stockouts = np.asarray([stockout for _, _, stockout in observations], dtype=bool)
    available = np.flatnonzero(~stockouts)
    baseline = _forecast_candidate("trailing_7_day_mean", quantities, stockouts, request.horizon_days)
    validation_scores, validation_folds = _chronological_model_validation(quantities, stockouts)
    selected_model = "trailing_7_day_mean"
    baseline_scores = validation_scores.get("trailing_7_day_mean")
    if baseline_scores is not None:
        advanced = [
            name for name in ("weekly_seasonal_naive", "linear_regression_time_trend")
            if validation_scores[name]["wape"] <= baseline_scores["wape"] * 0.95
            and baseline_scores["wape"] - validation_scores[name]["wape"] >= 0.01
            and abs(validation_scores[name]["bias"]) <= abs(baseline_scores["bias"])
        ]
        if advanced:
            selected_model = min(advanced, key=lambda name: validation_scores[name]["wape"])
    predictions = baseline if selected_model == "trailing_7_day_mean" else _forecast_candidate(
        selected_model, quantities, stockouts, request.horizon_days)
    selected_scores = validation_scores.get(selected_model)
    last_uncensored_day = observations[available[-1]][0] if len(available) else None
    fresh_history = last_uncensored_day is not None and (cutoff - last_uncensored_day).days <= 14
    sufficient_for_selection = (len(available) >= 42 and validation_folds >= 2
                                and selected_scores is not None and fresh_history)
    data_sufficiency = (
        "sufficient" if len(available) >= 60 and validation_scores and fresh_history
        else "limited" if len(available) >= 14
        else "insufficient"
    )
    confidence = "low"
    if (sufficient_for_selection and len(available) >= 60
            and selected_scores["wape"] <= 0.35 and abs(selected_scores["bias"]) <= 0.15):
        confidence = "high"
    elif sufficient_for_selection and selected_scores["wape"] <= 0.60 and abs(selected_scores["bias"]) <= 0.30:
        confidence = "medium"
    metrics: dict[str, float | None] = {
        "mae": selected_scores["mae"] if selected_scores else None,
        "rmse": selected_scores["rmse"] if selected_scores else None,
        "wape": selected_scores["wape"] if selected_scores else None,
        "bias": selected_scores["bias"] if selected_scores else None,
        "validation_folds": float(validation_folds),
        "uncensored_observations": float(len(available)),
        "stockout_constrained_observations": float(len(stockouts) - len(available)),
        "days_since_last_uncensored_observation": float((cutoff - last_uncensored_day).days)
        if last_uncensored_day is not None else None,
    }
    for candidate_name, candidate_scores in validation_scores.items():
        for metric_name in ("wape", "bias"):
            metrics[f"{candidate_name}_{metric_name}"] = candidate_scores[metric_name]

    if data_sufficiency == "insufficient":
        daily = round(float(np.mean(quantities[available[-min(7, len(available)):]])), 4) if len(available) else 0.0
        if len(available):
            predictions = np.full(request.horizon_days, daily, dtype=float)
        return {
            "product_id": request.product.product_id,
            "forecast_horizon_days": request.horizon_days,
            "predicted_daily_quantities": [round(float(value), 4) for value in predictions],
            "predicted_total_quantity": round(float(np.sum(predictions)), 4),
            "uncertainty": "Insufficient uncensored sales history for reliable model selection.",
            "confidence": "low",
            "data_sufficiency": "insufficient",
            "model_or_rule": "trailing_7_day_mean",
            "evaluation_metrics": metrics,
            "accuracy_status": "unvalidated_predictive_accuracy",
            "reason": (
                "Fewer than 14 uncensored daily observations are available. Stockout-constrained days are excluded "
                "from demand estimates; the trailing 7-day mean is used only as a low-confidence fallback."
            ),
        }

    if len(available) < 14:
        daily = 0.0
    else:
        daily = float(np.mean(quantities[available[-min(7, len(available)):]]))
    if selected_scores is not None:
        metrics["mae"] = round(selected_scores["mae"], 4)
        metrics["rmse"] = round(selected_scores["rmse"], 4)
        metrics["wape"] = round(selected_scores["wape"], 4)
        metrics["bias"] = round(selected_scores["bias"], 4)
    else:
        # Recent short history is not sufficient to establish an advanced model gain.
        predictions = np.full(request.horizon_days, daily, dtype=float)
        selected_model = "trailing_7_day_mean"
        confidence = "low"
        data_sufficiency = "limited"
    if not validation_scores:
        reason = (
            "Insufficient uncensored chronological validation windows; the trailing 7-day mean is used. "
            "Stockout-constrained observations are excluded from model fitting."
        )
    elif selected_model == "trailing_7_day_mean":
        reason = (
            "Chronological validation did not show at least a 5% and 0.01 absolute WAPE improvement with no worse absolute bias "
            "for an advanced candidate; the trailing 7-day mean was retained."
        )
    else:
        reason = (
            f"{selected_model} was selected using {validation_folds} chronological validation folds, "
            "with model selection performed only on historical data."
        )
    reason += f" Excluded {len(stockouts) - len(available)} stockout-constrained historical days."
    predicted = [round(float(value), 4) for value in predictions]
    return {
        "product_id": request.product.product_id,
        "forecast_horizon_days": request.horizon_days,
        "predicted_daily_quantities": predicted,
        "predicted_total_quantity": round(float(np.sum(predictions)), 4),
        "uncertainty": (
            f"Historical validation WAPE: {metrics['wape']:.4f}; signed bias: {metrics['bias']:.4f}."
            if metrics["wape"] is not None else "No reliable chronological validation score is available."
        ),
        "confidence": confidence,
        "data_sufficiency": data_sufficiency,
        "model_or_rule": selected_model,
        "evaluation_metrics": metrics,
        "accuracy_status": "unvalidated_predictive_accuracy",
        "reason": reason,
    }


def procurement_recommendations(request, observations: dict[str, list[DemandObservation]]) -> dict:
    recommendations: list[ProcurementRecommendation] = []
    remaining_budget = request.available_budget
    for product in request.products:
        available_stock = product.current_stock + product.outstanding_purchase_quantity
        cheapest_supplier_quote = min(product.supplier_quotes, key=lambda quote: quote.unit_price, default=None)
        procurement_price = (cheapest_supplier_quote.unit_price if cheapest_supplier_quote is not None else
                             product.market_price if product.market_price is not None and not product.market_price_is_stale
                             else product.purchase_price)
        budget = product.budget
        if remaining_budget is not None:
            budget = remaining_budget if budget is None else min(budget, remaining_budget)
        product_observations = observations.get(str(product.product_id), [])
        forecast = demand_forecast(
            DemandForecastRequest(
                product=product,
                horizon_days=request.horizon_days,
                observations=product_observations,
            )
        )
        forecast_days = forecast["predicted_daily_quantities"]
        future_start = datetime.now(timezone.utc).date() + timedelta(days=1)
        historical_festival_applied = False
        festival_days_until = product.festival_days_until
        festival_duration = product.festival_duration_days or 0
        historical_festival_start = max((festival_days_until or 0) - 1, 0)
        historical_festival_end = min(historical_festival_start + festival_duration, request.horizon_days)
        for index, quantity in enumerate(forecast_days):
            day = future_start + timedelta(days=index)
            multipliers = [festival.demand_uplift for festival in request.festivals
                           if festival.start_date <= day <= festival.end_date
                           and festival.demand_uplift > 0
                           and product.product_id in festival.product_ids]
            if (product.festival_demand_factor is not None
                    and historical_festival_start <= index < historical_festival_end):
                multipliers.append(product.festival_demand_factor)
                historical_festival_applied = True
            if multipliers:
                forecast_days[index] = round(quantity * max(multipliers), 4)
        forecast["predicted_total_quantity"] = round(sum(forecast_days), 4)
        daily_demand = (
            forecast["predicted_total_quantity"] / request.horizon_days
            if forecast["data_sufficiency"] != "insufficient"
            else None
        )

        if forecast["data_sufficiency"] == "insufficient":
            suggested = max(product.low_stock_threshold - available_stock, 0.0)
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
                initial_quantity = max(required - available_stock, 0.0)
                budget_cap = (budget / procurement_price
                              if budget is not None and procurement_price is not None
                              and procurement_price > 0 else initial_quantity)
                upper = min(max(initial_quantity * 2.0, initial_quantity), budget_cap)
                if procurement_price is not None and procurement_price > 0:
                    candidates = np.linspace(0.0, upper, 101) if upper > 0 else np.array([0.0])
                    scores = [evaluate_capi_objective(
                        quantity=float(candidate), current_stock=available_stock,
                        forecast_demand=forecast["predicted_total_quantity"],
                        purchase_price=procurement_price,
                        expiry_risk_quantity=product.expiry_risk_quantity,
                    ).objective_value_j for candidate in candidates]
                    suggested = float(candidates[int(np.argmin(scores))])
                else:
                    suggested = initial_quantity
                recommendation_type = "replenish" if suggested > 0 else "no_action"
                confidence = forecast["confidence"]

        if suggested is not None and budget is not None and procurement_price is not None and procurement_price > 0:
            affordable = budget / procurement_price
            if suggested > affordable:
                suggested = max(affordable, 0.0)
                recommendation_type = "budget_constrained"
        elif remaining_budget is not None and procurement_price is None:
            suggested = 0.0
            recommendation_type = "budget_constrained"
        elif product.current_stock <= 0:
            recommendation_type = "stockout_risk"

        chosen_supplier = None
        capacity_limited = False
        if product.supplier_quotes and (suggested or 0.0) > 0:
            enough_capacity = [quote for quote in product.supplier_quotes
                               if quote.available_quantity >= float(suggested or 0.0)]
            choices = enough_capacity or product.supplier_quotes
            capacity_limited = not enough_capacity and (suggested or 0.0) > 0
            coverage_days_before_replenishment = (available_stock / daily_demand
                                                  if daily_demand is not None and daily_demand > 0 else float("inf"))
            def quote_cost_with_reliability(quote):
                uncertainty_penalty = (0.0 if quote.reliability_score is None else
                                       (100.0 - quote.reliability_score) / 100.0 * 0.20)
                return quote.unit_price * (1.0 + uncertainty_penalty)
            def effective_lead_days(quote):
                observed = quote.average_actual_delivery_days
                return max(quote.lead_time_days, ceil(observed)) if observed is not None else quote.lead_time_days
            if coverage_days_before_replenishment < min(effective_lead_days(q) for q in choices):
                chosen_supplier = min(choices, key=lambda quote: (effective_lead_days(quote),
                                                                  quote_cost_with_reliability(quote),
                                                                  -(quote.reliability_score or 0)))
            else:
                chosen_supplier = min(choices, key=lambda quote: (quote_cost_with_reliability(quote),
                                                                  effective_lead_days(quote),
                                                                  -(quote.reliability_score or 0)))
            effective_supplier_lead_days = effective_lead_days(chosen_supplier)
            if forecast["data_sufficiency"] != "insufficient" and daily_demand is not None:
                supplier_required = daily_demand * effective_supplier_lead_days
                quote_rmse = forecast["evaluation_metrics"]["rmse"]
                if quote_rmse is not None:
                    supplier_required += quote_rmse * sqrt(effective_supplier_lead_days)
                supplier_initial_quantity = max(supplier_required - available_stock, 0.0)
                quote_affordable = (budget / chosen_supplier.unit_price
                                    if budget is not None and chosen_supplier.unit_price > 0 else supplier_initial_quantity)
                supplier_upper = min(max(supplier_initial_quantity * 2.0, supplier_initial_quantity), quote_affordable)
                if supplier_initial_quantity > 0 and chosen_supplier.unit_price > 0:
                    supplier_candidates = np.linspace(0.0, supplier_upper, 101) if supplier_upper > 0 else np.array([0.0])
                    supplier_scores = [evaluate_capi_objective(
                        quantity=float(candidate), current_stock=available_stock,
                        forecast_demand=forecast["predicted_total_quantity"],
                        purchase_price=chosen_supplier.unit_price,
                        expiry_risk_quantity=product.expiry_risk_quantity,
                    ).objective_value_j for candidate in supplier_candidates]
                    suggested = float(supplier_candidates[int(np.argmin(supplier_scores))])
                else:
                    suggested = supplier_initial_quantity
                if suggested > quote_affordable:
                    suggested = max(quote_affordable, 0.0)
                    recommendation_type = "budget_constrained"
                else:
                    recommendation_type = "replenish" if suggested > 0 else "no_action"
            if budget is not None and chosen_supplier.unit_price > 0:
                supplier_budget_cap = budget / chosen_supplier.unit_price
                if (suggested or 0.0) > supplier_budget_cap:
                    suggested = supplier_budget_cap
                    recommendation_type = "budget_constrained"
            capacity_limited = (suggested or 0.0) > chosen_supplier.available_quantity
            if capacity_limited:
                suggested = min(float(suggested or 0.0), chosen_supplier.available_quantity)

        reason = (
            f"Historical {product.festival_calendar_event} sales indicate an event-period uplift of "
            f"{((product.festival_demand_factor - 1.0) * 100):.1f}%; this forecast includes the event dates. "
            if historical_festival_applied and product.festival_demand_factor is not None
            else ""
        ) + (
            "A budget is available but no valid purchase price is available, so a budget-limited quantity cannot be calculated."
            if recommendation_type == "budget_constrained" and procurement_price is None and chosen_supplier is None
            else "Available purchasing budget constrains the suggested procurement quantity to affordable limits."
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
        if product.outstanding_purchase_quantity > 0:
            reason += (
                f" Open orders of {product.outstanding_purchase_quantity:g} {product.unit} are deducted "
                "from the replenishment need."
            )
        constrained_days = int(forecast["evaluation_metrics"].get("stockout_constrained_observations") or 0)
        if constrained_days:
            reason += f" Excluded {constrained_days} stockout-constrained historical days from demand fitting."
        if product.market_price_is_stale:
            reason += " The market observation is stale or uses a nonmatching unit; catalog purchase cost was used instead."
        if product.market_area_fallback_reason:
            reason += " " + product.market_area_fallback_reason
        if product.supplier_quote_excluded_count:
            reason += (f" {product.supplier_quote_excluded_count} supplier quote(s) were excluded because they were stale, "
                       "from inactive suppliers, or had no available quantity.")
        if chosen_supplier is not None:
            reason += (f" Supplier quote selected: {chosen_supplier.supplier_name} at {chosen_supplier.unit_price:.4f} per {product.unit}, "
                       f"{chosen_supplier.lead_time_days}-day delivery; quote dated {chosen_supplier.quote_date}. ")
            if capacity_limited:
                reason += (f"Quoted availability is limited to {chosen_supplier.available_quantity:.4f} {product.unit}; "
                           "the suggested quantity is capped to that availability.")
            if chosen_supplier.reliability_score is not None:
                reason += (f" Historical complete-delivery rate is {chosen_supplier.reliability_score:.1f}% "
                           f"across {chosen_supplier.reliability_sample_size} completed or cancelled orders; "
                           "this history does not measure on-time delivery.")
                if chosen_supplier.reliability_score < 60:
                    confidence = "low"
            if chosen_supplier.average_actual_delivery_days is not None:
                reason += (f" Completed purchases averaged {chosen_supplier.average_actual_delivery_days:.1f} delivery days "
                           f"across {chosen_supplier.delivery_duration_sample_size} timestamped receipts; "
                           "this historical average is used as a conservative lead-time floor, not an on-time guarantee. ")
        if historical_festival_applied and product.festival_confidence == "low":
            confidence = "low"

        market_forecast = forecast_market_price(
            product.market_price_history,
            effective_supplier_lead_days if chosen_supplier is not None
            else product.lead_time_days or request.horizon_days,
        )
        if market_forecast["market_price_forecast"] is not None:
            change = market_forecast["market_price_change_percent"]
            reason += (f" Directional market-price projection for the next "
                       f"{effective_supplier_lead_days if chosen_supplier is not None else product.lead_time_days or request.horizon_days} "
                       f"days is ₹{market_forecast['market_price_forecast']:.4f} per {product.unit} "
                       f"({change:+.1f}% from the latest observation; {market_forecast['market_price_forecast_confidence']} confidence). "
                       "This robust trend extrapolation is not accuracy-validated and is not a guaranteed future price.")
            if market_forecast["market_price_timing"] == "consider_purchase_before_projected_increase":
                reason += " Compare available supplier quotes and consider earlier purchasing if stock and budget allow."
            elif market_forecast["market_price_timing"] == "monitor_for_projected_decline":
                reason += " A downward trend is projected; consider monitoring prices if stock coverage permits."
        elif product.market_price_history:
            reason += " Market-price projection is unavailable because the recent history is insufficient or stale."

        capi_result = evaluate_capi_objective(
            quantity=float(suggested or 0.0), current_stock=available_stock,
            forecast_demand=forecast["predicted_total_quantity"], purchase_price=(
                chosen_supplier.unit_price if chosen_supplier is not None else procurement_price),
            expiry_risk_quantity=product.expiry_risk_quantity,
        ) if procurement_price is not None else None
        news = relevant_news(product.product_name, request.news_locality)
        opportunity = assess_opportunity(product, news, suggested, budget, chosen_supplier, daily_demand)
        if opportunity["status"] == "consider_early_purchase":
            reason += (" Consider reviewing an earlier purchase of the existing suggested quantity. "
                       "A possible supply pressure headline, observed prices or an exploratory regional lead, "
                       "stock coverage, a current quote and the remaining budget support this review. "
                       "The link between the headline and local prices is unverified.")
        elif opportunity["status"] == "review":
            reason += (" A seasonal or supply signal warrants review. Evidence is insufficient "
                       "to recommend purchasing earlier.")
        if opportunity["status"] != "no_signal":
            reason += (f" Opportunity confidence: {opportunity['confidence']}. "
                       + " ".join(opportunity["evidence"]) + " "
                       + " ".join(opportunity["limitations"]))
        if news:
            reason += (" News context: " + "; ".join(
                f"{n['headline']} ({n['source']}, {n['published_at'][:10]}, {n['url']})" for n in news)
                + ". Headlines are contextual leads only; confirm local conditions with suppliers and price observations. "
                  "They do not change the calculated quantity or establish a local price change.")
        recommendations.append(ProcurementRecommendation(
            opportunity=opportunity,
            news_signals=news,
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
            expected_cost=round(float(suggested or 0.0) * (chosen_supplier.unit_price if chosen_supplier is not None
                                else procurement_price), 4) if procurement_price is not None or chosen_supplier is not None else None,
            stock_coverage_days=round((available_stock + float(suggested or 0.0)) / daily_demand, 2) if daily_demand is not None and daily_demand > 0 else None,
            capi_objective_value=capi_result.objective_value_j if capi_result is not None else None,
            suggested_market=(f"{product.market_name}, {product.market_area}" if product.market_name and product.market_area else None),
            market_area_fallback=product.market_area_fallback,
            market_area_fallback_reason=product.market_area_fallback_reason,
            suggested_supplier_id=chosen_supplier.supplier_id if chosen_supplier is not None else None,
            suggested_supplier=chosen_supplier.supplier_name if chosen_supplier is not None else None,
            supplier_quote_price=chosen_supplier.unit_price if chosen_supplier is not None else None,
            supplier_lead_time_days=chosen_supplier.lead_time_days if chosen_supplier is not None else None,
            supplier_quote_valid_until=chosen_supplier.valid_until if chosen_supplier is not None else None,
            supplier_reliability_score=chosen_supplier.reliability_score if chosen_supplier is not None else None,
            supplier_reliability_sample_size=chosen_supplier.reliability_sample_size if chosen_supplier is not None else None,
            supplier_average_actual_delivery_days=chosen_supplier.average_actual_delivery_days if chosen_supplier is not None else None,
            supplier_delivery_duration_sample_size=chosen_supplier.delivery_duration_sample_size if chosen_supplier is not None else None,
            forecast_model=forecast["model_or_rule"],
            forecast_validation_wape=forecast["evaluation_metrics"].get("wape"),
            forecast_validation_bias=forecast["evaluation_metrics"].get("bias"),
            **market_forecast,
        ))
        if remaining_budget is not None and recommendations[-1].expected_cost is not None:
            remaining_budget = max(remaining_budget - recommendations[-1].expected_cost, 0.0)

    return {
        "analyzed_at": datetime.now(timezone.utc).isoformat(),
        "recommendations": recommendations,
    }
