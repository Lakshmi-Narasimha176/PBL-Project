from __future__ import annotations

from collections import defaultdict
from datetime import date, datetime, timedelta, timezone
from math import sqrt

import numpy as np
from app.schemas.ai import (
    MarketIntelligenceRequest,
    MarketPricePoint,
    UnusualPriceMovement,
)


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


def analyze_market_intelligence(request: MarketIntelligenceRequest) -> dict:
    now = datetime.now(timezone.utc)

    grouped: dict[tuple[str, str, str, str, str, str, str], list[MarketPricePoint]] = defaultdict(list)
    for point in request.observations:
        key = (point.commodity.strip().lower(), point.market_area.strip().lower(),
               (point.market_name or "").strip().lower(), point.unit.strip().lower(),
               point.price_definition.strip().lower(), point.currency.upper(), point.product_type)
        grouped[key].append(point)

    all_anomalies: list[UnusualPriceMovement] = []

    for (_comm_key, _area_key, _market_key, _unit_key, _definition_key, _currency_key, _type_key), pts in sorted(grouped.items()):
        commodity = pts[0].commodity.strip()
        market_area = pts[0].market_area.strip()
        daily = _aggregate_daily(pts)
        all_anomalies.extend(_detect_anomalies(commodity, market_area, daily))




    return {
        "analyzed_at": now.isoformat(),
        "series_analyzed": len(grouped),
        "anomalies": sorted(all_anomalies, key=lambda item: (item.price_date, abs(item.percent_deviation)), reverse=True),
    }
