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


def test_ai_status_endpoint(monkeypatch) -> None:
    monkeypatch.delenv("AI_SERVICE_TOKEN", raising=False)
    response = client.get("/api/v1/ai/status")
    assert response.status_code == 200
    data = response.json()
    assert data["status"] == "ok"
    assert "inventory-insights" in data["supported_capabilities"]
    assert "demand-forecast" in data["supported_capabilities"]
    assert "procurement-recommendations" in data["supported_capabilities"]


def test_ai_status_allows_local_development_without_token(monkeypatch) -> None:
    monkeypatch.delenv("AI_SERVICE_TOKEN", raising=False)
    assert client.get("/api/v1/ai/status").status_code == 200


def test_ai_status_requires_matching_internal_token(monkeypatch) -> None:
    monkeypatch.setenv("AI_SERVICE_TOKEN", "integration-secret")
    assert client.get("/api/v1/ai/status").status_code == 401
    assert client.get("/api/v1/ai/status", headers={"Authorization": "Bearer wrong"}).status_code == 401
    response = client.get("/api/v1/ai/status", headers={"Authorization": "Bearer integration-secret"})
    assert response.status_code == 200


def test_ai_status_exposes_market_intelligence(monkeypatch) -> None:
    monkeypatch.delenv("AI_SERVICE_TOKEN", raising=False)
    assert "market-intelligence" in client.get("/api/v1/ai/status").json()["supported_capabilities"]
