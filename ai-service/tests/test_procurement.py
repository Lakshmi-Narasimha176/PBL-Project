from datetime import date, timedelta
from fastapi.testclient import TestClient

from app.main import app
from app.schemas.ai import (
    DemandForecastRequest,
    DemandObservation,
    FestivalContext,
    MarketPriceObservation,
    ProcurementRecommendationsRequest,
    ProductContext,
    SupplierQuoteContext,
)
from app.services.ai_service import demand_forecast, procurement_recommendations
from app.services.capi import (
    CapiObjectiveWeights,
    evaluate_capi_objective,
)

client = TestClient(app)


def test_procurement_uses_recent_market_trend_to_explain_timing_without_claiming_certainty() -> None:
    today = date.today()
    history = [MarketPriceObservation(date=today - timedelta(days=offset), price=100 - offset)
               for offset in range(14, -1, -1)]
    response = procurement_recommendations(
        ProcurementRecommendationsRequest(products=[ProductContext(
            product_id=1, product_name="Rice", unit="kg", current_stock=4, low_stock_threshold=5,
            purchase_price=12, lead_time_days=7, market_price=100,
            market_price_history=history,
        )]),
        {},
    )
    recommendation = response["recommendations"][0]
    assert recommendation.market_price_forecast > 100
    assert recommendation.market_price_change_percent > 0
    assert recommendation.market_price_timing == "consider_purchase_before_projected_increase"
    assert "not a guaranteed future price" in recommendation.reason


def test_supplier_quote_is_selected_and_quantity_is_capped_to_availability() -> None:
    response = procurement_recommendations(
        ProcurementRecommendationsRequest(products=[ProductContext(
            product_id=1, product_name="Rice", unit="kg", current_stock=1, low_stock_threshold=10,
            purchase_price=12, lead_time_days=4, supplier_quotes=[SupplierQuoteContext(
                supplier_id=7, supplier_name="Local Grain Co", unit_price=9.5, available_quantity=5,
                lead_time_days=3, quote_date=date.today(), valid_until=date.today() + timedelta(days=5),
                reliability_score=80, reliability_sample_size=10,
            )],
        )]),
        {},
    )

    recommendation = response["recommendations"][0]
    assert recommendation.suggested_supplier == "Local Grain Co"
    assert recommendation.suggested_supplier_id == 7
    assert recommendation.supplier_quote_price == 9.5
    assert recommendation.supplier_lead_time_days == 3
    assert recommendation.suggested_quantity == 5
    assert "capped to that availability" in recommendation.reason
    assert recommendation.expected_cost == 47.5


def test_supplier_selection_prefers_faster_quote_when_stock_wont_cover_lead_time() -> None:
    first_day = date.today() - timedelta(days=35)
    observations = {"1": [DemandObservation(date=first_day + timedelta(days=offset), quantity=5.0)
                          for offset in range(35)]}
    response = procurement_recommendations(
        ProcurementRecommendationsRequest(products=[ProductContext(
            product_id=1, product_name="Rice", unit="kg", current_stock=0, low_stock_threshold=2,
            purchase_price=12, lead_time_days=10, supplier_quotes=[
                SupplierQuoteContext(supplier_id=1, supplier_name="Cheaper, slower", unit_price=6,
                    available_quantity=100, lead_time_days=10, quote_date=date.today()),
                SupplierQuoteContext(supplier_id=2, supplier_name="Fast delivery", unit_price=8,
                    available_quantity=100, lead_time_days=2, quote_date=date.today()),
            ],
        )], horizon_days=7),
        observations,
    )

    recommendation = response["recommendations"][0]
    assert recommendation.suggested_supplier == "Fast delivery"
    assert recommendation.supplier_lead_time_days == 2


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


def test_festival_event_product_ids_limit_demand_uplift_to_associated_products() -> None:
    start = date.today() - timedelta(days=35)
    observations = {
        str(product_id): [
            DemandObservation(date=start + timedelta(days=offset), quantity=1.0)
            for offset in range(35)
        ]
        for product_id in (1, 2)
    }
    festival_day = date.today() + timedelta(days=1)
    response = procurement_recommendations(
        ProcurementRecommendationsRequest(
            products=[
                ProductContext(product_id=1, product_name="Linked product", unit="kg",
                    current_stock=10, low_stock_threshold=1, lead_time_days=1, purchase_price=1),
                ProductContext(product_id=2, product_name="Unlinked product", unit="kg",
                    current_stock=10, low_stock_threshold=1, lead_time_days=1, purchase_price=1),
            ],
            horizon_days=7,
            festivals=[FestivalContext(name="Local fair", start_date=festival_day,
                end_date=festival_day, demand_uplift=2, product_ids=[1])],
        ),
        observations,
    )

    linked, unlinked = response["recommendations"]
    assert linked.forecast_demand > unlinked.forecast_demand
    assert unlinked.forecast_demand == 7.0


def test_festival_event_without_product_associations_does_not_change_any_product_forecast() -> None:
    start = date.today() - timedelta(days=35)
    observations = [
        DemandObservation(date=start + timedelta(days=offset), quantity=1.0)
        for offset in range(35)
    ]
    response = procurement_recommendations(
        ProcurementRecommendationsRequest(
            products=[ProductContext(product_id=3, product_name="Rice", unit="kg",
                current_stock=10, low_stock_threshold=1, lead_time_days=1, purchase_price=1)],
            horizon_days=7,
            festivals=[FestivalContext(name="Unassociated event", start_date=date.today() + timedelta(days=1),
                end_date=date.today() + timedelta(days=1), demand_uplift=4)],
        ),
        {"3": observations},
    )

    assert response["recommendations"][0].forecast_demand == 7.0


