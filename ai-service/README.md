# SmartStock Analytical AI Service (CAPI Framework)

Context-Aware Procurement Intelligence (CAPI) analytical service built with Python 3.12, FastAPI, Pandas, NumPy, and Scikit-learn.

## Architecture and Boundaries

- **Analytical computation only**: The service performs pure analytical and predictive calculations. It does not connect to MySQL and owns no persistent operational data.
- **Java Spring Boot as System of Record**: All business records and database writes are owned by Java Spring Boot. Spring Boot aggregates shop-scoped records and passes minimal payloads to this AI service.
- **Tenant Isolation & Zero Trust**: Python never receives customer identifiers, profiles, passwords, or secrets.
- **Explainability**: Every recommendation includes reason, confidence level, data sufficiency status, and the underlying model or rule. No sales records or predictions are fabricated.

## Prerequisites & Setup

### 1. Create Python 3.12 Virtual Environment

From the `ai-service/` directory:

```powershell
# Windows
py -3.12 -m venv .venv
.\.venv\Scripts\Activate.ps1

# Linux / macOS
python3.12 -m venv .venv
source .venv/bin/activate
```

### 2. Install AI Dependencies

```powershell
python -m pip install --upgrade pip
pip install -r requirements.txt
```

Core dependencies:
- `fastapi` & `uvicorn`: High-performance asynchronous API engine
- `pandas` & `numpy`: Observation aggregation and matrix calculations
- `scikit-learn`: Linear trend candidate; the forecast selector compares it with trailing-mean and weekly-seasonal baselines.
- `pytest` & `httpx`: Deterministic unit and API testing

### 3. Run the FastAPI Analytical Service

```powershell
python -m uvicorn app.main:app --host 127.0.0.1 --port 8000 --reload
```

Health check endpoints:
- `http://127.0.0.1:8000/health`
- `http://127.0.0.1:8000/api/v1/health`

## Implemented analytical behavior

- **Inventory insights** computes 30-day calendar demand rate, stock coverage and an estimated stockout date when demand is positive. It flags slow and non-moving products, excess above a 90-day demand estimate, batch expiry within 30 days, estimated expiry wastage, and actionable alerts. It receives shop-scoped sales and batch context from Spring Boot.
- **Demand forecast** aggregates duplicate dates and fills unobserved dates between the first and last transaction with zero demand. Stockout-constrained dates are marked separately and excluded from fitting and validation rather than treated as zero demand. With enough recent uncensored history, trailing 7-day mean, weekly seasonal naive, and linear trend candidates are compared on up to three rolling chronological 7-day validation folds. Per-product WAPE and signed bias are reported for each candidate. An advanced candidate is selected only when it improves WAPE by at least 5% and 0.01 absolute and does not worsen absolute bias versus the trailing-mean baseline. Otherwise the trailing-7-day mean is retained. The selected candidate is refit on all uncensored observations for the future horizon.
- **Procurement recommendations** use a fixed threshold gap when history is insufficient. Otherwise they estimate lead-time demand and add a buffer based on cross-validated RMSE for the selected forecast. The recommendation returns the forecast model identity, confidence, WAPE, and signed bias. Product-specific festival demand adjustments remain applied after the base forecast; low-confidence event history keeps the recommendation confidence low. If both budget and purchase price are available, the suggested quantity is capped by the affordable quantity.

Inventory CAPI risk cost uses the transparent weighted objective in `app.services.capi` when purchase price, forecast demand, and batch-derived wastage inputs are available. It reports a risk evaluation at zero additional order quantity; it is not a search for an optimal order quantity. Festival occurrences must be associated with products. Spring Boot compares each product's sales during matching past festival periods with its preceding 28-day baseline and sends only the resulting product-level factor, event name, timing, and confidence. An unassociated calendar event or a manually entered blanket multiplier is not sent to CAPI. These historical signals are not causal estimates and still need validation on representative shop histories. Current supplier-product quotes provide price, available quantity, quote validity, and lead time. CAPI prefers a shorter lead time when projected stock coverage is at risk, otherwise it prefers lower quoted cost; recommendations are capped to quoted availability. Supplier reliability is a complete-receipt rate after five terminal purchase outcomes, not an on-time-delivery score. Sales consume dated lots in FEFO order; undated lots follow dated lots, expired lots are unsellable, and legacy unbatched stock remains supported. Receipt costs deduct line discounts and allocate shared purchase charges proportionally by net line value, excluding tax. Sale lines retain exact batch allocations and COGS snapshots. Pre-migration batches without a stored cost and legacy unbatched stock use catalogue purchase cost at sale time with an explicit legacy allocation source.

## Evaluation limitations

Model selection uses historical rolling validation only; the future request horizon never participates in choosing a model. High confidence requires at least 60 uncensored daily observations, valid recent chronological folds, WAPE at most 0.35, and absolute bias at most 0.15. Medium confidence requires at least 42 uncensored observations, valid folds, WAPE at most 0.60, and absolute bias at most 0.30. Otherwise confidence is low. The stockout mask is inferred from the shop-scoped stock-movement ledger; missing or inaccurate ledger adjustments can misclassify availability. See `docs/FINAL_VALIDATION_REPORT.md` for the public grocery backtest. The adaptive-selector rerun modestly improved mean WAPE over the trailing-mean baseline in the sampled series, although the trailing mean remained selected for most products and per-product gains were mixed. It is multi-store grocery-chain data with normalized quantities and substantial stockout censoring, not local Indian small-shop evidence. Representative local shop accuracy and festival-specific forecast accuracy remain unvalidated for deployment.

To establish predictive performance, run rolling-origin backtests on representative real historical records across stable, seasonal, volatile, festival, and multiple-horizon cases; report dataset coverage, time range, per-segment and aggregate metrics against the same trailing-mean baseline, and document limitations. Do not use fabricated history to claim accuracy.

Market-price rolling-origin evaluation is available in `scripts/validate_market_prices.py`. It compares the production price-trend forecast with last-observation and trailing-median baselines, reports per-series 7/14/30-day error and increase classification metrics, records the input SHA-256, and keeps forecast origins before all target observations. Synthetic test rows are test fixtures only. No authorized Indian local-retailer market-price dataset is currently checked in.

## Running Tests

From the repository root:
```powershell
py -3.12 -m pytest
```
Or from `ai-service`:
```powershell
pytest
```
