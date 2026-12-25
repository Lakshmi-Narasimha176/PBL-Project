# API contract conventions

## Routing and transport

- Public API prefix: `/api/v1`.
- JSON request/response bodies use UTF-8 and `application/json`.
- Frontend calls only the Java API. In local development Vite proxies `/api` to `http://localhost:8080`.
- Spring is the only service allowed to read/write MySQL.
- FastAPI paths are internal analytical endpoints; no browser-facing integration is configured.

## Health

- Spring: `GET /api/v1/health` returns `{"status":"ok","service":"backend"}`; actuator liveness is at `/actuator/health/liveness`.
- FastAPI: `GET /api/v1/health` returns `{"status":"ok","service":"ai-service"}`.
- Frontend: `GET /` serves the Vite app in development.

Health checks disclose no environment, credentials, database details, or personal data.

## Shop-owner authentication

- `POST /api/v1/auth/register` is public and creates a shop plus one owner account. Owner emails are normalized to lowercase and unique; the shop name is not unique.
- `POST /api/v1/auth/login` is public and returns a 15-minute signed bearer access token.
- `GET /api/v1/auth/me` requires a bearer token and returns the owner and shop identified by its authenticated principal.
- `GET /api/v1/shop-profile` returns the authenticated owner's shop profile. `PUT /api/v1/shop-profile` updates profile details for that same owner and shop; the API accepts no shop ID as an authorization scope. The owner email is globally unique and becomes the new sign-in email after a successful update.
- Logout clears the in-memory desktop session. The desktop does not persist access tokens.
- Only registration, login and health endpoints are public. All other routes require authentication.
- Business controllers must derive the shop scope from `ShopOwnerPrincipal`; client-supplied shop IDs are not authorization. Business repository reads must include the authenticated shop ID.
- The V2 Flyway migration adds `shop_owners`, a one-to-one relationship to existing shops, a unique normalized owner email, and a unique shop ownership constraint. V1 is unchanged.

Registration requires a valid email and a 12-72 character password with lowercase, uppercase, numeric and symbol characters. Passwords are stored with BCrypt. Generate `SMARTSTOCK_JWT_SECRET` as a private Base64-encoded random key of at least 32 bytes before starting Spring.

### Shop profile

The authenticated shop-profile response contains shop name, owner name/email, contact number, category, address, city, state, and PIN code. Profile values are stored in the `shops` and `shop_owners` records. Updates validate required business details and Indian mobile/PIN formats; a duplicate owner email returns `409 DUPLICATE_EMAIL`. Profile records are selected using both owner and shop IDs from the verified token.

## Products and inventory

All routes below require a bearer token. The authorized shop is derived from `ShopOwnerPrincipal`; requests do not accept a shop ID as an authorization scope. Responses use DTOs and never expose JPA entities.

- `POST /api/v1/products` creates a product and its immutable opening-stock movement. Required fields: `name`, `unit`, `purchasePrice`, `lowStockThreshold`, and nonnegative `openingStock`. Optional fields: `sku`, `category`, and `sellingPrice`. Prices are user-provided; the API does not invent defaults.
- `GET /api/v1/products?search=<name>` lists the authenticated shop's products and calculated stock. `search` is optional and matches product names.
- `GET /api/v1/products/{productId}` returns product details and calculated stock.
- `PUT /api/v1/products/{productId}` edits product details without changing stock history. `purchasePrice` remains required; `sellingPrice`, `sku`, and `category` may be null or omitted.
- `PUT /api/v1/products/{productId}/market-commodity` sets `{ "commodity": "Tomato" }` for the authenticated shop's product; send `null` or an empty string to clear it. The value is the commodity label used by the market-price observations.
- `PATCH /api/v1/products/{productId}/deactivate` marks a product inactive without deleting it or its movements.
- `GET /api/v1/inventory/products/{productId}/movements` returns the product's append-only stock movement history.
- `POST /api/v1/inventory/products/{productId}/adjustments` appends a nonzero signed `quantityDelta` and requires a nonblank `reason`. An adjustment that would make stock negative is rejected.

Money and quantities are nonnegative where applicable, use up to 15 integer and 4 fractional digits, and are validated server-side. Stock is calculated as the sum of immutable movement deltas; the V3 migration adds product metadata and opening-movement support without changing V1 or V2.

## Sales and billing

All sales routes require a bearer token. The shop scope always comes from the authenticated owner. Billing is anonymous by default; no customer profile or identifying fields are accepted. Prices and totals use decimal values. Tax rate is a percentage (for example, `5` means five percent), applied after the sale discount and rounded to four decimal places. No item discount is supported by the current schema.

