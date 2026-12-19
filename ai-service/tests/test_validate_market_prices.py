from datetime import date, timedelta

from scripts import validate_market_prices as evaluator


def observations():
    start = date(2025, 1, 1)
    return [dict(state="Karnataka", district="District", market="Mandi", commodity="Onion",
                 variety="Red", grade="FAQ", unit="INR/quintal", source="fixture",
                 date=start + timedelta(days=i), price=100 + i) for i in range(45)]


def test_evaluation_uses_only_history_available_at_each_origin(monkeypatch):
    origins = []

    def forecast(history, horizon, today):
        assert all(point["date"] <= today for point in history)
        origins.append(today)
        return {"market_price_forecast": history[-1]["price"]}

    monkeypatch.setattr(evaluator, "forecast_market_price", forecast)
    result = evaluator.evaluate(observations(), step_days=7)
    assert origins
    assert result["aggregate"]["7d/projection"]["windows"] > 0
    assert result["aggregate"]["30d/projection"]["windows"] > 0
    assert result["rejected_rows"] == 0


def test_evaluation_separates_units_and_rejects_invalid_observations():
    rows = observations()
    rows += [dict(row, unit="INR/kg") for row in rows]
    rows.append(dict(rows[0], price=-1))
    result = evaluator.evaluate(rows)
    assert len(result["series"]) == 2
    assert result["rejected_rows"] == 1
