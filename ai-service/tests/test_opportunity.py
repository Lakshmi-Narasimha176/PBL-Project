from datetime import date, timedelta
import random

import pytest

from app.schemas.ai import ProductContext, SupplierQuoteContext, MarketPriceObservation, RegionalMarketObservation
from app.services.opportunity import assess_opportunity, historical_lag


TODAY = date(2026, 12, 15)
NEWS = [dict(headline="Karnataka onion crop shortage", source="PIB",
             published_at="2026-12-14T10:00:00Z", category="shortage")]


def product(**changes):
    values = dict(product_id=1, product_name="Onion", unit="kg", current_stock=4,
                  low_stock_threshold=10, market_area="Bengaluru", market_price_source="Feed",
                  market_price_history=[MarketPriceObservation(date=TODAY - timedelta(days=5), price=100),
                                        MarketPriceObservation(date=TODAY, price=110)])
    return ProductContext(**(values | changes))


def quote(**changes):
    values = dict(supplier_id=2, supplier_name="Grower", unit_price=10,
                  available_quantity=100, lead_time_days=3, quote_date=TODAY)
    return SupplierQuoteContext(**(values | changes))


def assess(p=None, news=None, quantity=5, budget=100, supplier=None, velocity=2):
    return assess_opportunity(p or product(), NEWS if news is None else news, quantity, budget,
                              supplier or quote(), velocity, TODAY)


def test_pressure_geography_and_evidence_are_explicit():
    result = assess()
    assert result["status"] == "consider_early_purchase"
    assert result["confidence"] == "medium"
    assert result["reported_regions"] == ["Karnataka"]
    assert result["producing_regions"] == ["Karnataka"]
    assert result["local_observed_change_percent"] == 10
    assert result["estimated_transmission_days"] is None
    assert result["stock_coverage_days"] == 2
    assert result["supplier_lead_days"] == 3
    assert any("PIB (2026-12-14)" in item for item in result["evidence"])
    assert any("unconfirmed" in item for item in result["evidence"])
    assert any("causation" in item for item in result["limitations"])


def test_seasonal_context_and_contrary_headlines_do_not_trigger_purchase():
    seasonal = product(festival_calendar_event="Deepavali", festival_demand_factor=1.5,
                       festival_days_until=3, festival_duration_days=2, festival_confidence="low")
    result = assess(seasonal, news=[dict(NEWS[0], headline="Festival onion demand", category="festival")])
    assert result["status"] == "review"
    assert any("Historical Deepavali demand factor 1.50" in item for item in result["evidence"])
    contrary = assess(news=[dict(NEWS[0], headline="Karnataka onion shortage fears ease; prices fall")])
    assert contrary["status"] == "no_signal"
    assert assess(news=[])["status"] == "no_signal"


@pytest.mark.parametrize("changes", [
    {"market_area_fallback": True}, {"market_price_is_stale": True},
    {"market_area": None}, {"market_price_source": None},
    {"market_price_history": [MarketPriceObservation(date=TODAY, price=110)]},
    {"market_price_history": [MarketPriceObservation(date=TODAY - timedelta(days=14), price=100),
                              MarketPriceObservation(date=TODAY - timedelta(days=8), price=110)]},
])
def test_missing_or_stale_local_observations_do_not_support_purchase(changes):
    result = assess(product(**changes))
    assert result["status"] == "review"
    assert result["confidence"] == "low"
    assert result["local_observed_change_percent"] is None
    assert any("insufficient" in item for item in result["evidence"])


@pytest.mark.parametrize("kwargs", [
    {"budget": None}, {"budget": 49}, {"quantity": 0}, {"velocity": None}, {"velocity": 0},
    {"supplier": quote(available_quantity=4)}, {"supplier": quote(unit_price=0)},
    {"supplier": quote(quote_date=TODAY - timedelta(days=8))},
    {"supplier": quote(valid_until=TODAY - timedelta(days=1))},
    {"p": product(current_stock=100)}, {"p": product(outstanding_purchase_quantity=100)},
    {"p": product(expiry_risk_quantity=1)},
])
def test_operational_constraints_block_early_purchase(kwargs):
    result = assess(**kwargs)
    assert result["status"] == "review"
    assert result["confidence"] == "low"


def test_historical_delay_requires_comparable_paired_history():
    rng = random.Random(17)
    days = [TODAY - timedelta(days=65 - i) for i in range(66)]
    changes = [rng.uniform(-0.03, 0.03) for _ in days]
    upstream, local = [100.0], [100.0]
    for i in range(1, len(days)):
        upstream.append(upstream[-1] * (1 + changes[i]))
        local.append(local[-1] * (1 + (changes[i - 3] if i >= 4 else 0)))
    history = [MarketPriceObservation(date=d, price=p) for d, p in zip(days, local)]
    regional = [RegionalMarketObservation(date=d, price=p, area="Maharashtra", market_name="Pune", source="Feed")
                for d, p in zip(days, upstream)]
    p = product(market_price_history=history, regional_market_history=regional)
    lag = historical_lag(p, {"Maharashtra"}, TODAY)
    assert lag is not None and lag[1] == 3 and lag[0] > 0.99
    assert lag[2] == "Pune, Maharashtra" and lag[3] >= 12
    assert historical_lag(p, {"Karnataka"}, TODAY) is None
    assert historical_lag(p.model_copy(update={"market_price_source": "Other"}), {"Maharashtra"}, TODAY) is None
    assert historical_lag(p.model_copy(update={"market_price_history": history[-5:]}), {"Maharashtra"}, TODAY) is None
    assert historical_lag(p.model_copy(update={"market_area_fallback": True}), {"Maharashtra"}, TODAY) is None
    result = assess(p, news=[dict(NEWS[0], headline="Maharashtra onion crop shortage")])
    assert result["estimated_transmission_days"] == 3
    assert any("out-of-sample" in item for item in result["limitations"])