- `POST /api/v1/sales` creates a sale, its lines, and linked `SALE` stock movements in one transaction. Quantity must be positive, unit price and discount nonnegative, and the discount cannot exceed the calculated subtotal. The server calculates subtotal, tax, and grand total; clients do not submit totals.

  ```json
  {"items":[{"productId":7,"quantity":2,"unitPrice":25.00}],"discountAmount":5.00,"taxRate":5.00,"paymentMethod":"CASH"}
  ```
  Response (`201`):
  ```json
  {"id":41,"soldAt":"2026-12-01T10:00:00Z","subtotal":50.0000,"discountAmount":5.0000,"taxRate":5.0000,"taxAmount":2.2500,"totalAmount":47.2500,"paymentMethod":"CASH","items":[{"productId":7,"productName":"Rice","lineNumber":1,"quantity":2,"unit":"kg","unitPrice":25.00,"lineTotal":50.00}]}
  ```
- `GET /api/v1/sales?page=0&size=20&from=<ISO-8601>&to=<ISO-8601>` returns a shop-scoped page. Date bounds are optional but must be supplied together; `from` is inclusive and `to` exclusive. Page size is 1–100.
- `GET /api/v1/sales/{saleId}` returns one sale with its lines. A sale from another shop is reported as not found.
- `GET /api/v1/sales/summary?from=<ISO-8601>&to=<ISO-8601>` returns subtotal, discounts, tax, total, and count for the required half-open period.

Invalid request values return `400` (`VALIDATION_ERROR` or `INVALID_SALE`); missing or foreign products return `404` (`PRODUCT_NOT_FOUND`); insufficient stock returns `409` (`INSUFFICIENT_STOCK`). Missing or foreign sale IDs return `404` (`SALE_NOT_FOUND`). Unauthenticated calls return `401`. Transaction failures roll back the sale, lines, and movements together.

### Sales returns and refunds

Return endpoints require the authenticated shop owner. Sale and return IDs are always resolved with the principal's shop ID; foreign-shop IDs are reported as not found.

- `POST /api/v1/sales/{saleId}/returns` accepts either `fullReturn: true` or item rows (`saleItemId`, positive `quantity`, optional condition), plus a required reason. `Idempotency-Key` may be provided as a header or in the body. The server calculates line gross, proportional discount, tax, and refund total from the persisted sale; submitted refund amounts are not accepted. Returns default to immediate settlement. Set `settleImmediately: false` to persist a pending request for later approval/rejection/settlement.
- Conditions are `SALEABLE`, `DAMAGED`, `EXPIRED`, or `NON_SALEABLE`. Only saleable stock with a non-expired original lot is restored to inventory; other units are recorded in quarantine. Each return records the original sale-lot allocation and cost evidence where available.
- `GET /api/v1/sales/{saleId}/returns` lists a sale's return history. `GET /api/v1/returns?status=PENDING` lists shop returns; `GET /api/v1/returns/{returnId}` fetches one return. `POST /api/v1/returns/{returnId}/approve`, `/reject` (reason required), and `/settle` advance a pending/approved return. `GET /api/v1/refunds?status=SETTLED&saleId=...` lists refund audit transactions; `GET /api/v1/quarantined-stock` lists quarantined returned inventory.
- Sale-row write locks serialize return reservations and settlement; a shop-scoped unique idempotency key prevents duplicate requests. All writes occur in one Spring transaction, so a persistence failure rolls back refund, return, stock, and movement records together.
- A `409 IDEMPOTENCY_CONFLICT` means a key was reused with a different request. Invalid or over-return quantities/state transitions return `400`; missing or foreign sale/return IDs return `404`.
- `SETTLED` is the shop's recorded confirmation that the refund was paid. The API stores payment method and optional external reference; it does not call a payment gateway or initiate a transfer.

For a fresh MySQL schema, set `SMARTSTOCK_MYSQL_INTEGRATION=true` and the `SMARTSTOCK_TEST_DB_*` variables, then run `mvn -f backend/pom.xml -Dtest=FlywayMySqlIntegrationTest test`; it validates the current schema version. The separate V24 upgrade test requires a disposable MySQL account that can create and drop databases: set `SMARTSTOCK_MYSQL_MIGRATION_UPGRADE=true` and `SMARTSTOCK_MIGRATION_TEST_HOST`, `SMARTSTOCK_MIGRATION_TEST_PORT`, `SMARTSTOCK_MIGRATION_TEST_USERNAME`, and `SMARTSTOCK_MIGRATION_TEST_PASSWORD`, then run `mvn -f backend/pom.xml -Dtest=ReturnsMigrationUpgradeMySqlTest test`. It migrates a UUID-named temporary schema from V24 through current and removes that schema afterward.

