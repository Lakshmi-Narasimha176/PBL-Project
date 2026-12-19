"""Synthetic fixtures test evaluator mechanics only; they are not market evidence."""
from datetime import date, timedelta

import pytest

from scripts.validate_market_prices import evaluate_rows


def _synthetic_rows(days: int = 70) -> list[dict]:
    start = date(2026, 1, 1)
    return [{
        "commodity": "Fixture commodity", "market_id": "FIXTURE-MARKET", "market_name": "Fixture market",
        "state": "Fixture state", "date": start + timedelta(days=i), "price": 10.0 + i * 0.1,
        "unit": "kg", "price_definition": "FIXTURE_MODAL", "currency": "INR",
        "source": "SYNTHETIC_TEST_FIXTURE", "source_record_id": f"fixture-{i}",
    } for i in range(days)]


def test_evaluator_reports_horizon_metrics_and_baselines_without_leakage() -> None:
    result = evaluate_rows(_synthetic_rows(), [7, 14, 30], threshold=3.0, tolerance_days=0)
    assert result["series_count"] == 1
    assert [row["horizon_days"] for row in result["breakdowns"]] == [7, 14, 30]
    for row in result["breakdowns"]:
        assert set(row["models"]) == {"current_trend", "last_observation", "trailing_7_observation_median"}
        assert row["models"]["current_trend"]["sample_count"] > 0
        assert row["models"]["current_trend"]["mae"] is not None
        assert "increase_false_positive_rate" in row["models"]["current_trend"]
        scored = row["rolling_origins"][0]
        assert scored["training_through_date"] < scored["target_observation_date"]
        assert scored["observed_price"] is not None
        assert scored["observed_source"] == "SYNTHETIC_TEST_FIXTURE"
        assert set(scored["predicted_prices"]) == set(row["models"])


def test_evaluator_counts_unmatched_targets_and_zero_wape_denominator() -> None:
    rows = _synthetic_rows(6)
    for row in rows:
        row["price"] = 0.0
    result = evaluate_rows(rows, [30], tolerance_days=0)
    model = result["breakdowns"][0]["models"]["current_trend"]
    assert result["breakdowns"][0]["missing_target_origins"] > 0
    assert model["wape"] is None


def test_duplicate_dates_in_same_market_series_are_rejected() -> None:
    rows = _synthetic_rows(6)
    rows.append(dict(rows[0]))
    with pytest.raises(ValueError, match="Duplicate observation date"):
        evaluate_rows(rows, [7])
