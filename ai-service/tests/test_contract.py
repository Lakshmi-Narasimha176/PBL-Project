"""
Contract tests: validate that the EXACT JSON payloads produced by the Java
backend are accepted by the Python FastAPI service, and that responses can be
deserialized by Java.

These tests use the FastAPI TestClient so no live server is required.
Payloads replicate what AiIntegrationService builds using Maps with
snake_case keys and string-formatted decimals (e.g. "10.0000").
"""
from datetime import date, timedelta

import pytest
from fastapi.testclient import TestClient

from app.main import app

client = TestClient(app)


# ---------------------------------------------------------------------------
# Shared helpers
# ---------------------------------------------------------------------------

def minimal_product(product_id: int = 1) -> dict:
    """Minimum valid ProductContext matching Java asProductContextMap output."""
    return {
        "product_id": product_id,
        "product_name": "Rice",
        "sku": None,
        "unit": "kg",
        "current_stock": "10.0000",   # Java sends string via decimalText()
        "low_stock_threshold": "5.0000",
        "purchase_price": None,
        "lead_time_days": None,
        "budget": None,
    }


def product_with_all_fields(product_id: int = 2) -> dict:
    return {
        "product_id": product_id,
        "product_name": "Salt",
        "sku": "SALT-001",
        "unit": "kg",
        "current_stock": "15.0000",
        "low_stock_threshold": "10.0000",
        "purchase_price": "8.0000",
        "lead_time_days": 5,
        "budget": "500.0000",
    }


def observation(day: str, qty: str) -> dict:
    return {"date": day, "quantity": qty}


# ---------------------------------------------------------------------------
# POST /api/v1/ai/inventory-insights
# ---------------------------------------------------------------------------

class TestInventoryInsightsContract:
    def test_accepts_java_payload_with_string_decimals(self):
        """Java sends current_stock etc. as string decimals — must be accepted."""
        response = client.post("/api/v1/ai/inventory-insights", json={
            "products": [minimal_product()]
        })
        assert response.status_code == 200, response.text

    def test_accepts_multiple_products(self):
        response = client.post("/api/v1/ai/inventory-insights", json={
            "products": [minimal_product(1), product_with_all_fields(2)]
        })
        assert response.status_code == 200, response.text

    def test_accepts_null_optional_fields(self):
        """sku, purchase_price, lead_time_days, budget may all be null."""
        p = minimal_product()
        p.update({"sku": None, "purchase_price": None, "lead_time_days": None, "budget": None})
        response = client.post("/api/v1/ai/inventory-insights", json={
            "products": [p]
        })
        assert response.status_code == 200, response.text

    def test_response_contains_analyzed_at_string(self):
        """Java reads analyzed_at as String — response must include it."""
        response = client.post("/api/v1/ai/inventory-insights", json={
            "products": [minimal_product()]
        })
        assert response.status_code == 200
        body = response.json()
        assert "analyzed_at" in body
        assert isinstance(body["analyzed_at"], str), "analyzed_at must be an ISO string"

    def test_response_contains_required_fields(self):
        response = client.post("/api/v1/ai/inventory-insights", json={
            "products": [minimal_product()]
        })
        body = response.json()
        for field in ("analyzed_at", "product_count", "low_stock_count",
                      "out_of_stock_count", "risks"):
            assert field in body, f"Missing field: {field}"

    def test_missing_products_field_returns_422(self):
        response = client.post("/api/v1/ai/inventory-insights", json={})
        assert response.status_code == 422

    def test_empty_products_list_accepted(self):
        """Empty list is valid — Python does not require at least one product."""
        response = client.post("/api/v1/ai/inventory-insights", json={
            "products": []
        })
        assert response.status_code == 200

    def test_negative_product_id_rejected(self):
        p = minimal_product()
        p["product_id"] = -1
        response = client.post("/api/v1/ai/inventory-insights", json={
            "products": [p]
        })
        assert response.status_code == 422

    def test_negative_stock_rejected(self):
        p = minimal_product()
        p["current_stock"] = -1.0
        response = client.post("/api/v1/ai/inventory-insights", json={
            "products": [p]
        })
        assert response.status_code == 422


# ---------------------------------------------------------------------------
# POST /api/v1/ai/demand-forecast
# ---------------------------------------------------------------------------

