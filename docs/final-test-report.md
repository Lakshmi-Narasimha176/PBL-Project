# SmartStock Final Verification Report

## Executed verification

| Suite | Result | Count |
|---|---|---:|
| Python AI service | Passed | 52 tests |
| Spring Boot backend | Passed | 119 tests |
| JavaFX desktop | Passed | 117 tests, 7 live-E2E tests skipped |
| React frontend | Passed | 10 tests |
| React production build | Passed | Vite/TypeScript build |
| MySQL + Flyway | Passed | 9 migrations (V1-V9), isolated MySQL 8.4 |
| Live backend-to-FastAPI integration | Passed | 1 integration test |
| Live MySQL backend integration | Passed | Purchase, supplier, reports, sales, notification, settings, repository, Flyway, and AI suites |

## Phase 5 report verification

- JavaFX report CSV export is implemented with UTF-8, CRLF rows, escaped quoted values, and spreadsheet-formula neutralization.
- JavaFX report printing is implemented with the native `PrinterJob` print dialog and current-tab printing.
- JavaFX inventory CSV parity now includes the Product, SKU, stock, purchase cost, valuation, and status columns used by React.
- React and JavaFX share the same backend report response for sales, payment, top-product, purchase, supplier, inventory, and unavailable-profit categories.
- Empty report datasets render placeholders and invalid reversed ranges are rejected without stale results.
- Historical COGS and profit remain explicitly unavailable; current inventory valuation is calculated only as current stock multiplied by recorded purchase cost and is not presented as historical COGS.
- Live JavaFX report E2E tests remain environment-gated; export/print controls are verified by the live test when credentials and backend are supplied.

## Phase 6 platform verification

- JavaFX live purchase workflow passed partial receiving, repeated cumulative receiving, final receiving, stock movement, and supplier purchase-history persistence.
- JavaFX live supplier CRUD, activation/deactivation, supplier details, and purchase history passed.
- JavaFX live settings saved profile fields and reloaded them after a fresh application session.
- JavaFX live billing completed and reconciled a persisted sale with invoice state and stock consistency.
- JavaFX live notifications refreshed persisted events and persisted read status.
- JavaFX live dashboard, reports, and chart/date-filter workflows passed against MySQL-backed backend data.
- MySQL integration tests passed shop isolation, purchase status/stock movements, supplier records, notifications, reports, sales, settings, and repository queries.
- Authentication and authorization unit suites passed; live expired-session and cross-role behavior remains a separately environment-gated scenario unless explicitly exercised.

## CAPI implementation status

- Live procurement recommendations use current shop stock, reorder thresholds, latest recorded product purchase cost, persisted aggregated shop sales, and outstanding `ORDERED` or `PARTIALLY_RECEIVED` quantities.
- Open purchase quantities are excluded from the new quantity need.
- A request-level shop budget is enforced across the complete recommendation set.
- Products with no valid purchase price receive no budgeted quantity rather than an invented cost.
- The live endpoint does not create purchase records; creating and receiving purchases remains in the backend purchase workflow.
- Festival, seasonal, local-market, supplier-price, supplier-availability, and supplier-lead-time inputs are not yet available from verified project data sources. Their influence is therefore not claimed.
- Owner location is persisted but is not used to retrieve a live market signal.

## Forecast verification status

- The AI forecast fills missing observed calendar days with zero demand.
- Insufficient history returns a low-confidence baseline and never fabricates sales.
- Forecast metrics for sufficient history use a chronological final-20% holdout.
- Held-out MAE, RMSE, and WAPE are compared with a training-mean baseline.
- Constant, trending, and volatile synthetic patterns are covered by the AI test suite.
- FastAPI responses explicitly report `accuracy_status="unvalidated_predictive_accuracy"`.
- Representative real shop sales were not available for a predictive accuracy study.
- Real predictive accuracy is **unvalidated**; synthetic and unit-level chronological behavior is tested, not live predictive performance.

## Known limitations and skipped scenarios

- JavaFX live-E2E tests require explicit live environment flags and backend credentials; they are skipped unless enabled.
- Desktop analytics is explicitly illustrative mock data and is not the live production dashboard.
- Desktop prototype billing/supplier/settings/notification repositories are isolated legacy prototypes; the authenticated main dashboard passes live services for billing, supplier, reports, settings, and notifications.
- Festival and location intelligence feeds are not connected.
- Supplier-specific price and lead-time data is not modeled in the database.
- Production MySQL environment and external market APIs were not available for a real-data accuracy study.
- No credentials or live secrets are stored in this report or in test configuration files.

## Security and isolation verification

- Backend integration tests used an isolated test database and test-only account.
- Live AI integration used the authenticated Spring shop context.
- The FastAPI service continues to receive aggregated shop data and no database credentials.
- Test passwords and JWT values are synthetic and scoped to test environments.
