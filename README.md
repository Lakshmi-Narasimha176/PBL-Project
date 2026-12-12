# SmartStock 2.0 — CAPI AI Integration

Context-Aware AI-Powered Retail Intelligence platform with Context-Aware Procurement Intelligence (CAPI).

## Architecture

- **Desktop Application**: Java 25 + JavaFX 26 (`desktop/`). Communicates exclusively with the Java backend via HTTP/JSON.
- **Web Application**: React + TypeScript + Vite (`frontend/`). Provides the shop dashboard and purchase management workspace through the authenticated Java API.
- **Main Backend**: Java 25 + Spring Boot 4 (`backend/`). Authoritative system of record owning all business logic, MySQL writes, and tenant isolation.
- **Database**: MySQL 8.x with Flyway versioned migrations (V1–V9; additive changes).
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
Sign in with an existing shop owner account or register a new one to access the authenticated **Overview**, **Sales**, **Purchases**, **Suppliers**, **Reports**, **Notifications**, and **AI Insights** workspaces. Overview and Sales use shop-scoped backend data; sale invoices are generated from persisted sale responses. The desktop Purchases workspace uses the authenticated backend purchase API. The separate Billing prototype launcher uses sample products only. An independent mock-data **Analytics Dashboard** can be launched with `-Djavafx.mainClass=com.smartstock.desktop.analytics.AnalyticsDashboardApplication`; it does not connect to the backend.

### 4. React Web Application

```powershell
cd frontend
npm ci
npm run dev
```
The Vite development server proxies `/api` requests to `http://localhost:8080`. Sign in with a shop-owner account or create one to access the live dashboard, purchase workflows, and persistent shop-profile settings. Supplier invoice files are previewed locally; OCR extraction is not connected.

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

### MySQL integration tests

The opt-in backend integration tests run Flyway and exercise persistence against a dedicated MySQL schema named `smartstock_test`. Create that schema and a test-only MySQL account first; never set these test connection variables to the application database. The MySQL test profile defaults to `localhost:3306` and allows the host, port, username, and password to be overridden:

```powershell
$env:SMARTSTOCK_MYSQL_INTEGRATION = 'true'
$env:SMARTSTOCK_TEST_DB_HOST = '127.0.0.1'
$env:SMARTSTOCK_TEST_DB_PORT = '3306'
$env:SMARTSTOCK_TEST_DB_USERNAME = 'smartstock_test'
$env:SMARTSTOCK_TEST_DB_PASSWORD = '<test-only-password>'
$env:SMARTSTOCK_JWT_SECRET = '<base64-encoded-test-key-of-at-least-32-bytes>'
mvn -f backend/pom.xml test
```

The suite applies and verifies all migrations V1–V9, including supplier records, notifications, inventory batches, and persistent shop-profile fields. Integration tests add uniquely named synthetic records for multiple shops.

The authenticated Settings workspace in React and JavaFX reads and saves shop name, owner name/email, contact number, category, address, city, state, and PIN code through the shop-scoped backend API. Updating the owner email also changes the sign-in address. JavaFX appearance, regional display, notification-display, and inventory-display choices remain explicitly session-local prototype preferences; they are not persisted.

## AI Model Capabilities & Limitations

The live FastAPI endpoints currently implement:
- **Inventory insights**: classifies products from current stock and configured low-stock thresholds. It does not calculate expiry risk, wastage, or stock coverage.
- **Demand forecast**: aggregates persisted shop sales by date and fills no-sale dates between observations with zero demand. Fewer than 14 calendar days returns a recent-average baseline; otherwise a linear regression is evaluated with a chronological holdout and compared with a training-mean baseline.
- **Procurement recommendations**: uses current stock, reorder thresholds, latest recorded product purchase costs, shop-scoped sales history, and outstanding ordered/partially received quantities. Optional lead time and one explicitly supplied shop-wide budget influence suggestions; the total recommended spend is capped to that budget.

Festival/seasonal signals, local-market prices, supplier-specific live prices/availability/lead times, and purchase creation from AI recommendations are not integrated: the available records do not provide reliable data for these inputs. The owner's budget is accepted per recommendation request and is not saved as a shop setting. `app.services.capi` contains a cost-breakdown utility and future extension points, but the live API does not optimize the documented weighted procurement/holding/stockout/wastage objective. Forecast tests use synthetic examples; representative historical sales data is unavailable, so predictive accuracy remains unvalidated. The FastAPI response explicitly reports `accuracy_status="unvalidated_predictive_accuracy"` for this condition. See `ai-service/README.md` for details.

## Security and Data Isolation

- All shop endpoints require signed JWT bearer authentication.
- Tenant isolation is strictly enforced at the database and service layer using the authenticated `ShopOwnerPrincipal`.
- Python analytical service receives only aggregated, anonymized business metrics (product ID, unit, stock level, threshold, and aggregated daily quantities).
- Zero customer PII, customer profiles, passwords, or secrets are transmitted to the AI service.
