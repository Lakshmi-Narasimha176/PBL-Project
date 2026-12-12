# SmartStock 2.0 — CAPI AI Integration

Context-Aware AI-Powered Retail Intelligence platform with Context-Aware Procurement Intelligence (CAPI).

## Architecture

- **Desktop Application**: Java 25 + JavaFX 26 (`desktop/`). Communicates exclusively with the Java backend via HTTP/JSON.
- **Web Application**: React + TypeScript + Vite (`frontend/`). Provides the shop dashboard and purchase management workspace through the authenticated Java API.
- **Main Backend**: Java 25 + Spring Boot 4 (`backend/`). Authoritative system of record owning all business logic, MySQL writes, and tenant isolation.
- **Database**: MySQL 8.x with ordered Flyway migrations in `backend/src/main/resources/db/migration` (V1–V10). Flyway applies schema changes before Hibernate validates the entities.
- **Analytical AI Service**: Python 3.12 + FastAPI (`ai-service/`). Performs pure in-memory analytical and predictive computation using Pandas, NumPy, and Scikit-learn. Has zero database credentials or write access.

## Prerequisites

- **Java**: JDK 25 and Maven 3.9+
- **Python**: Python 3.12 with pip
- **MySQL**: MySQL 8.x with application user and database created

## Configuration

Copy `.env.example` to `.env` as reference and export environment variables in your terminal:

```powershell
$env:DB_URL = 'jdbc:mysql://localhost:3306/smartstock?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC'
$env:DB_USERNAME = 'smartstock_app'
$env:DB_PASSWORD = '<your-local-password>'
$jwtBytes = New-Object byte[] 32
$jwtRng = [Security.Cryptography.RandomNumberGenerator]::Create()
$jwtRng.GetBytes($jwtBytes)
$env:SMARTSTOCK_JWT_SECRET = [Convert]::ToBase64String($jwtBytes)
$jwtRng.Dispose()

# AI Service Configuration for Java Backend
$env:AI_SERVICE_URL = 'http://127.0.0.1:8000'
$env:AI_REQUEST_TIMEOUT = '8s'
```

## Running the Services

### 1. Python 3.12 AI Service (FastAPI)

```powershell
cd ai-service
py -3.12 -m venv .venv
.\.venv\Scripts\Activate.ps1
python -m pip install -r requirements.txt
python -m uvicorn app.main:app --host 127.0.0.1 --port 8000 --reload
```
Health checks: `http://127.0.0.1:8000/health` or `http://127.0.0.1:8000/api/v1/health`.

### 2. Java Spring Boot Backend

```powershell
cd backend
mvn spring-boot:run
```
Backend health: `http://localhost:8080/api/v1/health`.

### 3. JavaFX Desktop Application

```powershell
cd desktop
mvn javafx:run
```
Sign in with an existing shop owner account or register a new one to access the authenticated **Overview**, **Sales**, **Suppliers**, **Reports**, **Notifications**, and **AI Insights** workspaces. Overview and Sales use shop-scoped backend data; sale invoices are generated from persisted sale responses. Purchase Management is available in the React web application; the desktop Purchases navigation item is still a placeholder. The separate Billing prototype launcher uses sample products only. An independent mock-data **Analytics Dashboard** can be launched with `-Djavafx.mainClass=com.smartstock.desktop.analytics.AnalyticsDashboardApplication`; it does not connect to the backend.

### 4. React Web Application

```powershell
cd frontend
npm ci
npm run dev
```
The Vite development server proxies `/api` requests to `http://localhost:8080`. Sign in with a shop-owner account or create one to access the live dashboard, purchase and supplier workflows, notifications, and the owner-configured festival event calendar. Supplier invoice files are previewed locally; OCR extraction is not connected.

## Running Tests

Execute the test suites across all three components:

```powershell
# Python AI Service
py -3.12 -m pytest

# Java Spring Boot Backend
mvn -f backend/pom.xml clean test

# JavaFX Desktop Application
mvn -f desktop/pom.xml clean test
```

## AI Model Capabilities & Limitations

### CAPI Research Framework Objective
The CAPI research framework defines the following target cost objective:

$$\min J = \alpha C_p + \beta C_h + \gamma C_s + \delta C_w$$

Where:
- $C_p$: Direct procurement cost
- $C_h$: Holding cost
- $C_s$: Stockout and lost-sales cost
- $C_w$: Perishable expiry and wastage cost

### Capabilities Working Without Sales History
- **Inventory Risk Intelligence**: Identifies products at or approaching low-stock thresholds and products with zero stock (`risk_type="out_of_stock"` vs `"approaching_threshold"`).
- **Threshold-Based Procurement**: Computes suggested reorder quantities using $\max(\text{low\_stock\_threshold} - \text{current\_stock}, 0)$.
- **Budget-Constrained Procurement**: Caps suggested reorder quantities to affordable limits when `availableBudget` and `purchasePrice` are provided.
- **Explainable Reasoning**: Explains that sales history is insufficient for predictive modeling and transparently falls back to fixed reorder rules.

### Capabilities Requiring Sales History
- **Linear Trend Demand Forecasting**: Requires at least 14 daily sales observations to train a Scikit-learn Linear Regression model. Returns MAE, RMSE, and WAPE evaluation metrics.
- **Lead-Time Velocity Replenishment**: Recommends quantities based on predicted daily velocity multiplied by lead time plus buffer stock.
- **Stockout Risk Forecasting**: Identifies products where projected sales within the supplier lead time will deplete remaining stock.

### Festival and seasonal event intelligence
- Owners can configure event occurrences with explicit dates, region, and relevant shop products in the React workspace.
- Historical event-period demand is compared with the preceding 28-day baseline. Product-level signals require at least two comparable event occurrences with a non-zero baseline; insufficient history produces no fabricated estimate.
- Evidence-backed festival uplift is passed through the authenticated Spring Boot integration to FastAPI for overlapping event and procurement lead-time days. The displayed incremental quantity does not account for current inventory or outstanding purchase orders.
- Lunar dates are not generated automatically. Crop-season calendars, geocoding/locality prices, and full weighted CAPI cost optimization remain unimplemented.

## Security and Data Isolation

- All shop endpoints require signed JWT bearer authentication.
- Tenant isolation is strictly enforced at the database and service layer using the authenticated `ShopOwnerPrincipal`.
- Python analytical service receives only aggregated, anonymized business metrics (product ID, unit, stock level, threshold, and aggregated daily quantities).
- Zero customer PII, customer profiles, passwords, or secrets are transmitted to the AI service.
