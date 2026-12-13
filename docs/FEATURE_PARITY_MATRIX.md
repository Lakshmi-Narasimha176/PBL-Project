# SmartStock 2.0 implementation inventory

**Audit baseline:** 2026-12-13, branch `feature/billing-api-integration`, commit `281c519`. The checkout was clean. This inventory records code and documentation evidence; the statuses below are not live-system claims.

## Status key

- **Implemented and verified:** capability exists and has relevant automated or recorded integration evidence.
- **Implemented, verification pending:** implementation exists, but this audit did not establish runtime behavior.
- **Partial:** some required workflows are present, with concrete gaps listed.
- **Missing:** no usable implementation found in the inspected client or service.
- **Blocked:** depends on external access, credentials, service availability, or representative data unavailable in the repository audit.

## Feature parity matrix

| Capability | React web | JavaFX desktop | Shared backend / AI | Audit finding |
|---|---|---|---|---|
| Authentication and account | Implemented, verification pending | Implemented, verification pending | JWT owner/shop association present | Live cross-client auth and isolation checks remain open. |
| Dashboard and analytics | Implemented, automated tests present | Implemented, live E2E tests present | Dashboard and reports APIs present | Desktop includes separate mock analytics launcher; authenticated overview uses backend. Recheck calculations against isolated MySQL. |
| Product catalogue and editing | Implemented, automated UI verified | Implemented, verification pending | Shop-scoped list/create/update/deactivate and stock-adjustment APIs present | Web workspace now supports search, create/edit, deactivate and ledger adjustments. Live shared DB verification remains open. |
| Sales and billing | Implemented, automated UI verified | Implemented, verification pending | Sales persistence, stock deduction, FEFO and MySQL tests present | Web workspace now submits billing, tax and payment method through shared API and refreshes catalogue stock. Live sale/FEFO DB evidence remains open. |
| Purchases and receipts | Implemented, tests present | Implemented, verification pending | Purchase, receipt, payments and stock movements present | Live MySQL verification and cross-client review required. |
| Invoice OCR and encrypted storage | Partial | Missing | Shop-scoped encrypted document storage and duplicate checks present | Browser OCR review creates a draft and requires existing-product matching; OCR new-product detection is absent. Desktop purchase screen has no OCR review flow. |
| Supplier management and quotes | Implemented, verification pending | Partial | Supplier and quote APIs present | Desktop supplier screens have a separate illustrative mock repository; they are not the shared backend workspace. |
| Inventory batches and FEFO | Not exposed directly | Not exposed directly | Implemented; migrations and sale logic/tests present | Live MySQL FEFO sale remains open. |
| AI insights and CAPI | Missing | Implemented, verification pending | FastAPI analytics and Spring aggregation present | AI tests and prior desktop first-load evidence documented; web has no AI workspace. |
| Festival / seasonal intelligence | Implemented, tests present | Missing | Shop-scoped product events, historical analysis, CAPI context and scheduler present | Regional calendar presets/integration and live both-client checks remain open. |
| Local market prices | Implemented, tests present | Missing | Manual/CSV/optional AGMARKNET, locality and dated history present | External provider verification and prediction evidence remain open; no validated forecast is claimed. |
| Locality / shop configuration | Implemented, tests present | Partial | Profile, timezone and geocoding support present | Desktop profile works; browser exposes full profile. Local preferences remain session-local. |
| Notifications | Implemented, verification pending | Implemented, verification pending | Persisted shop notifications and schedulers present | A disconnected mock Notifications Centre also exists; live JavaFX owner-session refresh remains open. |
| Reports and exports | Implemented, tests present | Implemented, verification pending | Shop-scoped report API present | Export and accounting calculations still require isolated MySQL comparison. |
| Production configuration and deployment | Partial | Partial | Environment samples, timeouts and health endpoints present | No deployment target, credentials, deployment, or production smoke evidence found. |

## Existing foundations retained

- Spring Boot is the business system of record; both intended clients call its APIs, and FastAPI receives derived shop-scoped analytical payloads without database credentials.
- JWT authentication, shop-scoped repositories/controllers, Flyway migrations V1–V20, invoice encryption and fingerprint-based duplicate protection are present.
- Product editing, stock ledger adjustments, purchase lifecycle, FEFO allocation, festival history, market price observations, supplier quotes, CAPI, and forecasting validation code are present in the backend or desktop.
- Browser invoice OCR uses Tesseract/PDF.js and owner review before draft creation. It does not currently satisfy automatic new catalogue item creation or desktop parity.
- Forecast documentation explicitly limits benchmark claims to FreshRetailNet-50K and reports the lack of representative Indian shop data.

## Ordered implementation plan

1. Add a React product and inventory workspace using the existing shop-scoped APIs; add API/client coverage and align active/deactivated and adjustment behavior with JavaFX.
2. Add a React billing workspace using the existing authenticated sales API, preserving server-side discount/tax calculations, inventory deduction and FEFO behavior.
3. Connect the JavaFX supplier workspace and remaining core screens to the shared APIs; retire mock data from product navigation while retaining clearly isolated demo launchers where useful.
4. Complete invoice OCR line matching, new-product confirmation, batches/expiry capture, duplicate protection and transactional receipt across both clients.
5. Run authenticated sale and FEFO workflows against an isolated MySQL schema; verify visible balances in both clients.
6. Close festival and market intelligence gaps only where evidence supports the signal; do not claim price prediction until validated data and backtests exist.
7. Verify CAPI payload provenance, budget, supplier availability/lead-time and low-confidence behavior end to end.
8. Run the documented 7/14/30-day forecasting validation on representative retailer data if authorized data is available; otherwise retain the stated limitation.
9. Verify dashboard, notifications, reports, tenant isolation, failure modes and migration behavior with the isolated integration environment.
10. Prepare deployment configuration and procedures; production verification remains blocked until hosting and credentials are provided.

## Verification boundary at audit start

The repository contains automated UI, service, integration, and live-E2E test classes plus a prior validation report. Their presence does not mean they were run in this task. Service availability, database connectivity, credentials, representative retailer data and production hosting have not yet been established.
