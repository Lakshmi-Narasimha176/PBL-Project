from datetime import date, timedelta
from fastapi.testclient import TestClient

from app.main import app
from app.schemas.ai import (
    DemandForecastRequest,
    DemandObservation,
    ProcurementRecommendationsRequest,
    ProductContext,
)
from app.services.ai_service import demand_forecast, procurement_recommendations
from app.services.capi import (
    CapiObjectiveWeights,
    evaluate_capi_objective,
)

client = TestClient(app)


def test_procurement_is_threshold_only_without_history() -> None:
    response = procurement_recommendations(
        ProcurementRecommendationsRequest(products=[
            ProductContext(
                product_id=1,
                product_name="Rice",
                unit="kg",
                current_stock=2,
                low_stock_threshold=5,
                purchase_price=10,
            )
        ]),
        {},
    )

    recommendation = response["recommendations"][0]
    assert recommendation.recommendation_type == "replenish"
    assert recommendation.suggested_quantity == 3.0
    assert recommendation.model_or_rule == "fixed_reorder_threshold"


def test_procurement_honors_available_budget() -> None:
    response = procurement_recommendations(
        ProcurementRecommendationsRequest(
            products=[
                ProductContext(
                    product_id=1,
                    product_name="Rice",
                    unit="kg",
                    current_stock=0,
                    low_stock_threshold=10,
                    purchase_price=10,
                    budget=50,
                )
            ],
        ),
        {},
    )

    recommendation = response["recommendations"][0]
    assert recommendation.recommendation_type == "budget_constrained"
    assert recommendation.suggested_quantity == 5.0


def test_procurement_deducts_stock_already_on_order() -> None:
    response = procurement_recommendations(
        ProcurementRecommendationsRequest(products=[
            ProductContext(
                product_id=1,
                product_name="Rice",
                unit="kg",
                current_stock=2,
                on_order_quantity=5,
                low_stock_threshold=10,
            )
        ]),
        {},
    )

    recommendation = response["recommendations"][0]
    assert recommendation.suggested_quantity == 3.0
    assert "Open orders of 5 kg are deducted" in recommendation.reason


def test_procurement_enforces_one_shop_wide_budget_across_products() -> None:
    response = procurement_recommendations(
        ProcurementRecommendationsRequest(
            products=[
                ProductContext(
                    product_id=1,
                    product_name="Rice",
                    unit="kg",
                    current_stock=0,
                    low_stock_threshold=10,
                    purchase_price=10,
                ),
                ProductContext(
                    product_id=2,
                    product_name="Lentils",
                    unit="kg",
                    current_stock=0,
                    low_stock_threshold=10,
                    purchase_price=10,
                ),
            ],
            available_budget=50,
        ),
        {},
    )

    quantities = [recommendation.suggested_quantity for recommendation in response["recommendations"]]
    assert quantities == [5.0, 0.0]
    assert sum(quantity * 10 for quantity in quantities) <= 50
    assert response["recommendations"][1].recommendation_type == "budget_constrained"


def test_procurement_with_budget_does_not_recommend_unpriced_products() -> None:
    response = procurement_recommendations(
        ProcurementRecommendationsRequest(
            products=[
                ProductContext(
                    product_id=1,
                    product_name="Rice",
                    unit="kg",
                    current_stock=0,
                    low_stock_threshold=10,
                )
            ],
            available_budget=50,
        ),
        {},
    )

    recommendation = response["recommendations"][0]
    assert recommendation.suggested_quantity == 0
    assert recommendation.recommendation_type == "budget_constrained"
    assert "no valid purchase price" in recommendation.reason


