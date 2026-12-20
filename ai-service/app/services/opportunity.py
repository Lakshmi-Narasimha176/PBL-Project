"""Conservative purchasing review signals. News never changes order quantities."""
from datetime import date, timedelta
import re
from statistics import correlation, StatisticsError

REGION_NAMES = ("Karnataka", "Maharashtra", "Andhra Pradesh", "Telangana", "Tamil Nadu",
                "Kerala", "Gujarat", "Punjab", "Haryana", "Rajasthan", "Madhya Pradesh",
                "Uttar Pradesh", "West Bengal", "Odisha", "Bihar")
PRESSURE = ("shortage", "scarcity", "crop loss", "crop damage", "flood", "drought",
            "supply disruption", "transport strike", "export ban", "prices rise", "prices surge",
            "price hike", "prices climb", "prices soar")
CONTRARY = ("prices fall", "prices ease", "prices drop", "price cut", "supply improves",
            "record harvest", "no shortage", "shortage fears ease")


def mentions(text, phrase):
    return re.search(r"(?<!\w)" + re.escape(phrase.casefold()) + r"(?!\w)", text.casefold()) is not None


def historical_lag(product, regions, today):
    """Explore same-source daily price changes. This does not establish causality."""
    if not regions or not product.market_price_source or product.market_area_fallback or product.market_price_is_stale:
        return None
    local = {p.date: p.price for p in product.market_price_history
             if today - timedelta(days=89) <= p.date <= today and p.price > 0}
    regional = {}
    for point in product.regional_market_history:
        if (point.source.casefold() != product.market_price_source.casefold()
                or not any(mentions(point.area, region) for region in regions)
                or not today - timedelta(days=89) <= point.date <= today or point.price <= 0):
            continue
        regional.setdefault((point.area, point.market_name), {})[point.date] = point.price

    def returns(prices):
        return {day: value / prices[day - timedelta(days=1)] - 1
                for day, value in prices.items() if day - timedelta(days=1) in prices}

    local_returns = returns(local)
    best = None
    for (area, market), prices in regional.items():
        if not prices or (today - max(prices)).days > 7:
            continue
        upstream = returns(prices)
        for lag in range(1, 15):
            days = [day for day in upstream if day in local_returns and day + timedelta(days=lag) in local_returns]
            if len(days) < 12:
                continue
            try:
                shifted = correlation([upstream[d] for d in days], [local_returns[d + timedelta(days=lag)] for d in days])
                same_day = correlation([upstream[d] for d in days], [local_returns[d] for d in days])
            except StatisticsError:
                continue
            if shifted >= 0.65 and shifted >= same_day + 0.10 and (best is None or shifted > best[0]):
                recent = sorted(day for day in prices if today - timedelta(days=7) <= day <= today)
                change = (prices[recent[-1]] / prices[recent[0]] - 1) * 100 if len(recent) >= 2 else None
                best = (shifted, lag, f"{market}, {area}", len(days), change)
    return best


