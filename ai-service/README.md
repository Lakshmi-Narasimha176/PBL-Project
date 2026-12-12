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
- `scikit-learn`: Linear trend forecasting and evaluation metrics (MAE, RMSE, WAPE)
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
- **Demand forecast** aggregates duplicate dates and fills unobserved dates between the first and last transaction with zero demand. Fewer than 14 daily observations returns a trailing mean baseline with low confidence. Otherwise the final chronological holdout is evaluated against a training-window trailing-7-day-mean baseline; MAE, RMSE, and WAPE are reported for that holdout, and the production forecast is refit on all supplied history.
- **Procurement recommendations** use a fixed threshold gap when history is insufficient. Otherwise they estimate lead-time demand and add a buffer based on the model's training residual RMSE. If both budget and purchase price are available, the suggested quantity is capped by the affordable quantity.

Inventory CAPI risk cost uses the transparent weighted objective in `app.services.capi` when purchase price, forecast demand, and batch-derived wastage inputs are available. It reports a risk evaluation at zero additional order quantity; it is not a search for an optimal order quantity. Festival occurrences must be associated with products. Spring Boot compares each product's sales during matching past festival periods with its preceding 28-day baseline and sends only the resulting product-level factor, event name, timing, and confidence. An unassociated calendar event or a manually entered blanket multiplier is not sent to CAPI. These historical signals are not causal estimates and still need validation on representative shop histories. Current supplier-product quotes provide price, available quantity, quote validity, and lead time. CAPI prefers a shorter lead time when projected stock coverage is at risk, otherwise it prefers lower quoted cost; recommendations are capped to quoted availability. Supplier reliability is a complete-receipt rate after five terminal purchase outcomes, not an on-time-delivery score. Sales consume non-expired tracked batches in FEFO order (earliest expiry first), and depleted batches remain at zero for auditability. Expired tracked stock is excluded from saleable quantity; stock without batch records remains a legacy unbatched quantity. Expiry and wastage exposure is based on each batch's remaining quantity. A sale line's cost snapshot still uses the product's current purchase price, not the per-lot purchase cost; lot-level COGS needs a separate allocation model.

## Evaluation limitations

The reported forecast metrics are chronological holdout diagnostics for this request's supplied history and horizon, compared with a trailing-mean baseline. They are not a representative real-world validation study. No representative multi-shop historical dataset, stable/seasonal/volatile segment study, festival-specific evaluation, or multi-horizon aggregate report has been completed. Accuracy remains unvalidated for deployment; confidence and data-sufficiency labels describe input volume, not measured accuracy. The holdout excludes its future sales from model fitting, while the returned future forecast is fitted on all observations supplied up to the request cutoff.

To establish predictive performance, run rolling-origin backtests on representative real historical records across stable, seasonal, volatile, festival, and multiple-horizon cases; report dataset coverage, time range, per-segment and aggregate metrics against the same trailing-mean baseline, and document limitations. Do not use fabricated history to claim accuracy.

## Running Tests

From the repository root:
```powershell
py -3.12 -m pytest
```
Or from `ai-service`:
```powershell
pytest
```
