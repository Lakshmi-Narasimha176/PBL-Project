from datetime import date, timedelta
from fastapi.testclient import TestClient

from app.main import app
from app.schemas.ai import DemandForecastRequest, DemandObservation, InventoryInsightsRequest, ProductContext
from app.services.ai_service import demand_forecast, inventory_insights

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
    assert response["model_or_rule"] == "trailing_7_day_mean"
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

    assert response["model_or_rule"] == "trailing_7_day_mean"
    assert response["data_sufficiency"] in ("limited", "sufficient")
    assert len(response["predicted_daily_quantities"]) == 7
    assert response["evaluation_metrics"]["mae"] is None
    assert response["evaluation_metrics"]["rmse"] is None
    assert response["evaluation_metrics"]["wape"] is None
    assert response["confidence"] == "low"


def test_selects_weekly_seasonal_model_only_when_chronological_validation_improves() -> None:
    today = date.today()
    start = today - timedelta(days=69)
    pattern = [1.0, 1.0, 1.0, 1.0, 1.0, 10.0, 15.0]
    observations = [
        DemandObservation(date=start + timedelta(days=index), quantity=pattern[index % 7])
        for index in range(70)
    ]
    result = demand_forecast(DemandForecastRequest(
        product=ProductContext(product_id=5, product_name="Weekly item", unit="ea",
            current_stock=0, low_stock_threshold=0),
        horizon_days=14,
        observations=observations,
    ))

    assert result["model_or_rule"] == "weekly_seasonal_naive"
    assert result["evaluation_metrics"]["weekly_seasonal_naive_wape"] == 0.0
    assert result["evaluation_metrics"]["weekly_seasonal_naive_bias"] == 0.0
    assert len(result["predicted_daily_quantities"]) == 14


def test_trend_is_not_selected_without_meaningful_wape_improvement() -> None:
    start = date.today() - timedelta(days=69)
    observations = [
        DemandObservation(date=start + timedelta(days=index), quantity=5.0)
        for index in range(70)
    ]
    result = demand_forecast(DemandForecastRequest(
        product=ProductContext(product_id=6, product_name="Stable item", unit="ea",
            current_stock=0, low_stock_threshold=0),
        horizon_days=7,
        observations=observations,
    ))

    assert result["model_or_rule"] == "trailing_7_day_mean"
    assert result["evaluation_metrics"]["wape"] == 0.0


def test_stockout_constrained_days_are_excluded_from_fit_and_validation() -> None:
    start = date.today() - timedelta(days=69)
    observations = [
        DemandObservation(
            date=start + timedelta(days=index),
            quantity=0.0 if index >= 56 else 5.0,
            stockout_constrained=index >= 56,
        )
        for index in range(70)
    ]
    result = demand_forecast(DemandForecastRequest(
        product=ProductContext(product_id=7, product_name="Constrained item", unit="ea",
            current_stock=0, low_stock_threshold=0),
        horizon_days=7,
        observations=observations,
    ))

    assert result["evaluation_metrics"]["uncensored_observations"] == 56.0
    assert result["evaluation_metrics"]["stockout_constrained_observations"] == 14.0
    assert result["predicted_total_quantity"] == 35.0
    assert "Excluded 14 stockout-constrained historical days" in result["reason"]


def test_inventory_velocity_excludes_stockout_constrained_days() -> None:
    today = date.today()
    start = today - timedelta(days=29)
    observations = [
        DemandObservation(date=start + timedelta(days=index), quantity=5.0 if index < 15 else 0.0,
            stockout_constrained=index >= 15)
        for index in range(30)
    ]
    result = inventory_insights(InventoryInsightsRequest(
        products=[ProductContext(product_id=8, product_name="Constrained stock", unit="ea",
            current_stock=50, low_stock_threshold=5)],
        observations={"8": observations},
    ))

    risk = result["risks"][0]
    assert risk.stock_coverage_days == 10.0
    assert risk.data_sufficiency == "limited"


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


def test_forecast_metrics_use_chronological_holdout_and_baseline() -> None:
    start = date.today() - timedelta(days=19)
    observations = [
        DemandObservation(date=start + timedelta(days=index), quantity=10.0 + index)
        for index in range(20)
    ]
    response = demand_forecast(DemandForecastRequest(
        product=ProductContext(
            product_id=1,
            product_name="Rice",
            unit="kg",
            current_stock=10,
            low_stock_threshold=5,
        ),
        horizon_days=7,
        observations=observations,
    ))

    metrics = response["evaluation_metrics"]
    assert metrics["mae"] is None
    assert metrics["rmse"] is None
    assert response["data_sufficiency"] == "limited"
    assert response["confidence"] == "low"
    assert "Insufficient uncensored chronological validation windows" in response["reason"]
    assert response["accuracy_status"] == "unvalidated_predictive_accuracy"


def test_forecast_backtests_constant_trend_and_volatile_patterns() -> None:
    start = date.today() - timedelta(days=29)
    patterns = {
        "constant": [20.0] * 30,
        "trend": [float(index) + 5.0 for index in range(30)],
        "volatile": [10.0 if index % 2 == 0 else 30.0 for index in range(30)],
    }

    for product_id, (name, quantities) in enumerate(patterns.items(), start=1):
        response = demand_forecast(DemandForecastRequest(
            product=ProductContext(
                product_id=product_id,
                product_name=name,
                unit="each",
                current_stock=10,
                low_stock_threshold=5,
            ),
            horizon_days=7,
            observations=[
                DemandObservation(date=start + timedelta(days=index), quantity=quantity)
                for index, quantity in enumerate(quantities)
            ],
        ))
        metrics = response["evaluation_metrics"]
        assert metrics["mae"] is None
        assert metrics["rmse"] is None
        assert response["data_sufficiency"] == "limited"
        assert response["confidence"] == "low"
        assert response["accuracy_status"] == "unvalidated_predictive_accuracy"


def test_forecast_counts_no_sale_days_as_zero_demand() -> None:
    start = date(2026, 1, 1)
    response = demand_forecast(DemandForecastRequest(
        product=ProductContext(
            product_id=1,
            product_name="Oil",
            unit="L",
            current_stock=10,
            low_stock_threshold=5,
        ),
        horizon_days=1,
        observations=[
            DemandObservation(date=start, quantity=10),
            DemandObservation(date=start + timedelta(days=2), quantity=10),
        ],
    ))

    assert response["data_sufficiency"] == "insufficient"
    assert abs(response["predicted_total_quantity"] - (20 / 3)) < 0.0001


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