## Purchases and dashboard

All purchase, supplier, and dashboard routes require a bearer token. Shop ownership is resolved from `ShopOwnerPrincipal`; client-provided shop IDs are not accepted.

- `GET /api/v1/supplier-quotes?productId=...` lists the authenticated shop's dated supplier/product quotes; `POST /api/v1/supplier-quotes` stores `supplierId`, `productId`, `unitPrice` (in the product's inventory unit), `availableQuantity`, `leadTimeDays`, `quoteDate`, and optional `validUntil`. Supplier and product references are checked in the authenticated shop and protected by composite tenant foreign keys.
- Quotes past `validUntil` are stale; without an explicit expiry, quotes older than seven days are stale. CAPI considers only current quotes from active suppliers with positive availability. It selects for stock coverage and lead-time risk, then quoted cost; it caps recommendations to quoted availability.
- Supplier reliability is shown only after five terminal purchase outcomes and measures fully received orders against fully received, partially received, and cancelled orders. Purchase history has no promised/actual delivery timestamps, so this proxy does not claim on-time reliability.

- `GET /api/v1/suppliers` lists the authenticated shop's suppliers. `POST /api/v1/suppliers` creates a shop-scoped supplier from `{"name":"..."}`.
- `POST /api/v1/purchases` creates a purchase draft with supplier/invoice/payment details, `additionalCharges`, and item lines (`productId`, ordered `quantity`, `unitCost`, line `discountAmount`, and `taxRate`). The server calculates line tax and purchase totals; submitted totals are never trusted.
- `PUT /api/v1/purchases/{purchaseId}` replaces the item lines and details only while the purchase is a draft.
- `POST /api/v1/purchases/{purchaseId}/order` moves a draft to `ORDERED`; it does not change stock.
- `POST /api/v1/purchases/{purchaseId}/receive` accepts item IDs and their **cumulative** received quantities. Only the positive difference from the current received quantity creates a `PURCHASE` stock movement. Repeating the same cumulative receipt is safe; quantities cannot be reduced or exceed ordered quantities. The database row lock serializes receipts per purchase.
- `POST /api/v1/purchases/{purchaseId}/cancel` cancels drafts or ordered purchases only. Received and partially received purchases are preserved and cannot be cancelled.
- `PATCH /api/v1/purchases/{purchaseId}/payment` updates payment status (`UNPAID`, `PARTIAL`, `PAID`) and optional payment method without changing receiving status.
- `GET /api/v1/purchases/{purchaseId}` returns purchase, supplier/invoice/payment data, item cost/tax/discount totals, ordered/received/remaining quantities, and linked stock movement references.
- `GET /api/v1/purchases?search=&status=&paymentStatus=&from=&to=&sort=date_desc&page=0&size=20` returns a shop-scoped page. Search covers purchase ID, supplier, and invoice number; date bounds are half-open (`from` inclusive, `to` exclusive). Sort options are `date_desc`, `date_asc`, `amount_desc`, and `amount_asc`; `size` is limited to 1–100.
- `GET /api/v1/dashboard?days=30` returns shop-scoped inventory valuation, sales and purchase metrics, low-stock items, alerts, recent transactions, deterministic business summaries, top sellers, category totals, and daily sales/purchase series. `days` is 7–90. Purchase-cost valuation and selling-price potential are separate; products without a purchase cost are excluded from cost valuation and counted explicitly.

Purchase creation, draft updates, receipt movements, product cost updates, and purchase state transitions run in database transactions. A received quantity increases stock only after confirmation; each increase is linked to its purchase item through the existing immutable `stock_movements` ledger. All purchase records and aggregations are tenant-scoped. The Flyway V5 migration extends the existing purchase tables rather than creating duplicate purchase entities.

Invoice review uses browser-based Tesseract OCR for PDF/image suggestions. Owners review and correct extracted supplier, invoice number/date, product matches, quantities, unit costs, discounts, and tax rates. Purchase creation is an explicit owner action. The confirmed original is uploaded to an authenticated purchase endpoint, stored outside static content with AES-GCM encryption at rest, and downloadable only within the owning shop. Set `INVOICE_ENCRYPTION_KEY` to base64 for a 32-byte key. Supplier plus normalized invoice number is fingerprinted per shop to reject duplicate invoices; the stored file hash also rejects duplicate file uploads.

## Festival Intelligence