def test_historical_product_festival_context_changes_forecast_and_explains_signal() -> None:
    start = date.today() - timedelta(days=35)
    observations = [
        DemandObservation(date=start + timedelta(days=offset), quantity=1.0)
        for offset in range(35)
    ]
    response = procurement_recommendations(
        ProcurementRecommendationsRequest(products=[
            ProductContext(product_id=7, product_name="Festival product", unit="kg",
                current_stock=10, low_stock_threshold=1, lead_time_days=1, purchase_price=1,
                festival_calendar_event="Diwali", festival_demand_factor=2,
                festival_days_until=1, festival_duration_days=1, festival_confidence="medium")
        ], horizon_days=7),
        {"7": observations},
    )

    recommendation = response["recommendations"][0]
    assert recommendation.forecast_demand == 8.0
    assert "Diwali" in recommendation.reason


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
    # Fourteen stale observations do not qualify for confident model selection.
    assert rec.confidence == 'low'


def test_procurement_adds_forecast_rmse_safety_stock_for_lead_time() -> None:
    start = date(2026, 1, 1)
    observations = [
        DemandObservation(date=start + timedelta(days=i), quantity=8.0 if i % 2 == 0 else 12.0)
        for i in range(56)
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
    assert rec.forecast_model == forecast["model_or_rule"]
    assert rec.forecast_validation_wape == forecast["evaluation_metrics"]["wape"]
    assert rec.forecast_validation_bias == forecast["evaluation_metrics"]["bias"]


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


def test_festival_quote_budget_and_low_confidence_are_reflected_together() -> None:
    today = date.today()
    observations = {"91": [
        DemandObservation(date=today - timedelta(days=offset), quantity=5.0)
        for offset in range(59, -1, -1)
    ]}
    product = ProductContext(
        product_id=91, product_name="Fresh greens", unit="kg", current_stock=0,
        outstanding_purchase_quantity=3, low_stock_threshold=4, lead_time_days=8,
        purchase_price=12, budget=60, expiry_risk_quantity=2,
        festival_calendar_event="Local festival", festival_demand_factor=1.5,
        festival_days_until=1, festival_duration_days=1, festival_confidence="low",
        supplier_quotes=[SupplierQuoteContext(
            supplier_id=92, supplier_name="Nearby Produce", unit_price=9,
            available_quantity=4, lead_time_days=2, quote_date=today,
            valid_until=today + timedelta(days=3),
        )],
    )
    response = procurement_recommendations(
        ProcurementRecommendationsRequest(products=[product], horizon_days=14), observations
    )
    without_open_purchase = procurement_recommendations(
        ProcurementRecommendationsRequest(products=[product.model_copy(
            update={"outstanding_purchase_quantity": 0}
        )], horizon_days=14), observations,
    )["recommendations"][0]
    recommendation = response["recommendations"][0]
    assert recommendation.confidence == "low"
    assert recommendation.suggested_quantity <= without_open_purchase.suggested_quantity
    assert recommendation.suggested_supplier == "Nearby Produce"
    assert recommendation.supplier_lead_time_days == 2
    assert recommendation.suggested_quantity <= 4
    assert recommendation.suggested_quantity * 9 <= 60
    assert "Local festival" in recommendation.reason
    assert recommendation.forecast_model is not None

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


def test_insufficient_history_recommendation_responds_to_stock_and_open_orders() -> None:
    product = ProductContext(
        product_id=910,
        product_name="Insufficient history staple",
        unit="kg",
        current_stock=1,
        low_stock_threshold=5,
    )
    baseline = procurement_recommendations(
        ProcurementRecommendationsRequest(products=[product], horizon_days=7), {},
    )["recommendations"][0]
    higher_stock = procurement_recommendations(
        ProcurementRecommendationsRequest(products=[product.model_copy(update={"current_stock": 4})], horizon_days=7), {},
    )["recommendations"][0]
    incoming_stock = procurement_recommendations(
        ProcurementRecommendationsRequest(products=[product.model_copy(update={"outstanding_purchase_quantity": 4})], horizon_days=7), {},
    )["recommendations"][0]

    assert baseline.data_sufficiency == "insufficient"
    assert baseline.suggested_quantity == 4
    assert higher_stock.suggested_quantity == 1
    assert incoming_stock.suggested_quantity == 0
    assert incoming_stock.recommendation_type == "insufficient_data"


def test_actual_supplier_delivery_duration_increases_lead_time_need() -> None:
    today = date.today()
    observations = {"913": [
        DemandObservation(date=today - timedelta(days=offset), quantity=5.0)
        for offset in range(59, -1, -1)
    ]}
    product = ProductContext(
        product_id=913, product_name="Delivery duration staple", unit="kg",
        current_stock=0, low_stock_threshold=1, purchase_price=10,
        supplier_quotes=[SupplierQuoteContext(
            supplier_id=914, supplier_name="Measured supplier", unit_price=10,
            available_quantity=1000, lead_time_days=2, quote_date=today,
            average_actual_delivery_days=12, delivery_duration_sample_size=6,
        )],
    )
    response = procurement_recommendations(
        ProcurementRecommendationsRequest(products=[product], horizon_days=14), observations,
    )["recommendations"][0]
    no_delivery_history = procurement_recommendations(
        ProcurementRecommendationsRequest(products=[product.model_copy(update={
            "supplier_quotes": [product.supplier_quotes[0].model_copy(update={
                "average_actual_delivery_days": None, "delivery_duration_sample_size": None,
            })],
        })], horizon_days=14), observations,
    )["recommendations"][0]

    assert response.suggested_quantity > no_delivery_history.suggested_quantity
    assert response.supplier_average_actual_delivery_days == 12
    assert response.supplier_delivery_duration_sample_size == 6
    assert response.suggested_quantity > 0
    assert "historical average is used as a conservative lead-time floor" in response.reason
