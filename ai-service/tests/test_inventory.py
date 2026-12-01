from fastapi.testclient import TestClient

from app.main import app
from app.schemas.ai import InventoryInsightsRequest, ProductContext
from app.services.ai_service import inventory_insights

client = TestClient(app)


def test_inventory_risk_distinguishes_out_of_stock_and_threshold() -> None:
    result = inventory_insights(InventoryInsightsRequest(products=[
        ProductContext(
            product_id=1,
            product_name="Rice",
            unit="kg",
            current_stock=0,
            low_stock_threshold=5,
        ),
        ProductContext(
            product_id=2,
            product_name="Sugar",
            unit="kg",
            current_stock=3,
            low_stock_threshold=5,
        ),
        ProductContext(
            product_id=3,
            product_name="Tea",
            unit="kg",
            current_stock=10,
            low_stock_threshold=5,
        ),
    ]))

    assert result["out_of_stock_count"] == 1
    assert result["low_stock_count"] == 1
    assert result["product_count"] == 3
    assert result["risks"][0].risk_type == "out_of_stock"
    assert result["risks"][1].risk_type == "approaching_threshold"
    assert result["risks"][2].risk_type == "healthy"


def test_inventory_insights_deterministic_behavior() -> None:
    request = InventoryInsightsRequest(products=[
        ProductContext(
            product_id=1,
            product_name="Wheat Flour",
            unit="kg",
            current_stock=2,
            low_stock_threshold=5,
        )
    ])
    result1 = inventory_insights(request)
    result2 = inventory_insights(request)
    assert result1["low_stock_count"] == result2["low_stock_count"]
    assert result1["risks"][0].risk_type == result2["risks"][0].risk_type
    assert result1["risks"][0].suggested_procurement is None if hasattr(result1["risks"][0], "suggested_procurement") else True


def test_inventory_insights_api_validation() -> None:
    # Invalid negative stock should be rejected with 422 Unprocessable Entity
    response = client.post("/api/v1/ai/inventory-insights", json={
        "products": [
            {
                "product_id": 1,
                "product_name": "Invalid Product",
                "unit": "kg",
                "current_stock": -5,
                "low_stock_threshold": 2
            }
        ]
    })
    assert response.status_code == 422

    # Missing product_id should be rejected
    response = client.post("/api/v1/ai/inventory-insights", json={
        "products": [
            {
                "product_name": "Missing ID",
                "unit": "kg",
                "current_stock": 5,
                "low_stock_threshold": 2
            }
        ]
    })
    assert response.status_code == 422
