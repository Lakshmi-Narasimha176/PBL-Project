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
- **Demand forecast** groups duplicate observations by date and fills no-sale dates between observations with zero demand. Fewer than 14 calendar days returns a recent-average baseline with low confidence and `data_sufficiency="insufficient"`. With enough history, the model's MAE, RMSE, and WAPE are measured on the final chronological 20% holdout; a training-mean baseline is reported for comparison. The forecast itself is then fit on the full available history.
- **Procurement recommendations** deduct outstanding ordered and partially received quantities from stock needs. They use a fixed threshold gap when history is insufficient; otherwise they estimate lead-time demand and add a buffer based on the chronological holdout RMSE. An explicitly supplied shop-wide budget is allocated across products, and products without a valid recorded purchase cost receive no quantity when that budget must be enforced.

The backend supplies current stock, configured reorder threshold, latest recorded product purchase cost, aggregated persisted shop sales, and outstanding purchase quantities. Lead time and available budget are optional user inputs. The budget is not persisted as an owner setting. The service currently does **not** implement the documented CAPI weighted-cost optimization, expiry/wastage optimization, festival or seasonal effects, local-market prices, supplier availability/reliability, or supplier-specific price/lead-time selection. Shop location is persisted but is not used to retrieve market intelligence. `app.services.capi` contains extension points, not logic used by these HTTP endpoints. Recommendations do not create purchases; users must separately create a purchase through the purchase workflow.

## Evaluation limitations

Automated forecast tests exercise deterministic synthetic constant, trend, volatile, and insufficient-history cases. Each successful regression report includes held-out MAE, RMSE, WAPE, and a training-mean baseline. The response also includes `accuracy_status="unvalidated_predictive_accuracy"` because no representative historical shop dataset is available in this repository. Confidence and data-sufficiency labels describe input volume and must not be interpreted as measured real-world accuracy.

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
