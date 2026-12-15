from __future__ import annotations

from collections import defaultdict
from datetime import date, datetime, timedelta, timezone
from math import sqrt

import numpy as np
from sklearn.linear_model import LinearRegression

from app.schemas.ai import (
    MarketBulletinInput,
    MarketIntelligenceRequest,
    MarketPricePoint,
    MarketPricePredictionResult,
    UnusualPriceMovement,
)


def _freshness_hours(points: list[MarketPricePoint], now: datetime) -> tuple[int, bool]:
    latest_date = max(p.price_date for p in points)
    latest_ts: datetime | None = None
    for p in points:
        if p.source_timestamp:
            try:
                parsed = datetime.fromisoformat(p.source_timestamp.replace("Z", "+00:00"))
                if parsed.tzinfo is None:
                    parsed = parsed.replace(tzinfo=timezone.utc)
                if latest_ts is None or parsed > latest_ts:
                    latest_ts = parsed
            except ValueError:
                pass
    ref = latest_ts or datetime.combine(latest_date, datetime.min.time(), tzinfo=timezone.utc)
    hours = max(0, int((now - ref).total_seconds() // 3600))
    stale = latest_date < (now.date() - timedelta(days=7)) or hours > 7 * 24
    return hours, stale


def _aggregate_daily(points: list[MarketPricePoint]) -> list[dict]:
    by_day: dict[date, list[MarketPricePoint]] = defaultdict(list)
    for point in points:
        by_day[point.price_date].append(point)
    daily: list[dict] = []
    for day in sorted(by_day):
        items = by_day[day]
        mean_price = float(np.mean([p.price for p in items]))
        arrivals = [p.arrival_quantity for p in items if p.arrival_quantity is not None]
        spreads = [
            (p.max_price - p.min_price) / p.price
            for p in items
            if p.max_price is not None and p.min_price is not None and p.price > 0 and p.max_price >= p.min_price
        ]
        daily.append({
            "date": day,
            "price": mean_price,
            "arrival": float(np.sum(arrivals)) if arrivals else None,
            "spread_ratio": float(np.mean(spreads)) if spreads else None,
            "market_name": items[-1].market_name,
            "source": items[-1].source,
        })
    return daily


def _detect_anomalies(
    commodity: str,
    market_area: str,
    daily: list[dict],
) -> list[UnusualPriceMovement]:
    anomalies: list[UnusualPriceMovement] = []
    if len(daily) < 5:
        return anomalies
    prices = np.asarray([row["price"] for row in daily], dtype=float)
    for idx in range(4, len(daily)):
        window = prices[max(0, idx - 14):idx]
        baseline = float(np.mean(window))
        if baseline <= 1e-9:
            continue
        std = float(np.std(window, ddof=1)) if len(window) > 1 else 0.0
        mad = float(np.median(np.abs(window - float(np.median(window))))) * 1.4826
        scale = max(std, mad, baseline * 0.02)
        current = float(prices[idx])
        pct = ((current - baseline) / baseline) * 100.0
        z = (current - baseline) / scale
        if abs(pct) >= 12.0 and (abs(z) >= 2.0 or abs(pct) >= 20.0):
            direction = "SPIKE" if pct > 0 else "DROP"
            severity = "CRITICAL" if (abs(pct) >= 25.0 or abs(z) >= 3.0) else "WARNING"
            row = daily[idx]
            anomalies.append(UnusualPriceMovement(
                commodity=commodity,
                market_area=market_area,
                market_name=row["market_name"],
                price_date=row["date"],
                observed_price=round(current, 4),
                baseline_price=round(baseline, 4),
                percent_deviation=round(pct, 2),
                z_score=round(z, 2),
                direction=direction,
                severity=severity,
                source=row["source"],
                reason=(
                    f"Observed price {current:.2f} deviates {pct:+.1f}% from trailing {len(window)}-day "
                    f"baseline ({baseline:.2f}, z={z:+.2f})."
                ),
            ))
    return anomalies


def _predict_prefix(
    prefix: list[dict],
    horizon_days: int,
    shortage_bulletins: list[MarketBulletinInput],
    upcoming_festival_days: int | None,
) -> dict:
    prices = np.asarray([row["price"] for row in prefix], dtype=float)
    days_x = np.asarray([(row["date"] - prefix[0]["date"]).days for row in prefix], dtype=float)
    latest_price = float(prices[-1])
    if len(prefix) < 5 or latest_price <= 1e-9:
        return {
            "direction": "STABLE",
            "change_pct": 0.0,
            "predicted_price": round(latest_price, 4),
            "days_to_increase": None,
            "evidence": ["Fewer than 5 dated observations are available; direction is not extrapolated."],
        }

    model = LinearRegression().fit(days_x.reshape(-1, 1), prices)
    daily_slope = float(model.coef_[0])
    recent_window = prices[-min(5, len(prices)):]
    prior_window = prices[-min(14, len(prices)):-min(5, len(prices))]
    momentum_pct = 0.0
    if len(prior_window) > 0 and float(np.mean(prior_window)) > 1e-9:
        momentum_pct = ((float(np.mean(recent_window)) - float(np.mean(prior_window))) / float(np.mean(prior_window))) * 100.0

    # Combine OLS trend with short-term momentum
    projected_linear_change_pct = ((daily_slope * min(horizon_days, 14)) / latest_price) * 100.0
    combined_pct = (0.65 * projected_linear_change_pct) + (0.35 * momentum_pct)

    evidence: list[str] = [
        f"Price trend slope is {daily_slope:+.3f}/day across {len(prefix)} historical date(s) "
        f"(recent vs prior momentum {momentum_pct:+.1f}%)."
    ]

    # Arrival tightening adjustment
    arrivals = [(i, row["arrival"]) for i, row in enumerate(prefix) if row["arrival"] is not None]
    arrival_drop_pct = 0.0
    if len(arrivals) >= 4:
        recent_arr = float(np.mean([val for _, val in arrivals[-2:]]))
        prior_arr = float(np.mean([val for _, val in arrivals[:-2]]))
        if prior_arr > 1e-9:
            arrival_drop_pct = ((recent_arr - prior_arr) / prior_arr) * 100.0
            if arrival_drop_pct <= -15.0:
                combined_pct += min(6.0, abs(arrival_drop_pct) * 0.15)
                evidence.append(f"Market arrivals dropped {arrival_drop_pct:.1f}% vs prior baseline, tightening supply.")
            elif arrival_drop_pct >= 25.0:
                combined_pct -= min(4.0, arrival_drop_pct * 0.08)
                evidence.append(f"Market arrivals rose {arrival_drop_pct:+.1f}%, easing supply pressure.")

    # Spread stress indicator
    spreads = [row["spread_ratio"] for row in prefix if row["spread_ratio"] is not None]
    if len(spreads) >= 3 and spreads[-1] > 0.18:
        evidence.append(f"Wholesale min-max spread is elevated at {spreads[-1] * 100:.1f}%.")

    # Supply shortage announcements
    shortage_hits = [b for b in shortage_bulletins if "SHORTAGE" in b.bulletin_type.upper() or "ARRIVAL_DROP" in b.bulletin_type.upper()]
    if shortage_hits:
        combined_pct += 2.5
        evidence.append(f"Active supply notice: {shortage_hits[0].summary}")

    # Upcoming festival pressure
    if upcoming_festival_days is not None and 0 <= upcoming_festival_days <= 21:
        combined_pct += 3.0
        evidence.append(f"Upcoming festival demand window starts in {upcoming_festival_days} day(s).")

    combined_pct = max(-45.0, min(60.0, combined_pct))
    predicted_price = max(0.0, latest_price * (1.0 + combined_pct / 100.0))

    days_to_increase: int | None = None
    if combined_pct >= 3.0:
        direction = "INCREASE"
        daily_pct_rate = max(abs(combined_pct) / max(min(horizon_days, 14), 1), 0.25)
        days_to_cross = int(np.ceil(3.0 / daily_pct_rate))
        if arrival_drop_pct <= -25.0:
            days_to_cross = min(days_to_cross, 3)
        if upcoming_festival_days is not None and upcoming_festival_days > 0:
            days_to_cross = min(days_to_cross, max(1, upcoming_festival_days - 2))
        days_to_increase = max(1, min(horizon_days, days_to_cross))
    elif combined_pct <= -3.0:
        direction = "DECREASE"
    else:
        direction = "STABLE"

    return {
        "direction": direction,
        "change_pct": round(combined_pct, 2),
        "predicted_price": round(predicted_price, 4),
        "days_to_increase": days_to_increase,
        "evidence": evidence,
    }


def _rolling_backtest(
    daily: list[dict],
    horizon_days: int,
    shortage_bulletins: list[MarketBulletinInput],
) -> tuple[float | None, float | None, int]:
    """Evaluates predictions strictly on held-out subsequent actual historical prices."""
    if len(daily) < 9:
        return None, None, 0
    step = min(5, max(2, len(daily) // 5))
    hits = 0
    abs_errors: list[float] = []
    windows = 0
    for idx in range(5, len(daily) - step + 1):
        prefix = daily[:idx]
        target_row = daily[idx + step - 1]
        base_price = float(prefix[-1]["price"])
        if base_price <= 1e-9:
            continue
        forecast = _predict_prefix(prefix, min(horizon_days, step), shortage_bulletins, None)
        actual_price = float(target_row["price"])
        actual_pct = ((actual_price - base_price) / base_price) * 100.0
        actual_dir = "INCREASE" if actual_pct >= 1.5 else "DECREASE" if actual_pct <= -1.5 else "STABLE"
        if forecast["direction"] == actual_dir:
            hits += 1
        abs_errors.append(abs(forecast["change_pct"] - actual_pct))
        windows += 1
    if windows == 0:
        return None, None, 0
    return round(hits / windows, 4), round(float(np.mean(abs_errors)), 2), windows


def analyze_market_intelligence(request: MarketIntelligenceRequest) -> dict:
    now = datetime.now(timezone.utc)
    today = now.date()

    grouped: dict[tuple[str, str, str, str, str, str, str], list[MarketPricePoint]] = defaultdict(list)
    for point in request.observations:
        key = (point.commodity.strip().lower(), point.market_area.strip().lower(),
               (point.market_name or "").strip().lower(), point.unit.strip().lower(),
               point.price_definition.strip().lower(), point.currency.upper(), point.product_type)
        grouped[key].append(point)

    all_anomalies: list[UnusualPriceMovement] = []
    predictions: list[MarketPricePredictionResult] = []

    upcoming_festival_days: int | None = None
    for fest in request.festivals:
        if fest.start_date >= today:
            delta = (fest.start_date - today).days
            if upcoming_festival_days is None or delta < upcoming_festival_days:
                upcoming_festival_days = delta

    for (_comm_key, _area_key, _market_key, _unit_key, _definition_key, _currency_key, _type_key), pts in sorted(grouped.items()):
        commodity = pts[0].commodity.strip()
        market_area = pts[0].market_area.strip()
        unit = pts[-1].unit
        daily = _aggregate_daily(pts)
        sources = sorted({p.source.strip() for p in pts if p.source})
        freshness_hours, stale = _freshness_hours(pts, now)
        latest_row = daily[-1]
        latest_date = latest_row["date"]

        matching_bulletins = [
            b for b in request.bulletins
            if b.commodity.strip().lower() == _comm_key and b.market_area.strip().lower() == _area_key
        ]

        all_anomalies.extend(_detect_anomalies(commodity, market_area, daily))

        pred = _predict_prefix(daily, request.horizon_days, matching_bulletins, upcoming_festival_days)
        bt_acc, bt_mae, bt_windows = _rolling_backtest(daily, request.horizon_days, matching_bulletins)

        evidence = list(pred["evidence"])
        if stale:
            evidence.append(f"Latest observation ({latest_date.isoformat()}) is older than 7 days; confidence downgraded.")
        if bt_windows > 0 and bt_acc is not None:
            evidence.append(
                f"Historical validation across {bt_windows} rolling window(s): "
                f"{bt_acc * 100:.0f}% directional accuracy (MAE {bt_mae:.1f}%)."
            )

        n_pts = len(daily)
        sufficiency = "sufficient" if n_pts >= 14 else "limited" if n_pts >= 5 else "insufficient"
        if stale or n_pts < 5:
            confidence = "low"
        elif n_pts >= 14 and (bt_acc is None or bt_acc >= 0.60):
            confidence = "high"
        elif n_pts >= 7:
            confidence = "medium"
        else:
            confidence = "low"

        days_to_inc = pred["days_to_increase"]
        expected_inc_date = (today + timedelta(days=days_to_inc)) if days_to_inc is not None else None
        if pred["direction"] == "INCREASE" and expected_inc_date is not None:
            window_summary = (
                f"Expected upward move within ~{days_to_inc} day(s) (around {expected_inc_date.isoformat()}); "
                f"projected {pred['change_pct']:+.1f}% over {request.horizon_days} days."
            )
        elif pred["direction"] == "DECREASE":
            window_summary = f"Expected softening of {pred['change_pct']:+.1f}% over {request.horizon_days} days."
        elif sufficiency == "insufficient":
            window_summary = "Insufficient history (< 5 dated observations) to estimate increase timing."
        else:
            window_summary = f"Prices projected stable ({pred['change_pct']:+.1f}%) over {request.horizon_days} days."

        predictions.append(MarketPricePredictionResult(
            commodity=commodity,
            market_area=market_area,
            market_name=latest_row["market_name"],
            unit=unit,
            current_price=round(float(latest_row["price"]), 4),
            predicted_price=pred["predicted_price"],
            predicted_direction=pred["direction"],
            predicted_change_percent=pred["change_pct"],
            estimated_days_to_increase=days_to_inc,
            expected_increase_date=expected_inc_date,
            increase_window_summary=window_summary,
            confidence=confidence,
            data_sufficiency=sufficiency,
            freshness_hours=freshness_hours,
            stale=stale,
            latest_price_date=latest_date,
            sources=sources,
            evidence=evidence,
            backtest_directional_accuracy=bt_acc,
            backtest_mae_percent=bt_mae,
            backtest_windows=bt_windows,
            accuracy_status="evaluated_on_history" if bt_windows > 0 else "unvalidated_insufficient_history",
        ))

    return {
        "analyzed_at": now.isoformat(),
        "series_analyzed": len(grouped),
        "anomalies": sorted(all_anomalies, key=lambda item: (item.price_date, abs(item.percent_deviation)), reverse=True),
        "predictions": predictions,
    }
