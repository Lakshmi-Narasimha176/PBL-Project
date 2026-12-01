from fastapi.testclient import TestClient

from app.main import app

client = TestClient(app)


def test_health_endpoint() -> None:
    response = client.get("/health")
    assert response.status_code == 200
    data = response.json()
    assert data["status"] == "ok"
    assert data["service"] == "ai-service"
    assert "demand-forecast" in data["supported_capabilities"]
    # Ensure no secrets or internal configuration paths are exposed
    assert "secret" not in data
    assert "password" not in data
    assert "database" not in data
    assert "env" not in data


def test_api_v1_health_endpoint() -> None:
    response = client.get("/api/v1/health")
    assert response.status_code == 200
    data = response.json()
    assert data["status"] == "ok"
    assert data["service"] == "ai-service"


def test_ai_status_endpoint() -> None:
    response = client.get("/api/v1/ai/status")
    assert response.status_code == 200
    data = response.json()
    assert data["status"] == "ok"
    assert "inventory-insights" in data["supported_capabilities"]
    assert "demand-forecast" in data["supported_capabilities"]
    assert "procurement-recommendations" in data["supported_capabilities"]
