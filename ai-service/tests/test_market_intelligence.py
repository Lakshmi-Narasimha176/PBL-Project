from datetime import date, datetime, timedelta, timezone
from fastapi.testclient import TestClient

from app.main import app
from app.schemas.ai import MarketBulletinInput, MarketIntelligenceRequest, MarketPricePoint
from app.services.market_intelligence import analyze_market_intelligence

client = TestClient(app)


def _points(
    commodity: str,
    area: str,
    prices: list[float],
    arrivals: list[float] | None = None,
    start: date | None = None,
    source: str = "data.gov.in AGMARKNET",
) -> list[MarketPricePoint]:
    base = start or (datetime.now(timezone.utc).date() - timedelta(days=len(prices) - 1))
    result = []
    for idx, price in enumerate(prices):
        day = base + timedelta(days=idx)
        result.append(MarketPricePoint(
            commodity=commodity,
            market_area=area,
            market_name="KR Market",
            price=price,
            min_price=round(price * 0.9, 2),
            max_price=round(price * 1.15, 2),
            arrival_quantity=arrivals[idx] if arrivals is not None else None,
            unit="kg",
            price_date=day,
            source=source,
            source_timestamp=datetime.combine(day, datetime.min.time(), tzinfo=timezone.utc).isoformat(),
        ))
    return result


def test_detects_unusual_price_spike_and_arrival_tightening_prediction() -> None:
    # Steady ~30/kg then sharp acceleration + 40% arrival drop -> SPIKE anomaly + INCREASE prediction
    prices = [30.0, 30.5, 29.8, 30.2, 30.0, 31.0, 32.5, 34.0, 36.5, 39.0, 44.0, 48.0]
    arrivals = [100.0] * 8 + [75.0, 60.0, 50.0, 45.0]
    req = MarketIntelligenceRequest(
        observations=_points("Tomato", "Bengaluru", prices, arrivals=arrivals),
        bulletins=[
            MarketBulletinInput(
                commodity="Tomato",
                market_area="Bengaluru",
                bulletin_type="SUPPLY_SHORTAGE",
                severity="HIGH",
                arrival_change_percent=-45.0,
                summary="Heavy rain delayed highway arrivals into KR Market.",
            )
        ],
        horizon_days=14,
    )
    res = analyze_market_intelligence(req)

    assert res["series_analyzed"] == 1
    assert len(res["anomalies"]) >= 1
    assert res["anomalies"][0].direction == "SPIKE"
    assert res["anomalies"][0].z_score >= 2.0

    pred = res["predictions"][0]
    assert pred.predicted_direction == "INCREASE"
    assert pred.estimated_days_to_increase is not None
    assert 1 <= pred.estimated_days_to_increase <= 14
    assert pred.expected_increase_date is not None
    assert pred.sources == ["data.gov.in AGMARKNET"]
    assert not pred.stale
    assert any("arrivals dropped" in e.lower() for e in pred.evidence)
    assert pred.accuracy_status == "evaluated_on_history"
    assert pred.backtest_windows >= 1
    assert pred.backtest_directional_accuracy is not None


def test_stale_market_history_downgrades_confidence() -> None:
    old_start = date(2025, 1, 1)
    prices = [40.0 + i * 0.5 for i in range(15)]
    res = analyze_market_intelligence(
        MarketIntelligenceRequest(
            observations=_points("Onion", "Pune", prices, start=old_start, source="Manual CSV"),
            horizon_days=14,
        )
    )
    pred = res["predictions"][0]
    assert pred.stale is True
    assert pred.confidence == "low"
    assert any("older than 7 days" in e for e in pred.evidence)


def test_insufficient_market_observations_reports_honestly() -> None:
    res = analyze_market_intelligence(
        MarketIntelligenceRequest(
            observations=_points("Coriander", "Mysuru", [25.0, 26.0, 25.5]),
            horizon_days=14,
        )
    )
    pred = res["predictions"][0]
    assert pred.data_sufficiency == "insufficient"
    assert pred.predicted_direction == "STABLE"
    assert pred.estimated_days_to_increase is None
    assert pred.accuracy_status == "unvalidated_insufficient_history"


def test_market_series_do_not_mix_market_unit_definition_or_currency() -> None:
    start = datetime.now(timezone.utc).date() - timedelta(days=9)
    observations = _points("Rice", "Bengaluru", [40.0 + i for i in range(10)], start=start)
    observations += [point.model_copy(update={"market_name": "Other Mandi"}) for point in observations]
    observations += [point.model_copy(update={"price_definition": "SUPPLIER_QUOTE"}) for point in observations[:10]]
    observations += [point.model_copy(update={"unit": "quintal", "market_name": "Another Mandi"}) for point in observations[:10]]
    observations += [point.model_copy(update={"currency": "USD"}) for point in observations[:10]]

    result = analyze_market_intelligence(MarketIntelligenceRequest(observations=observations, horizon_days=14))

    assert result["series_analyzed"] == 5


def test_market_intelligence_api_endpoint_contract() -> None:
    today = datetime.now(timezone.utc).date()
    obs = [
        {
            "commodity": "Brinjal",
            "market_area": "Jaipur",
            "market_name": "Muhana Mandi",
            "price": 22.0 + i * 0.8,
            "unit": "kg",
            "price_date": (today - timedelta(days=11 - i)).isoformat(),
            "source": "data.gov.in AGMARKNET",
        }
        for i in range(12)
    ]
    response = client.post("/api/v1/ai/market-intelligence", json={
        "observations": obs,
        "bulletins": [],
        "festivals": [],
        "horizon_days": 14,
    })
    assert response.status_code == 200, response.text
    body = response.json()
    assert body["series_analyzed"] == 1
    assert body["predictions"][0]["commodity"] == "Brinjal"
    assert body["predictions"][0]["predicted_direction"] == "INCREASE"