- `GET/POST /api/v1/festivals`, `PUT/DELETE /api/v1/festivals/{id}` provide shop-scoped event management.
- `GET /api/v1/festivals/overlapping?from=YYYY-MM-DD&to=YYYY-MM-DD` uses inclusive local-date overlap bounds.
- Festival dates are `LocalDate`, interpreted against the persisted shop IANA timezone for reminders; no timestamp conversion is applied to date-only boundaries.
- Upcoming events create a deduplicated `FESTIVAL_EVENT` notification. Standard notification read, delete, and clear-read endpoints apply.
- This general calendar endpoint does not send a blanket multiplier into CAPI. Product-specific procurement signals use `/api/v1/festival-events` below.

## Locality Market Prices

- `GET /api/v1/market-prices?commodity=...&marketArea=...&from=...&to=...` returns shop-scoped price history, prior-observation deltas, source timestamps, and stale flags.
- `GET /api/v1/market-prices/locations?commodity=...` discovers distinct markets with observations recorded for the authenticated shop. Locations sort by same locality, city, then state where the recorded area matches shop profile text; market coordinates are not available, so this is a locality match rather than a distance radius.
- `POST /api/v1/market-prices` creates a manual observation; `POST /api/v1/market-prices/import` accepts CSV columns `commodity,market_area,market_name,price,unit,price_date,source`.
- `POST /api/v1/market-prices/sync-agmarknet?state=...&district=...&commodity=...` fetches Government of India OGD AGMARKNET records when `DATA_GOV_IN_API_KEY` is configured.
- `GET /api/v1/market-prices/providers` reports per-source configuration, most recent attempt/success, next scheduled attempt estimate, latest observation date, and safe diagnostics. `Open Food Facts Metadata` is explicitly metadata-only and is never reported as a price feed.
- Market-price responses preserve source price/unit and add `normalizedPrice`, `normalizedUnit`, conversion factor/rule version, source record ID, price definition, state, and currency. Supported rate conversions are quintal/kg/g to INR per kg and litre/ml to INR per litre. Pack and piece observations remain unnormalized unless an explicit future validated rule is added.
- Secondary and packaged feed URLs must return a JSON object with a `records` array. Each record must provide `commodity`, `market_area`, `market_name`, `price`, `unit`, and `price_date`; optional fields include `source`, `source_record_id`, `price_definition`, `currency`, `state`, `min_price`, `max_price`, `arrival_quantity`, `arrival_unit`, `brand`, and `pack_size`. Missing price dates/units/market identity are rejected instead of being guessed. Currency defaults to INR only for configured Indian feeds; explicitly non-INR observations are retained without INR normalization.
- Imported festival responses include the provider's original date range, revision, regional name, scope, tentative flag, and date status. Imported product links remain suggestions requiring owner review. An owner date correction is retained if a later provider refresh disagrees, with the latest source range preserved separately and the conflict exposed in `dateStatus` / `calendarDateNotes`.
- CAPI looks up market prices by the product's mapped `marketCommodity`; products without a mapping retain the product-name lookup fallback. It prefers the configured shop locality, then the best matching recorded locality, and reports the chosen area plus a fallback reason in its AI context. Market records without a comparable unit or older than seven days are flagged stale and excluded from the active market-price input.
- Product-to-commodity mappings and market observations are shop-scoped. Nearby-market discovery reflects observations already recorded for that shop; it does not imply that every regional market is covered by the upstream source.
- `POST /api/v1/shop-profile/detect-location` is an explicit address lookup through the configured geocoder. Coordinates are cached on the shop and locality can be corrected in settings.

## AI & Procurement Intelligence (CAPI)

All AI endpoints below require an authenticated Bearer token. The authenticated shop scope is obtained directly from `ShopOwnerPrincipal`. Client-supplied shop IDs are never accepted or used.

### Festival event calendar

- `GET /api/v1/festival-events` lists configured event occurrences for the authenticated shop.
- `POST /api/v1/festival-events` creates an occurrence with `eventName`, `startDate`, `endDate`, optional `state` and `city`, and up to 100 shop-owned `productIds`.
- `PUT /api/v1/festival-events/{eventId}` updates an occurrence; `DELETE` removes it and its product associations.
- Dates are explicit owner-entered local calendar dates. The service does not infer lunar festival dates or add a default calendar.
- Sales instants are mapped to India Standard Time (`Asia/Kolkata`) when applying event and comparison date boundaries.
- `GET /api/v1/festival-events/{eventId}/analysis` compares associated product sales during matching earlier occurrences (same event name, state and city) with sales in the 28 days before each occurrence. It requires at least two comparable occurrences and a positive normal-period baseline for product-level estimates. Missing evidence returns null estimates and `INSUFFICIENT_HISTORY`.
- Suggested additional quantity is the historical incremental event-period quantity only. It is not a purchase order quantity and does not account for current inventory, open orders, supplier lead time, budget, or expiry.
- Creating or editing a future occurrence generates a deduplicated `FESTIVAL_DEMAND` notification for products with sufficient history and observed increases.
- At least one product ID is required for a product-scoped occurrence. The React Festivals workspace requires owners to select products and displays each selected product's historical signal. An unassociated legacy calendar event is never treated as an all-products multiplier.
- The procurement endpoint passes a historical event factor to the AI service only for an upcoming configured event with sufficient sales evidence for an associated product. The factor adjusts demand only for that product and the event dates inside the forecast/lead-time window; low-confidence event history keeps recommendation confidence low.

