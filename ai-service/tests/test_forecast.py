from datetime import date, timedelta
from fastapi.testclient import TestClient

from app.main import app
from app.schemas.ai import DemandForecastRequest, DemandObservation, ProductContext
from app.services.ai_service import demand_forecast

client = TestClient(app)


def test_forecast_is_insufficient_without_history() -> None:
    response = demand_forecast(DemandForecastRequest(
        product=ProductContext(
            product_id=1,
            product_name="Rice",
            unit="kg",
            current_stock=10,
            low_stock_threshold=5,
        ),
        horizon_days=7,
        observations=[],
    ))

    assert response["data_sufficiency"] == "insufficient"
    assert response["model_or_rule"] == "baseline_recent_average"
    assert response["predicted_total_quantity"] == 0
    assert response["confidence"] == "low"
    assert response["evaluation_metrics"]["mae"] is None
    assert response["evaluation_metrics"]["rmse"] is None


def test_forecast_uses_14_verified_observations() -> None:
    start = date(2026, 1, 1)
    observations = [
        DemandObservation(date=start + timedelta(days=index), quantity=10.0 + index)
        for index in range(14)
    ]
    response = demand_forecast(DemandForecastRequest(
        product=ProductContext(
            product_id=1,
            product_name="Rice",
            unit="kg",
            current_stock=100,
            low_stock_threshold=10,
        ),
        horizon_days=7,
        observations=observations,
    ))

    assert response["model_or_rule"] == "linear_regression_time_trend"
    assert response["data_sufficiency"] in ("limited", "sufficient")
    assert len(response["predicted_daily_quantities"]) == 7
    assert response["evaluation_metrics"]["mae"] is not None
    assert response["evaluation_metrics"]["rmse"] is not None
    assert response["evaluation_metrics"]["wape"] is not None


def test_forecast_deterministic_analytical_behavior() -> None:
    start = date(2026, 1, 1)
    observations = [
        DemandObservation(date=start + timedelta(days=index), quantity=20.0)
        for index in range(15)
    ]
    req = DemandForecastRequest(
        product=ProductContext(
            product_id=1,
            product_name="Oil",
            unit="L",
            current_stock=50,
            low_stock_threshold=10,
        ),
        horizon_days=5,
        observations=observations,
    )
    result1 = demand_forecast(req)
    result2 = demand_forecast(req)

    assert result1["predicted_total_quantity"] == result2["predicted_total_quantity"]
    assert result1["predicted_daily_quantities"] == result2["predicted_daily_quantities"]
    assert result1["evaluation_metrics"] == result2["evaluation_metrics"]


def test_forecast_api_input_validation() -> None:
    # Invalid horizon (must be between 1 and 365)
    response = client.post("/api/v1/ai/demand-forecast", json={
        "product": {
            "product_id": 1,
            "product_name": "Test",
            "unit": "kg",
            "current_stock": 10,
            "low_stock_threshold": 5
        },
        "horizon_days": 0,
        "observations": []
    })
    assert response.status_code == 422

    # Negative observation quantity rejected
    response = client.post("/api/v1/ai/demand-forecast", json={
        "product": {
            "product_id": 1,
            "product_name": "Test",
            "unit": "kg",
            "current_stock": 10,
            "low_stock_threshold": 5
        },
        "horizon_days": 14,
        "observations": [{"date": "2026-01-01", "quantity": -3.5}]
    })
    assert response.status_code == 422
