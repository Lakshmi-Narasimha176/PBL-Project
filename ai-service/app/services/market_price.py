from datetime import date, timedelta
from itertools import combinations
from statistics import median


def forecast_market_price(history, horizon_days: int, today: date | None = None) -> dict:
    """Return an explicitly unvalidated, robust short-horizon price direction estimate."""
    anchor = today or date.today()
    deduplicated: dict[date, float] = {}
    for item in history or []:
        observation_date = item.date if hasattr(item, "date") else item.get("date")
        price = item.price if hasattr(item, "price") else item.get("price")
        if isinstance(observation_date, str):
            observation_date = date.fromisoformat(observation_date)
        if observation_date is None or price is None:
            continue
        if anchor - timedelta(days=90) <= observation_date <= anchor:
            deduplicated[observation_date] = float(price)
    points = sorted(deduplicated.items())
    if len(points) < 5 or (anchor - points[-1][0]).days > 7 or points[-1][1] <= 0:
        return {
            "market_price_forecast": None,
            "market_price_change_percent": None,
            "market_price_forecast_confidence": None,
            "market_price_timing": "insufficient_recent_market_history",
        }

    slopes = [
        (second_price - first_price) / (second_date - first_date).days
        for (first_date, first_price), (second_date, second_price) in combinations(points, 2)
        if (second_date - first_date).days > 0
    ]
    if not slopes:
        return {
            "market_price_forecast": None,
            "market_price_change_percent": None,
            "market_price_forecast_confidence": None,
            "market_price_timing": "insufficient_recent_market_history",
        }

    slope = median(slopes)
    latest = points[-1][1]
    # Bound extrapolation so a short noisy series cannot create a dramatic price claim.
    projected = max(0.0, latest + slope * max(1, min(horizon_days, 90)))
    change_percent = ((projected - latest) / latest) * 100.0
    change_percent = max(-30.0, min(30.0, change_percent))
    projected = latest * (1.0 + change_percent / 100.0)
    confidence = "medium" if len(points) >= 10 else "low"
    if change_percent >= 3.0:
        timing = "consider_purchase_before_projected_increase"
    elif change_percent <= -3.0:
        timing = "monitor_for_projected_decline"
    else:
        timing = "no_significant_projected_change"
    return {
        "market_price_forecast": round(projected, 4),
        "market_price_change_percent": round(change_percent, 2),
        "market_price_forecast_confidence": confidence,
        "market_price_timing": timing,
    }