### GET /api/v1/ai/status
Checks analytical service health and supported capabilities.
- Response: `{"status": "ok", "supported_capabilities": ["inventory-insights", "demand-forecast", "procurement-recommendations"]}`

### GET /api/v1/ai/inventory-insights
Analyzes the authenticated shop's product inventory for stockout and low-stock risks.
- Response:
  ```json
  {
    "analyzed_at": "2026-11-26T10:00:00Z",
    "product_count": 12,
    "low_stock_count": 2,
    "out_of_stock_count": 1,
    "risks": [
      {
        "product_id": 7,
        "product_name": "Basmati Rice",
        "sku": "RICE-1",
        "unit": "kg",
        "current_stock": 1.5,
        "low_stock_threshold": 5.0,
        "risk_type": "approaching_threshold",
        "stock_coverage_days": null,
        "forecast_demand": null,
        "reason": "Stock is at or below the configured low-stock threshold.",
        "confidence": "high",
        "data_sufficiency": "sufficient"
      }
    ]
  }
  ```

### POST /api/v1/ai/demand-forecast
Predicts future demand for a product within the authenticated shop using historical daily sales.
- Request:
  ```json
  {
    "productId": 7,
    "horizonDays": 30
  }
  ```
- Response:
  ```json
  {
    "product_id": 7,
    "forecast_horizon_days": 30,
    "predicted_daily_quantities": [1.5, 1.5, ...],
    "predicted_total_quantity": 45.0,
    "uncertainty": "Training residual RMSE: 0.2450",
    "confidence": "medium",
    "data_sufficiency": "limited",
    "model_or_rule": "linear_regression_time_trend",
    "evaluation_metrics": {
      "mae": 0.21,
      "rmse": 0.245,
      "wape": 0.14
    },
    "reason": "Forecast uses verified aggregated sales history only."
  }
  ```
- When fewer than 14 daily sales exist: returns `baseline_recent_average` with `data_sufficiency="insufficient"`, `confidence="low"`, and an explanation that sales history is insufficient for model training.

### POST /api/v1/ai/procurement-recommendations
Generates context-aware replenishment suggestions across the authenticated shop's catalog.
- Request (optional body):
  ```json
  {
    "leadTimeDays": 7,
    "horizonDays": 30,
    "availableBudget": 1500.00
  }
  ```
- Response:
  ```json
  {
    "analyzed_at": "2026-11-26T10:00:00Z",
    "recommendations": [
      {
        "product_id": 7,
        "recommendation_type": "replenish",
        "current_stock": 1.5,
        "forecast_demand": 45.0,
        "suggested_quantity": 43.5,
        "reason": "Lead-time demand exceeds current stock.",
        "confidence": "medium",
        "data_sufficiency": "limited",
        "model_or_rule": "linear_regression_time_trend_plus_lead_time"
      }
    ]
  }
  ```
- Accounts for available purchasing budget and marks constrained quantities with `recommendation_type="budget_constrained"`.
- When configured event history is available, the service applies the observed event uplift for overlapping event days and explains the event signal. It does not apply event adjustments when general sales history is insufficient for the forecast.

## Errors

Use the RFC 9457 Problem Details shape where applicable:

```json
{
  "type": "about:blank",
  "title": "Request could not be processed",
  "status": 400,
  "detail": "A safe, actionable message",
  "instance": "/api/v1/resource",
  "code": "VALIDATION_ERROR",
  "traceId": "opaque-request-id"
}
```

Never return stack traces, SQL, secrets, internal hostnames, or customer/shop financial data in generic errors. Validation errors may identify invalid field names, but must not echo sensitive submitted values.

## Validation and compatibility

Validate all inputs on the server, use explicit DTOs rather than persistence entities at API boundaries, and use decimal representations for money/quantities. Keep response fields additive within a version; breaking changes require a new API version. Include pagination for growing collections. Any future AI request must contain aggregated shop data only and include a bounded time range and payload size.