def assess_opportunity(product, news, suggested, budget, supplier, daily_demand, today=None):
    today = today or date.today()
    evidence = []
    regions = set()
    producing_regions = set()
    pressure = False
    seasonal = False
    for signal in news:
        title = signal["headline"]
        mentioned = {region for region in REGION_NAMES if mentions(title, region)}
        regions.update(mentioned)
        lower = title.casefold()
        if any(term in lower for term in ("crop", "harvest", "grower", "production", "cultivation", "farmer")):
            producing_regions.update(mentioned)
        directional = any(term in lower for term in PRESSURE) and not any(term in lower for term in CONTRARY)
        pressure |= directional
        seasonal |= signal["category"] == "festival"
        evidence.append(f"{signal['source']} ({signal['published_at'][:10]}): {title}"
                        + (" [possible supply or price pressure]" if directional else " [context only]"))

    # Compare like-for-like observations from the selected market. A fallback area
    # cannot establish a change in the owner's locality.
    prices = {point.date: point.price for point in product.market_price_history
              if today - timedelta(days=14) <= point.date <= today and point.price > 0}
    dates = sorted(prices)
    local_change = None
    if (not product.market_area_fallback and not product.market_price_is_stale and product.market_area
            and product.market_price_source
            and len(dates) >= 2 and (today - dates[-1]).days <= 7):
        local_change = round((prices[dates[-1]] / prices[dates[0]] - 1) * 100, 2)
        evidence.append(f"Recorded {product.market_area} price change {local_change:+.2f}% "
                        f"from {dates[0]} to {dates[-1]} ({product.market_price_source or 'source unavailable'}).")
    else:
        evidence.append("Recent comparable observations for the selected local market are insufficient.")

    if product.festival_demand_factor is not None and product.festival_demand_factor > 1:
        seasonal = True
        evidence.append(f"Historical {product.festival_calendar_event} demand factor "
                        f"{product.festival_demand_factor:.2f} for the linked event.")
    if regions:
        evidence.append("Regions mentioned in headlines: " + ", ".join(sorted(regions))
                        + ". Their role in the shop's supply chain is unconfirmed.")
    if producing_regions:
        evidence.append("Regions mentioned alongside production terms: " + ", ".join(sorted(producing_regions))
                        + ". Verify the actual supplier origin.")

    quantity = float(suggested or 0)
    quote = supplier
    quote_current = bool(quote and quote.unit_price > 0 and quote.available_quantity >= quantity
                         and today - timedelta(days=7) <= quote.quote_date <= today and (quote.valid_until is None
                         or quote.valid_until >= today))
    affordable = bool(quote_current and budget is not None and quantity * quote.unit_price <= budget)
    coverage = (product.current_stock + product.outstanding_purchase_quantity) / daily_demand \
        if daily_demand is not None and daily_demand > 0 else None
    lead = quote.lead_time_days if quote_current else None
    near_need = coverage is not None and lead is not None and coverage <= lead + 7
    if coverage is not None:
        evidence.append(f"Estimated stock coverage including open orders is {coverage:.1f} days.")
    if quote_current:
        evidence.append(f"Quote from {quote.supplier_name}: {quote.unit_price:.4f} per {product.unit}, "
                        f"{lead} day lead time, {quote.available_quantity:g} available.")
    if budget is not None:
        evidence.append(f"Remaining budget is ₹{budget:.2f}.")
    if product.expiry_risk_quantity > 0:
        evidence.append(f"{product.expiry_risk_quantity:g} {product.unit} is at expiry risk.")

    # A headline and a local price rise are independent observations, not
    # evidence of a causal transmission delay.
    lag = historical_lag(product, regions, today)
    price_support = (local_change is not None and local_change >= 3) or (
        local_change is not None and lag is not None and lag[4] is not None and lag[4] >= 3)
    candidate = (bool(news) and pressure and price_support
                 and quantity > 0 and quote_current and affordable and near_need
                 and product.expiry_risk_quantity == 0)
    status = "consider_early_purchase" if candidate else "review" if pressure or seasonal else "no_signal"
    limitations = ["Headline associations do not prove local price changes or causation."]
    if lag:
        evidence.append(f"Exploratory {lag[1]} day lead from {lag[2]} daily price changes to local changes "
                        f"(correlation {lag[0]:.2f}, {lag[3]} paired days). This is a historical association.")
        if lag[4] is not None:
            evidence.append(f"Recorded {lag[2]} price change over the last seven days is {lag[4]:+.2f}%.")
        limitations.append("The lead was selected across multiple lags and has no out-of-sample validation.")
    else:
        limitations.append("Comparable paired regional and local history does not support a delay estimate.")
    if not quote_current:
        limitations.append("A current quote with sufficient availability is missing.")
    if budget is None:
        limitations.append("No budget was supplied.")
    if coverage is None:
        limitations.append("Sales velocity is insufficient to estimate stock coverage.")
    if product.expiry_risk_quantity > 0:
        limitations.append("Existing expiry exposure warrants review before buying earlier.")
    if candidate:
        evidence.append("The existing replenishment quantity fits the quote and budget and is near the estimated need date.")
    return dict(status=status, confidence="medium" if candidate and local_change is not None and local_change >= 3 else "low",
                reported_regions=sorted(regions), producing_regions=sorted(producing_regions), local_observed_change_percent=local_change,
                estimated_transmission_days=lag[1] if lag else None, stock_coverage_days=round(coverage, 2) if coverage is not None else None,
                supplier_lead_days=lead, evidence=evidence, limitations=limitations)