def test_procurement_with_lead_time_and_demand() -> None:
    start = date(2026, 1, 1)
    observations = [
        DemandObservation(date=start + timedelta(days=i), quantity=10.0)
        for i in range(14)
    ]
    response = procurement_recommendations(
        ProcurementRecommendationsRequest(
            products=[
                ProductContext(
                    product_id=42,
                    product_name="Salt",
                    unit="kg",
                    current_stock=15,
                    low_stock_threshold=10,
                    lead_time_days=5,
                    purchase_price=8,
                )
            ],
            horizon_days=30,
        ),
        {"42": observations},
    )

    rec = response["recommendations"][0]
    # Daily demand = 10, lead time = 5 days -> lead time demand = 50.
    # Current stock = 15. Suggested = 50 - 15 = 35.
    assert rec.recommendation_type == "replenish"
    assert rec.suggested_quantity == 35.0
    assert rec.data_sufficiency in ("limited", "sufficient")


def test_procurement_adds_forecast_rmse_safety_stock_for_lead_time() -> None:
    start = date(2026, 1, 1)
    observations = [
        DemandObservation(date=start + timedelta(days=i), quantity=8.0 if i % 2 == 0 else 12.0)
        for i in range(14)
    ]
    response = procurement_recommendations(
        ProcurementRecommendationsRequest(
            products=[
                ProductContext(
                    product_id=43,
                    product_name="Alternating demand item",
                    unit="kg",
                    current_stock=0,
                    low_stock_threshold=10,
                    lead_time_days=3,
                    purchase_price=8,
                )
            ],
            horizon_days=30,
        ),
        {"43": observations},
    )

    rec = response["recommendations"][0]
    forecast = demand_forecast(
        DemandForecastRequest(
            product=ProductContext(
                product_id=43,
                product_name="Alternating demand item",
                unit="kg",
                current_stock=0,
                low_stock_threshold=10,
                lead_time_days=3,
                purchase_price=8,
            ),
            horizon_days=30,
            observations=observations,
        )
    )
    daily_demand = forecast["predicted_total_quantity"] / 30
    rmse = forecast["evaluation_metrics"]["rmse"]
    expected = (daily_demand * 3) + (rmse * 3.0 ** 0.5)
    assert abs(rec.suggested_quantity - expected) < 0.0002


def test_capi_cost_objective_evaluation() -> None:
    # J = alpha * Cp + beta * Ch + gamma * Cs + delta * Cw
    weights = CapiObjectiveWeights(alpha=1.0, beta=0.10, gamma=2.0, delta=0.5)
    breakdown = evaluate_capi_objective(
        quantity=20.0,
        current_stock=10.0,
        forecast_demand=35.0,
        purchase_price=10.0,
        weights=weights,
    )

    # Cp = 20 * 10 = 200
    assert breakdown.procurement_cost == 200.0
    # post_order = 30. holding = 10 * 0.05 * 30 = 15
    assert breakdown.holding_cost == 15.0
    # unmet_demand = 35 - 30 = 5. lost_sale_penalty = 10 * 1.2 = 12. cs = 5 * 12 = 60
    assert breakdown.stockout_cost == 60.0
    assert breakdown.objective_value_j is not None
    expected_j = (1.0 * 200.0) + (0.10 * 15.0) + (2.0 * 60.0) + (0.5 * 0.0)
    assert abs(breakdown.objective_value_j - expected_j) < 1e-4


def test_capi_objective_without_price_reports_unavailability() -> None:
    breakdown = evaluate_capi_objective(
        quantity=10.0,
        current_stock=5.0,
        forecast_demand=20.0,
        purchase_price=None,
    )
    assert breakdown.objective_value_j is None
    assert any("Purchase price is unavailable" in a for a in breakdown.assumptions)


def test_capi_objective_calculates_verified_expiry_wastage_risk() -> None:
    breakdown = evaluate_capi_objective(
        quantity=20.0,
        current_stock=10.0,
        forecast_demand=35.0,
        purchase_price=10.0,
        expiry_risk_quantity=4.0,
    )

    assert breakdown.wastage_cost == 40.0


def test_procurement_api_validation() -> None:
    response = client.post("/api/v1/ai/procurement-recommendations", json={
        "products": [
            {
                "product_id": -1,  # Invalid
                "product_name": "Test",
                "unit": "kg",
                "current_stock": 5,
                "low_stock_threshold": 2
            }
        ],
        "horizon_days": 30
    })
    assert response.status_code == 422
