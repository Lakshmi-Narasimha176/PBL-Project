from datetime import date, timedelta

from app.services.market_price import forecast_market_price


def test_market_projection_is_directional_bounded_and_labeled_unvalidated_by_callers():
    today = date(2026, 12, 14)
    history = [{"date": today - timedelta(days=offset), "price": 100 - offset}
               for offset in range(14, -1, -1)]
    result = forecast_market_price(history, horizon_days=7, today=today)
    assert result["market_price_forecast"] > 100
    assert result["market_price_change_percent"] > 0
    assert result["market_price_forecast_confidence"] == "medium"
    assert result["market_price_timing"] == "consider_purchase_before_projected_increase"


def test_market_projection_is_withheld_for_insufficient_or_stale_observations():
    today = date(2026, 12, 14)
    few_points = [{"date": today - timedelta(days=offset), "price": 10 + offset}
                  for offset in (4, 3, 2, 1)]
    stale_points = [{"date": today - timedelta(days=offset), "price": 10 + offset}
                    for offset in range(20, 9, -1)]
    assert forecast_market_price(few_points, 7, today)["market_price_timing"] == "insufficient_recent_market_history"
    assert forecast_market_price(stale_points, 7, today)["market_price_forecast"] is None
