# Real-world observation and festival validation

**Status:** Indian kirana sales history remains unavailable. `docs/local-retailer-daily-data-template.csv` contains only its header. FreshRetailNet-50K is proxy grocery evidence. Market-price records are retained as dated observations for current context and anomaly detection; SmartStock does not calculate or expose future market-price predictions.

## Market-price observations

Collect dated observations with at least:

- commodity, market, state/district, source record ID, observed price, unit, price definition and currency;
- observation date, import timestamp and revision metadata; and
- shop authorization for any shop-owned data.

Keep each source's price definition distinct. Do not combine different units, market identities or price definitions into one series. Retain source dates and revisions so freshness, historical change and anomaly detection remain auditable.

Validate provider authentication, source freshness, unit normalization and outage recovery with deployed services before relying on imported observations. A successful import does not establish commercial accuracy.

## Demand forecasts and procurement outcomes
