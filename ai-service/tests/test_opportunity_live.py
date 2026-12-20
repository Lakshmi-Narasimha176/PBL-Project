"""Exercise the running HTTP service with an isolated, temporary news store."""
from datetime import date, datetime, timedelta, timezone
import os
import socket
import subprocess
import sys
import time

import httpx

from app.services import news


def test_live_procurement_opportunity_is_advisory(tmp_path, monkeypatch):
    store = tmp_path / "news.sqlite"
    monkeypatch.setenv("NEWS_DATABASE_PATH", str(store))
    today = date.today()
    now = datetime.now(timezone.utc).isoformat()
    with socket.socket() as listener:
        listener.bind(("127.0.0.1", 0))
        port = listener.getsockname()[1]
    env = os.environ | {"NEWS_DATABASE_PATH": str(store), "NEWS_COLLECTION_ENABLED": "false"}
    process = subprocess.Popen([sys.executable, "-m", "uvicorn", "app.main:app", "--host", "127.0.0.1",
                                "--port", str(port)], env=env, stdout=subprocess.DEVNULL,
                               stderr=subprocess.DEVNULL)
    try:
        with httpx.Client(base_url=f"http://127.0.0.1:{port}", timeout=10) as client:
            deadline = time.monotonic() + 45
            while time.monotonic() < deadline:
                assert process.poll() is None, "AI service exited before becoming ready"
                try:
                    if client.get("/health").status_code == 200:
                        break
                except httpx.TransportError:
                    pass
                time.sleep(0.2)
            else:
                raise AssertionError("AI service did not become ready")
            payload = {
                "news_locality": "Karnataka", "available_budget": 1000, "horizon_days": 30,
                "products": [{"product_id": 1, "product_name": "Onion", "unit": "kg",
                              "current_stock": 1, "low_stock_threshold": 5, "lead_time_days": 7,
                              "market_area": "Bengaluru", "market_price_source": "Feed",
                              "market_price_history": [{"date": str(today - timedelta(days=5)), "price": 100},
                                                       {"date": str(today), "price": 110}],
                              "supplier_quotes": [{"supplier_id": 2, "supplier_name": "Grower",
                                                   "unit_price": 10, "available_quantity": 500,
                                                   "lead_time_days": 7, "quote_date": str(today)}]}],
                "observations": {"1": [{"date": str(today - timedelta(days=i)), "quantity": 3}
                                         for i in range(1, 36)]},
            }
            endpoint = "/api/v1/ai/procurement-recommendations"
            before = client.post(endpoint, json=payload)
            before.raise_for_status()
            baseline = before.json()["recommendations"][0]
            news.store_articles([dict(headline="Karnataka onion crop shortage", url="https://example.org/onion",
                                      source="PIB", published_at=now, retrieved_at=now,
                                      category="shortage", region="Karnataka")])
            after = client.post(endpoint, json=payload)
            after.raise_for_status()
            result = after.json()["recommendations"][0]
            assert result["news_signals"][0]["url"] == "https://example.org/onion"
            assert result["opportunity"]["status"] == "consider_early_purchase"
            assert result["opportunity"]["confidence"] == "medium"
            assert result["suggested_quantity"] == baseline["suggested_quantity"] > 0
            assert result["current_stock"] == baseline["current_stock"] == 1
            assert result["opportunity"]["estimated_transmission_days"] is None
            assert any("causation" in item for item in result["opportunity"]["limitations"])
            # A headline without comparable observations cannot create a purchase opportunity.
            payload["products"][0]["market_price_history"] = []
            missing = client.post(endpoint, json=payload)
            missing.raise_for_status()
            assert missing.json()["recommendations"][0]["opportunity"]["status"] == "review"
    finally:
        process.terminate()
        try:
            process.wait(timeout=10)
        except subprocess.TimeoutExpired:
            process.kill()
            process.wait(timeout=10)
