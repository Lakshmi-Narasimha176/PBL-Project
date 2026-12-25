import json
import random
import sys
from datetime import date, timedelta
from pathlib import Path

from fastapi.testclient import TestClient

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from app.main import app


def main() -> None:
    random.seed(7)
    today = date.today()
    observations = []
    for day_offset in range(60):
        observation_date = today - timedelta(days=59 - day_offset)
        weekend_boost = 8 if observation_date.weekday() >= 5 else 0
        quantity = 20 + 0.15 * day_offset + weekend_boost + random.uniform(-1, 1)
        observations.append(
            {"date": observation_date.isoformat(), "quantity": round(quantity, 2)}
        )

    product = {
        "product_id": 1,
        "product_name": "Basmati Rice",
        "unit": "kg",
        "current_stock": 120,
        "low_stock_threshold": 40,
        "purchase_price": 85,
        "lead_time_days": 6,
    }

    with TestClient(app) as client:
        forecast_response = client.post(
            "/api/v1/ai/demand-forecast",
            json={
                "product": product,
                "horizon_days": 10,
                "observations": observations,
            },
        )
        forecast_response.raise_for_status()
        forecast = forecast_response.json()
        print(
            json.dumps(
                {
                    "model_or_rule": forecast["model_or_rule"],
                    "predicted_total_quantity": forecast["predicted_total_quantity"],
                    "confidence": forecast["confidence"],
                    "data_sufficiency": forecast["data_sufficiency"],
                    "evaluation_metrics": forecast["evaluation_metrics"],
                },
                indent=2,
            )
        )

        procurement_response = client.post(
            "/api/v1/ai/procurement-recommendations",
            json={
                "products": [product],
                "horizon_days": 10,
                "observations": {"1": observations},
            },
        )
        procurement_response.raise_for_status()
        print(json.dumps(procurement_response.json(), indent=2))


if __name__ == "__main__":
    main()
