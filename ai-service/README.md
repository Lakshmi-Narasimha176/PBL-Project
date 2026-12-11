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

- **Inventory insights** classify each product as out of stock, approaching its configured threshold, or healthy. This endpoint does not calculate forecast demand, stock coverage, expiry risk, or wastage.
- **Demand forecast** groups duplicate observations by date. Fewer than 14 observed dates returns a recent-average baseline with low confidence and `data_sufficiency="insufficient"`. With at least 14 dates, it fits a linear regression over the ordered observation sequence.
- **Procurement recommendations** use a fixed threshold gap when history is insufficient. Otherwise they estimate lead-time demand and add a buffer based on the model's training residual RMSE. If both budget and purchase price are available, the suggested quantity is capped by the affordable quantity.

The service currently does **not** implement the documented CAPI weighted-cost optimization, expiry/wastage optimization, seasonal effects, supplier reliability, or actual stock-coverage calculations. `app.services.capi` contains extension points, not logic used by these HTTP endpoints.

## Evaluation limitations

The forecast's MAE, RMSE, and WAPE are calculated from residuals on the same observations used to fit the regression. They are training-fit diagnostics, not held-out forecast accuracy. No chronological backtest against actual historical shop data has been completed, so predictive accuracy is unvalidated. Confidence and data-sufficiency labels describe input volume and must not be interpreted as measured accuracy.

To establish predictive performance, evaluate against real historical records using a chronological holdout period, report the dataset and time range, and compare with a simple baseline. Do not use fabricated history to claim accuracy.

## Running Tests

From the repository root:
```powershell
py -3.12 -m pytest
```
Or from `ai-service`:
```powershell
pytest
```
