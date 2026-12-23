# SmartStock — CAPI AI Integration

Context-Aware AI-Powered Retail Intelligence platform with Context-Aware Procurement Intelligence (CAPI).

## Architecture

- **Desktop Application**: Java 25 + JavaFX 26 (`desktop/`). Communicates exclusively with the Java backend via HTTP/JSON.
- **Web Application**: React + TypeScript + Vite (`frontend/`). Provides the shop dashboard and purchase management workspace through the authenticated Java API.
- **Main Backend**: Java 25 + Spring Boot 4 (`backend/`). Authoritative system of record owning all business logic, MySQL writes, and tenant isolation.
- **Database**: MySQL 8.x with Flyway versioned migrations (V1–V35; V1–V32 history is preserved, with later additive compatibility, lot-suggestion and Google identity migrations).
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
$env:SMARTSTOCK_ACCESS_TOKEN_LIFETIME = 'PT8H'

# AI Service Configuration for Java Backend
$env:AI_SERVICE_URL = 'http://127.0.0.1:8000'
$env:AI_REQUEST_TIMEOUT = '8s'
# Set the same randomly generated secret in both the backend and AI service environments.
$env:AI_SERVICE_TOKEN = '<shared-random-secret>'
```

In local development, the AI service permits calls without `AI_SERVICE_TOKEN`. When configured, it requires matching `Authorization: Bearer` credentials on `/api/v1/ai/*`. Use a unique secret in deployed environments and set the same value for Spring Boot and FastAPI.

### Automatic festival and procurement refresh

The backend refreshes the shop-scoped India festival calendar daily at 02:20 IST and CAPI procurement recommendations daily at 06:00 IST. Imported festival dates come from the configurable `smartstock.festivals.calendar-url` source (default: `https://api.dharun.dev`); this source documents state filtering, but calculates panchang-based dates at New Delhi and identifies Islamic dates as expected. The app cannot validate a city-specific observance, so imported dates are visibly marked as suggestions for owner review. Product links use source names/tags plus a small explicit association list. Imported events use a neutral 1.0x uplift: CAPI applies an event demand factor only when the shop's own prior event sales support it. See the [provider's festival method and date limitations](https://api.dharun.dev/docs/festivals).

When `DATA_GOV_IN_API_KEY` is configured, the backend attempts to refresh mapped commodities from Data.gov.in's [daily mandi price resource](https://data.gov.in/resource/current-daily-price-various-commodities-various-markets-mandi) at 04:35 IST. The official API key is available to registered portal users; the resource's API access may need to be enabled by Data.gov.in. Set each product's market commodity and each shop's state and city/district for the refresh to run. Without the key, the scheduled importer skips cleanly. `smartstock.market.agmarknet-refresh-cron`, `smartstock.ai.procurement-refresh-cron`, and `smartstock.festivals.refresh-cron` can override these schedules.

CAPI refreshes use the same backend and AI service path as the owner-triggered analysis. Actionable results create tenant-scoped, once-per-day notifications. A delay warning is included when forecast stock coverage is shorter than the selected supplier's lead time; otherwise the notification says that delay impact could not be estimated from available data.
 The shared `AI_SERVICE_TOKEN` is required in production. Spring Boot and FastAPI must receive the identical strong, random value; a missing or mismatched token is rejected by FastAPI and appears to AI Insights as HTTP 503. The production systemd unit requires `/etc/smartstock/ai.env`, while the FastAPI health endpoint remains public and `/api/v1/ai/status` plus other AI routes require the shared token when configured. Never commit the populated environment files.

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
The Vite development server proxies `/api` requests to `http://localhost:8080`. Sign in with a shop-owner account or create one to access the live dashboard, purchase workflows, festival calendar, locality market prices, and persistent shop-profile settings. Invoice OCR runs in the browser for owner review; the invoice is uploaded and encrypted at rest only after the owner confirms purchase creation. Configure `INVOICE_ENCRYPTION_KEY` with a base64-encoded 32-byte key before accepting invoice uploads.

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

 The suite applies and verifies migrations through V35, including festival event date provenance and owner resolutions, locality market prices and unit/provenance fields, encrypted invoice metadata, shop market-profile fields, supplier quotes, market intelligence evidence and validation tables, lot cost snapshots, sale cost-allocation evidence, exact COGS, and Google subject persistence. Integration tests add uniquely named synthetic records for multiple shops.

The authenticated Settings workspace in React and JavaFX reads and saves shop name, owner name/email, contact number, category, address, city, state, and PIN code through the shop-scoped backend API. Updating the owner email also changes the sign-in address. JavaFX appearance, regional display, notification-display, and inventory-display choices remain explicitly session-local prototype preferences; they are not persisted.

## AI Model Capabilities & Limitations

The live FastAPI endpoints currently implement:
- **Inventory insights**: calculates stock coverage and a potential stockout date from recent sales, flags slow/non-moving and excess stock, evaluates expiring batch risk and estimated wastage, and produces actionable alerts. Batch and sales context is aggregated by the authenticated shop in Spring Boot.
- **Festival intelligence**: owners link local events to relevant products and compare each product's event-period sales with its pre-event baseline. Procurement applies a historical factor only to associated products when at least two matching past occurrences and non-zero baseline sales support it; unassociated legacy events do not alter any product forecast. These factors still need validation against representative shop history.
- **Market price intelligence**: shop owners set/correct market areas, request locality detection, add manual prices, import CSV history, and optionally sync AGMARKNET wholesale prices through the Government of India OGD API using `DATA_GOV_IN_API_KEY`. Prices include their source and observation time, unit-aware changes, and stale-data status.
- **Invoice OCR**: PDF/image OCR suggests supplier, invoice fields, and multiple lines in the browser. Owners review or correct product matches, quantities, costs, discounts, and taxes before a purchase draft is created. Supplier-scoped invoice fingerprints prevent duplicates. Confirmed files are encrypted using AES-GCM and served only through authenticated shop-scoped purchase endpoints.
- **Adaptive demand forecast**: aggregates daily observations and compares a trailing-7-day mean, weekly seasonal naive, and linear trend using up to three chronological 7-day validation folds. Stockout-constrained dates inferred from the shop-scoped stock ledger are excluded from fitting and validation. WAPE and signed bias are reported per product. An advanced candidate is selected only with at least a 5% and 0.01 absolute WAPE improvement and no worse absolute bias than the baseline; otherwise the trailing mean is retained.
- **Procurement recommendations**: uses the threshold gap when uncensored history is insufficient. With sufficient data it estimates lead-time demand and adds a buffer based on selected-model cross-validated RMSE. Recommendations include forecast model identity, confidence, WAPE, and signed bias. Festival-specific uplift is applied after the base forecast and its confidence is preserved. When supplied, budget and purchase price cap the suggested quantity.

Procurement evaluates a weighted cost objective over candidate quantities using lead-time demand, open purchase quantities, configured budget, festival event multipliers, comparable recent market prices, expiry exposure, and confidence. A current supplier-product quote is preferred when available and usable, including price, quantity, lead time, and reliability context; otherwise the system can use a comparable market observation or catalog purchase cost. The adaptive selector has been backtested against FreshRetailNet-50K and improved aggregate WAPE over the trailing-mean baseline in a seeded sample, while per-product results remain mixed. Local Indian small-shop and festival-specific accuracy validation remains pending. See `docs/FINAL_VALIDATION_REPORT.md` and `ai-service/README.md` for the backtest, model-selection rules, and limitations. Sales consume non-expired tracked batches in FEFO order; expired tracked stock cannot be sold, while quantities without batch records remain legacy unbatched stock. COGS snapshots still use the product's current purchase price rather than lot-specific costs. Market-data availability depends on external OGD credentials or manual imports.

## Security and Data Isolation

- All shop endpoints require signed JWT bearer authentication.
- Tenant isolation is strictly enforced at the database and service layer using the authenticated `ShopOwnerPrincipal`.
- Python analytical service receives only aggregated, anonymized business metrics (product ID, unit, stock level, threshold, and aggregated daily quantities).
- Zero customer PII, customer profiles, passwords, or secrets are transmitted to the AI service.
