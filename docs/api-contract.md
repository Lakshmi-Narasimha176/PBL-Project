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
- Logout clears the in-memory desktop session. The desktop does not persist access tokens.
- Only registration, login and health endpoints are public. All other routes require authentication.
- Business controllers must derive the shop scope from `ShopOwnerPrincipal`; client-supplied shop IDs are not authorization. Business repository reads must include the authenticated shop ID.
- The V2 Flyway migration adds `shop_owners`, a one-to-one relationship to existing shops, a unique normalized owner email, and a unique shop ownership constraint. V1 is unchanged.

Registration requires a valid email and a 12-72 character password with lowercase, uppercase, numeric and symbol characters. Passwords are stored with BCrypt. Generate `SMARTSTOCK_JWT_SECRET` as a private Base64-encoded random key of at least 32 bytes before starting Spring.

## Products and inventory

All routes below require a bearer token. The authorized shop is derived from `ShopOwnerPrincipal`; requests do not accept a shop ID as an authorization scope. Responses use DTOs and never expose JPA entities.

- `POST /api/v1/products` creates a product and its immutable opening-stock movement. Required fields: `name`, `unit`, `purchasePrice`, `lowStockThreshold`, and nonnegative `openingStock`. Optional fields: `sku`, `category`, and `sellingPrice`. Prices are user-provided; the API does not invent defaults.
- `GET /api/v1/products?search=<name>` lists the authenticated shop's products and calculated stock. `search` is optional and matches product names.
- `GET /api/v1/products/{productId}` returns product details and calculated stock.
- `PUT /api/v1/products/{productId}` edits product details without changing stock history. `purchasePrice` remains required; `sellingPrice`, `sku`, and `category` may be null or omitted.
- `PATCH /api/v1/products/{productId}/deactivate` marks a product inactive without deleting it or its movements.
- `GET /api/v1/inventory/products/{productId}/movements` returns the product's append-only stock movement history.
- `POST /api/v1/inventory/products/{productId}/adjustments` appends a nonzero signed `quantityDelta` and requires a nonblank `reason`. An adjustment that would make stock negative is rejected.

Money and quantities are nonnegative where applicable, use up to 15 integer and 4 fractional digits, and are validated server-side. Stock is calculated as the sum of immutable movement deltas; the V3 migration adds product metadata and opening-movement support without changing V1 or V2.

## AI & Procurement Intelligence (CAPI)

All AI endpoints below require an authenticated Bearer token. The authenticated shop scope is obtained directly from `ShopOwnerPrincipal`. Client-supplied shop IDs are never accepted or used.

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
