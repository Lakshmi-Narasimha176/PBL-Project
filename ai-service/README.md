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

## Research Framework: CAPI Optimization Objective

The CAPI research framework defines the following target cost objective:

$$\min J = \alpha C_p + \beta C_h + \gamma C_s + \delta C_w$$

Where:
- $C_p$ (**Procurement cost**): Purchase price $\times$ procurement quantity.
- $C_h$ (**Inventory holding cost**): Holding rate $\times$ purchase price $\times$ post-order stock.
- $C_s$ (**Stockout and lost-sales cost**): Penalty margin $\times$ expected unmet demand.
- $C_w$ (**Expiry and wastage cost**): Wastage cost for perishable inventory exceeding shelf life.
- $\alpha, \beta, \gamma, \delta$: Configurable objective weights (defaults: $\alpha=1.0, \beta=0.15, \gamma=1.5, \delta=0.5$).

When input prices or demand values are unavailable, costs are reported as unavailable rather than fabricated.

### Baseline Comparisons Supported
1. **Fixed Reorder Threshold Baseline**: Suggests $\max(\text{low\_stock\_threshold} - \text{current\_stock}, 0)$.
2. **Sales Velocity & Lead-Time Baseline**: Suggests $\max(\text{daily\_demand} \times \text{lead\_time} - \text{current\_stock}, 0)$.
3. **Live procurement recommendation**: Uses verified demand forecasts and lead time when available, otherwise a transparent reorder-threshold fallback; the API also applies configured evidence-backed festival uplift for overlapping event days and respects an available budget. The weighted cost objective below is not yet connected to candidate-quantity optimization in the live endpoint.

## Model Limitations & Data Requirements

- **Without Sales History**:
  - `inventory-insights`: Fully functional using configured `low_stock_threshold` and `current_stock`.
  - `procurement-recommendations`: Operates on fixed threshold rules and budget bounds.
  - `demand-forecast`: Returns `baseline_recent_average` with `data_sufficiency="insufficient"`, `confidence="low"`, and transparently explains that at least 14 daily observations are required.
- **With >= 14 Daily Observations**:
  - `demand-forecast`: Trains a Scikit-learn Linear Regression time trend model, generating horizon predictions and computing MAE, RMSE, and WAPE.
  - `data_sufficiency`: `"limited"` for 14-29 observations, `"sufficient"` for >= 30 observations.

## Context-Aware Extension Points

The `app.services.capi.ContextAwareExtensionPoints` module provides decoupled interfaces, and the live API now receives configured festival uplift from Spring Boot. Other planned context sources include:
- Local market price benchmarks
- Seasonal demand indices
- Seasonal crop calendars (festival occurrences are owner-configured in Spring Boot)
- Weather risk factors
- Supplier reliability scores and historical lead times
- Product shelf life and expiry risk factors
- Working capital limits

## Running Tests

From the repository root:
```powershell
py -3.12 -m pytest
```
Or from `ai-service`:
```powershell
pytest
```
