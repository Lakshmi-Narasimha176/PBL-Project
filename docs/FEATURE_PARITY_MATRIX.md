# SmartStock 2.0 implementation inventory

**Audit baseline:** 2026-12-13, branch `feature/billing-api-integration`, commit `281c519`. The checkout was clean. This inventory records code and documentation evidence; the statuses below are not live-system claims.

## Status key

- **Implemented and verified:** capability exists and has relevant automated or recorded integration evidence.
- **Implemented, verification pending:** implementation exists, but this audit did not establish runtime behavior.
- **Partial:** some required workflows are present, with concrete gaps listed.
- **Missing:** no usable implementation found in the inspected client or service.
- **Blocked:** depends on external access, credentials, service availability, or representative data unavailable in the repository audit.

## Feature parity matrix

Status is based on this checkout's routes/screens, API client calls, test source/results, and the validation report. “Live integration” means a workflow against running services and an isolated MySQL schema, not an HTTP health check. **No live integration workflows were run in this turn**: test database credentials/enable flag and app services were unavailable. Historical verification is identified in the notes rather than treated as a fresh run.

| Capability | Implemented in React | Implemented in JavaFX | Connected to real backend APIs | Automated-test verified | Live integration verified | Evidence / remaining gap |
|---|---|---|---|---|---|---|
| Authentication and account | Yes | Yes | Yes, JWT and shop scoped | Backend auth tests; no complete client journey this turn | No this turn | Cross-client session behavior and tenant access attempts still need isolated integration checks. |
| Dashboard and analytics | Yes | Yes | Yes | React dashboard tests; JavaFX dashboard and backend tests | No this turn | Prior validation recorded a JavaFX owner session. Desktop also has a separate mock analytics demo launcher. Reconcile calculations with isolated MySQL. |
| Product catalogue, edit, deactivate, stock adjustment | Yes | Yes | Yes: shop-scoped product and stock movement APIs | React product workflow; JavaFX API client and backend product tests | No this turn | Both clients submit edits and adjustments to the shared API. Cross-client persistence was not checked live. |
| Sales and billing | Yes | Yes | Yes: sales create/history API; backend enforces stock/FEFO | React sales workflow; JavaFX billing/recovery/API and backend tests | No this turn | Sale, actual batch allocation, movement ledger and both-client stock refresh need isolated MySQL verification. |
| Purchases and receipts | Yes | Yes | Yes: draft/order/receipt/payment APIs | React purchase-related tests; JavaFX purchase UI/API and backend tests | No this turn | End-to-end receipt and inventory consistency still need isolated MySQL checks. |
| Invoice OCR and encrypted storage | Partial | Partial: local OCR, editable owner review, purchase creation and secure invoice upload | Yes: authenticated purchase and encrypted, tenant-scoped invoice APIs | React OCR flow; JavaFX OCR parser/image, review matching and multipart API tests; backend encryption/duplicate tests | No this turn | JavaFX supports PDF plus ImageIO raster formats; OCR handles at most five pages/frames and English. It preselects exact matches only, requires owner matching/review, checks duplicate invoice identity in the backend, creates a draft and uploads encrypted original/normalized file. Stock changes only on receipt. OCR path does not create new catalogue products. |
| Supplier records and purchase history | Yes | Yes | Yes, authenticated supplier CRUD and history | JavaFX supplier UI/service/API and backend tests; React workflow has shared APIs | No this turn | Production JavaFX uses `SupplierService(BackendApi)`; a separately launchable mock supplier demo remains isolated. |
| Supplier quotes, price, availability, lead time | Yes | Yes | Yes: shared supplier quote API | React suite; JavaFX quote API client test added this turn; quote UI lacks dedicated UI test | No this turn | JavaFX workspace now records and lists persisted quotes; complete-delivery rate is explicitly not on-time performance. |
| Inventory batches and FEFO | Not directly exposed | Not directly exposed | Yes, backend sale service and migrations | Backend unit tests; MySQL integration tests are opt-in/skipped | No this turn | Legacy unbatched stock and tracked expiry behavior still require live MySQL sale verification. |
| AI inventory insights and CAPI procurement | Yes | Yes | Yes: Spring aggregates shop data and calls FastAPI | React AI Insights tests; JavaFX AI view/client; backend/AI suites | No this turn | React shows returned recommendations, confidence, reasons, linked festival dates, market observations, quotes and model metrics. The service response doesn't expose every source field as structured data. |
| Product-linked festival intelligence | Yes | Yes | Yes: shop-scoped event/analysis APIs | React event tests; JavaFX API client test; backend event tests | No this turn | JavaFX now has native CRUD and historical analysis. Regional calendar presets and live event-to-CAPI checks remain open. |
| Local market prices and commodity mapping | Yes | Yes | Yes: profile, product mapping, prices, locations APIs | React market tests; JavaFX API client and backend market tests | No this turn | JavaFX now has native locality edit, mapping, entry, history and comparison. Manual/CSV/AGMARKNET parity is incomplete on desktop. No validated price-increase predictor is claimed. |
| Shop locality and timezone | Yes | Partial | Yes: shop profile API | React settings tests; JavaFX profile/API tests | No this turn | JavaFX market workspace saves the market area using the profile API. The desktop settings form does not expose timezone/locality choices directly. |
| Notifications | Yes | Yes | Yes, persisted shop notifications | React tests; JavaFX notification tests; backend tests | No this turn | A separate demo Notifications Centre still uses illustrative data; authenticated workspace uses the API. |
| Reports and exports | Yes | Yes | Yes | React report tests; JavaFX report tests/API; backend tests | No this turn | MySQL calculations and accounting assumptions still require live comparison. |
| Deployment and production operations | Partial | Partial | Environment configuration and health APIs exist | Build and automated suite checks only | No | No deployment target, credentials, production deployment, or smoke test found. |

## Existing foundations retained

- Spring Boot is the business system of record; both intended clients call its APIs, and FastAPI receives derived shop-scoped analytical payloads without database credentials.
- JWT authentication, shop-scoped repositories/controllers, Flyway migrations V1–V20, invoice encryption and fingerprint-based duplicate protection are present.
- Product editing, stock ledger adjustments, purchase lifecycle, FEFO allocation, festival history, market price observations, supplier quotes, CAPI, and forecasting validation code are present in the backend or desktop.
- Browser invoice OCR uses Tesseract/PDF.js and owner review before draft creation. It does not currently satisfy automatic new catalogue item creation or desktop parity.
- Forecast documentation explicitly limits benchmark claims to FreshRetailNet-50K and reports the lack of representative Indian shop data.

## Remaining implementation and release gates

1. Complete manual MySQL integration verification for cross-client product updates, sale/FEFO batch deduction, invoice receipt and supplier/festival/market persistence once isolated test credentials and services are available.
2. Inspect CAPI payload provenance, budget, supplier availability/lead-time and low-confidence behavior in an authenticated live workflow.
3. Verify shop locality/timezone editing in JavaFX Settings as well as the market workspace.
4. Run the documented 7/14/30-day forecasting validation on representative retailer data if authorized data is available; otherwise retain the stated limitation.
5. Complete tenant-isolation and failure-mode checks, then prepare deployment configuration and operational procedures. Production verification remains blocked until a target environment and credentials are provided.

## Verification boundary at audit start

The repository contains automated UI, service, integration, and live-E2E test classes plus a prior validation report. Their presence does not mean they were run in this task. Service availability, database connectivity, credentials, representative retailer data and production hosting have not yet been established.
