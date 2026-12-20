# SmartStock real-world validation and implementation status

This plan separates software behavior from external configuration and field evidence. The repository currently has no authorized Indian kirana market-price or daily sales dataset. `docs/local-retailer-daily-data-template.csv` is header-only. FreshRetailNet-50K remains proxy grocery evidence, not local-retailer evidence.

## Market data providers

The Java backend now routes Data.gov.in AGMARKNET, explicit secondary feeds, packaged-grocery feeds, manual entries, and CSV imports through a shared validated `MarketObservation` record. Provider price definition, currency, state, source ID, original amount/unit, observation date, and ingestion timestamp are retained. Supported unit-rate conversions preserve the factor and rule version: quintal/kg/g to INR per kg, and litre/ml to INR per litre. Pack, piece, unknown, and cross-dimension conversions remain unnormalized. AI market series are separated by commodity, market identity, unit, price definition, currency, and product type.

AGMARKNET requests use the configured resource UUID and bounded pages, timeout, and retry/backoff. HTTP 401/403 diagnostics direct operators to check both the key and resource API activation; 404 is reported as endpoint/configuration error; 429 and server/timeouts are retried briefly and then deferred to the next schedule. Secondary and packaged providers must use the documented `records` JSON contract. Missing market identity, date, unit, or price is rejected. Open Food Facts is metadata enrichment only.

`GET /api/v1/market-prices/providers` reports setup and most recent persisted sync outcome. A configured provider with no recorded attempt is not described as live-ready. Provider activation and real import continue to require live credentials and provider availability. Do not count mock HTTP server tests as live-provider verification.

### Required live-provider evidence

1. Enable the AGMARKNET resource API in the Data.gov.in portal and configure `DATA_GOV_IN_API_KEY` in a secret store. Never paste the key into source control or logs.
2. Call the authenticated sync using a real shop state/district and mapped commodities. Retain sanitized provider status and imported market/date/count details.
3. Compare stored observations with the provider's original records, including modal-price definition, original quintal unit, market, state, arrival date, and source record identity.
4. Configure actual secondary and packaged providers. Verify their JSON schema, price definition, currency, market scope, pack sizes, and source identity before enabling scheduled sync.
5. Observe repeated scheduled imports, provider failure, recovery, duplicate suppression, and stale-data warnings over multiple days.

## Price forecasting evaluation

Use `ai-service/scripts/validate_market_prices.py` with an authorized CSV containing `commodity,market_id,market_name,state,observation_date,price,unit,price_definition,currency,source,source_record_id`. Each evaluation series is split by market, unit, definition, currency, commodity, and source. It evaluates the production price-trend method against last-observation and trailing seven-observation median baselines at 7, 14, and 30 calendar-day horizons. The evaluator uses only rows available at the forecast origin; target observations occur at or after the horizon, with an explicit tolerance window. Output retains the input SHA-256, per-series/horizon counts, unmatched origins, MAE, median absolute error, WAPE when defined, signed bias, directional accuracy, and increase precision/recall/false-positive rate at a predeclared threshold.

Example:

```powershell
cd ai-service
pytest tests/test_market_price_evaluation.py
python -m scripts.validate_market_prices C:\path\to\authorized-market-observations.csv `
  --output C:\path\to\market-evaluation.json --horizons 7 14 30 --threshold-percent 3
```

Do not report accuracy until future observations are available for matched market identity, price definition, unit, and currency. The threshold and target-matching tolerance must be predeclared with participating retailers.

## Festival date and locality correctness

The current Nager.Date calendar importer handles explicit provider start/end dates when present and does not infer an event duration from a single date. It preserves provider revision, source date range, regional name, scope, tentative state, and date notes. Imported product links remain suggestions. An owner date override is retained across later refreshes; conflicting source dates are stored separately and surfaced as a conflict. Islamic lunar observances are marked tentative by name until locally confirmed. Nager.Date is a public-holiday calendar and does not provide a complete city-level Indian festival calendar. Regional/municipal calendars and authoritative date reconciliation remain external validation tasks.

No calendar-only event produces a product demand factor: forecast uplift still requires owner-linked products and historical shop sales. Validate national, state/UT, and city calendars separately with participating owners and official notifications. Preserve source dates and document disagreements.

## Demand and local-retailer validation

Use `docs/LOCAL_RETAIL_VALIDATION.md` and `ai-service/scripts/validate_local_retail.py` with shop-authorized anonymized daily quantities and actual availability. Keep chronological holdouts and stockout censoring. No local Indian kirana accuracy claim can be made without this data and authorized outcome records.

## Invoice OCR and lot accounting

Invoice OCR remains a local owner-review suggestion in both clients. Browser OCR reports Tesseract confidence and warnings; JavaFX reports when calibrated confidence is unavailable. Both clients reject invoices exceeding the five-page/frame device limit instead of silently omitting content. Unsupported formats and poor recognition require manual review. Product creation is an explicit owner action with zero opening stock; receipt remains a separate confirmation.

Purchase receipts now create costed lots, including undated lots. Cost is line gross less line discount plus a pro-rata share of shared purchase charges based on net line value; tax is excluded. Sale lines preserve exact lot allocations and cost snapshots. Legacy batches without cost and legacy unbatched stock use the catalogue purchase cost at sale time, tagged as legacy. No historical lot cost can be reconstructed where original receipt costs were not stored. Returns and purchase/sale corrections still require an explicit reversal workflow before claiming complete accounting lifecycle support.

## Evidence classes

- **Implemented and unit-tested:** only for focused tests that have actually passed on the current checkout.
- **Integration-tested locally:** requires a real local backend/database/provider fixture run; distinguish simulated HTTP responses from actual providers.
- **Externally configured and live-provider-tested:** requires real provider access and sanitized evidence from an authenticated run.
- **Blocked by provider access:** missing credentials, resource API activation, or provider contract.
- **Blocked by retailer data:** missing authorized local observations or decision/outcome records.

## External operations gate

Use [`EXTERNAL_OPERATIONAL_VALIDATION.md`](EXTERNAL_OPERATIONAL_VALIDATION.md) to record provider activation, commercial-use permission, credential rotation, production secret management, and deployed-service recovery. The repository scan identifies `DATA_GOV_IN_API_KEY` as the Data.gov.in setting and does not identify a CEDA-named setting; the credential that requires rotation must be resolved from the incident or secret-scanning record rather than guessed.