class TestDemandForecastContract:
    def test_accepts_java_payload_no_history(self):
        """Java sends product context, horizon_days, and empty observations."""
        response = client.post("/api/v1/ai/demand-forecast", json={
            "product": minimal_product(),
            "horizon_days": 30,
            "observations": [],
        })
        assert response.status_code == 200, response.text

    def test_accepts_java_payload_with_string_decimal_observations(self):
        """Java sends observation quantities as string decimals."""
        response = client.post("/api/v1/ai/demand-forecast", json={
            "product": minimal_product(),
            "horizon_days": 14,
            "observations": [
                {"date": "2026-01-01", "quantity": "5.0000"},
                {"date": "2026-01-02", "quantity": "3.0000"},
            ],
        })
        assert response.status_code == 200, response.text

    def test_accepts_omitted_observations(self):
        """observations has a default value — Java omits it when empty."""
        response = client.post("/api/v1/ai/demand-forecast", json={
            "product": minimal_product(),
            "horizon_days": 7,
        })
        assert response.status_code == 200, response.text

    def test_response_contains_required_fields(self):
        response = client.post("/api/v1/ai/demand-forecast", json={
            "product": minimal_product(),
            "horizon_days": 7,
            "observations": [],
        })
        body = response.json()
        for field in ("product_id", "forecast_horizon_days", "predicted_daily_quantities",
                      "predicted_total_quantity", "uncertainty", "confidence",
                      "data_sufficiency", "model_or_rule", "evaluation_metrics", "reason"):
            assert field in body, f"Missing field: {field}"

    def test_missing_product_returns_422(self):
        response = client.post("/api/v1/ai/demand-forecast", json={
            "horizon_days": 30,
            "observations": [],
        })
        assert response.status_code == 422

    def test_invalid_horizon_zero_returns_422(self):
        response = client.post("/api/v1/ai/demand-forecast", json={
            "product": minimal_product(),
            "horizon_days": 0,
            "observations": [],
        })
        assert response.status_code == 422

    def test_invalid_horizon_too_large_returns_422(self):
        response = client.post("/api/v1/ai/demand-forecast", json={
            "product": minimal_product(),
            "horizon_days": 366,
            "observations": [],
        })
        assert response.status_code == 422

    def test_negative_observation_quantity_rejected(self):
        response = client.post("/api/v1/ai/demand-forecast", json={
            "product": minimal_product(),
            "horizon_days": 7,
            "observations": [{"date": "2026-01-01", "quantity": -1.0}],
        })
        assert response.status_code == 422

    def test_null_evaluation_metrics_values_accepted(self):
        """Java reads evaluation_metrics as Map<String, BigDecimal> — nulls allowed."""
        response = client.post("/api/v1/ai/demand-forecast", json={
            "product": minimal_product(),
            "horizon_days": 7,
            "observations": [],
        })
        body = response.json()
        # With no history, metrics contain None values — Java must accept these
        metrics = body["evaluation_metrics"]
        assert isinstance(metrics, dict)


# ---------------------------------------------------------------------------
# POST /api/v1/ai/procurement-recommendations
# ---------------------------------------------------------------------------

class TestProcurementRecommendationsContract:
    def test_accepts_java_payload_no_history(self):
        """Java sends products list, horizon_days, empty observations dict."""
        response = client.post("/api/v1/ai/procurement-recommendations", json={
            "products": [minimal_product()],
            "horizon_days": 30,
            "observations": {},
        })
        assert response.status_code == 200, response.text

    def test_accepts_java_payload_with_history(self):
        """Java sends observations as dict[product_id_str, list[{date, quantity}]]."""
        response = client.post("/api/v1/ai/procurement-recommendations", json={
            "products": [minimal_product(1)],
            "horizon_days": 30,
            "observations": {
                "1": [
                    {"date": "2026-01-01", "quantity": "10.0000"},
                    {"date": "2026-01-02", "quantity": "8.0000"},
                ]
            },
        })
        assert response.status_code == 200, response.text

    def test_accepts_budget_on_product_context(self):
        """Java writes budget onto each product context map when request has availableBudget."""
        p = minimal_product()
        p["purchase_price"] = "10.0000"
        p["budget"] = "50.0000"   # budget = 50, purchase_price = 10 → max 5 units
        p["current_stock"] = "0.0000"
        p["low_stock_threshold"] = "10.0000"
        response = client.post("/api/v1/ai/procurement-recommendations", json={
            "products": [p],
            "horizon_days": 30,
            "observations": {},
        })
        assert response.status_code == 200, response.text
        recs = response.json()["recommendations"]
        assert len(recs) == 1
        # With stock=0, threshold=10, budget=50, price=10 → budget limits to 5 units → budget_constrained
        assert recs[0]["recommendation_type"] == "budget_constrained"

    def test_accepts_lead_time_on_product_context(self):
        """Java writes lead_time_days onto each product context map."""
        start = date(2026, 1, 1)
        obs = [{"date": str(start + timedelta(days=i)), "quantity": "10.0000"}
               for i in range(14)]
        p = minimal_product(42)
        p.update({
            "product_name": "Salt",
            "current_stock": "15.0000",
            "low_stock_threshold": "10.0000",
            "purchase_price": "8.0000",
            "lead_time_days": 5,
        })
        response = client.post("/api/v1/ai/procurement-recommendations", json={
            "products": [p],
            "horizon_days": 30,
            "observations": {"42": obs},
        })
        assert response.status_code == 200, response.text

    def test_accepts_omitted_observations(self):
        """observations defaults to empty dict."""
        response = client.post("/api/v1/ai/procurement-recommendations", json={
            "products": [minimal_product()],
            "horizon_days": 30,
        })
        assert response.status_code == 200, response.text

    def test_accepts_empty_products_list(self):
        response = client.post("/api/v1/ai/procurement-recommendations", json={
            "products": [],
            "horizon_days": 30,
            "observations": {},
        })
        assert response.status_code == 200, response.text

    def test_response_contains_required_fields(self):
        response = client.post("/api/v1/ai/procurement-recommendations", json={
            "products": [minimal_product()],
            "horizon_days": 30,
            "observations": {},
        })
        body = response.json()
        assert "analyzed_at" in body
        assert isinstance(body["analyzed_at"], str), "analyzed_at must be an ISO string"
        assert "recommendations" in body

    def test_negative_product_id_rejected(self):
        p = minimal_product()
        p["product_id"] = 0
        response = client.post("/api/v1/ai/procurement-recommendations", json={
            "products": [p],
            "horizon_days": 30,
            "observations": {},
        })
        assert response.status_code == 422

    def test_missing_products_field_returns_422(self):
        response = client.post("/api/v1/ai/procurement-recommendations", json={
            "horizon_days": 30,
        })
        assert response.status_code == 422

    def test_invalid_horizon_zero_rejected(self):
        response = client.post("/api/v1/ai/procurement-recommendations", json={
            "products": [minimal_product()],
            "horizon_days": 0,
            "observations": {},
        })
        assert response.status_code == 422
