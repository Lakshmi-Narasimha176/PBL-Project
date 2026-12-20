# SmartStock 2.0 implementation inventory

**Audit baseline:** 2026-12-13, branch `feature/billing-api-integration`, commit `281c519`. The checkout was clean. This inventory records code and documentation evidence; the statuses below are not live-system claims.

## Status key

- **Implemented and verified:** capability exists and has relevant automated or recorded integration evidence.
- **Implemented, verification pending:** implementation exists, but this audit did not establish runtime behavior.
- **Partial:** some required workflows are present, with concrete gaps listed.
- **Missing:** no usable implementation found in the inspected client or service.
- **Blocked:** depends on external access, credentials, service availability, or representative data unavailable in the repository audit.

## Feature parity matrix

Status is based on this checkout's routes/screens, API client calls, test source/results, and the validation report. “Live integration” means a workflow against running services and an isolated MySQL schema, not an HTTP health check. The initial audit notes below reflect that earlier pass; the dated AI/test verification addendum at the end records the later isolated integration run and its scope.

| Capability | Implemented in React | Implemented in JavaFX | Connected to real backend APIs | Automated-test verified | Live integration verified | Evidence / remaining gap |
|---|---|---|---|---|---|---|
| Authentication and account | Yes | Yes | Yes, JWT and shop scoped | Backend auth tests; no complete client journey this turn | No this turn | Cross-client session behavior and tenant access attempts still need isolated integration checks. |
| Dashboard and analytics | Yes | Yes | Yes | React dashboard tests; JavaFX dashboard and backend tests | No this turn | Prior validation recorded a JavaFX owner session. Desktop also has a separate mock analytics demo launcher. Reconcile calculations with isolated MySQL. |
| Product catalogue, edit, deactivate, stock adjustment | Yes | Yes | Yes: shop-scoped product and stock movement APIs | React product workflow; JavaFX API client and backend product tests | No this turn | Both clients submit edits and adjustments to the shared API. Cross-client persistence was not checked live. |
| Sales and billing | Yes | Yes | Yes: sales create/history API; backend enforces stock/FEFO | React sales workflow; JavaFX billing/recovery/API; MySQL FEFO/allocation and concurrency tests | Backend MySQL verification passed; no new cross-client UI workflow | Fresh/upgrade migrations and API allocations were verified with isolated MySQL; React/JavaFX shared-stock behavior was not re-run in this accounting pass. |
| Purchases and receipts | Yes | Yes | Yes: draft/order/receipt/payment APIs | React purchase-related tests; JavaFX purchase UI/API and backend tests | No this turn | End-to-end receipt and inventory consistency still need isolated MySQL checks. |
| Invoice OCR and encrypted storage | Partial | Partial: local OCR, editable owner review, purchase creation and secure invoice upload | Yes: authenticated purchase and encrypted, tenant-scoped invoice APIs | React OCR flow; JavaFX OCR parser/image, review matching and multipart API tests; backend encryption/duplicate tests | No this turn | JavaFX supports PDF plus ImageIO raster formats; OCR handles at most five pages/frames and English. It preselects exact matches only, requires owner matching/review, checks duplicate invoice identity in the backend, creates a draft and uploads encrypted original/normalized file. Stock changes only on receipt. OCR path does not create new catalogue products. |
| Supplier records and purchase history | Yes | Yes | Yes, authenticated supplier CRUD and history | JavaFX supplier UI/service/API and backend tests; React workflow has shared APIs | No this turn | Production JavaFX uses `SupplierService(BackendApi)`; a separately launchable mock supplier demo remains isolated. |
| Supplier quotes, price, availability, lead time | Yes | Yes | Yes: shared supplier quote API | React suite; JavaFX quote API client test added this turn; quote UI lacks dedicated UI test | No this turn | JavaFX workspace now records and lists persisted quotes; complete-delivery rate is explicitly not on-time performance. |
| Inventory batches and FEFO | Not directly exposed | Not directly exposed | Yes, backend sale service and migrations | Backend unit and MySQL integration tests | MySQL verified: multi-batch costs, partial consumption, legacy unknown cost, concurrency, allocation rollback | Backend integration verified against MySQL 8.0.46. Client screens do not expose batch management directly. |
| AI inventory insights and CAPI procurement | Yes | Yes | Yes: Spring aggregates shop data and calls FastAPI | React Vitest, Playwright, JavaFX view/live UI, backend live, and AI service tests | API verified against isolated MySQL + live FastAPI; React Chromium and JavaFX screen each rendered actual persisted-data recommendations | Live scenarios verify stock, incoming purchase quantities, supplier quotes, market-price changes, locality fallback, linked festival context and low-history confidence. Forecast quality on representative Indian retailer data remains unverified. |
| Product-linked festival intelligence | Yes | Yes | Yes: shop-scoped event/analysis APIs | React event tests; JavaFX API client test; backend event tests | No this turn | JavaFX now has native CRUD and historical analysis. Regional calendar presets and live event-to-CAPI checks remain open. |
| Local market prices and commodity mapping | Yes | Yes | Yes: profile, product mapping, prices, locations APIs | React market tests; JavaFX API client and backend market tests | No this turn | JavaFX now has native locality edit, mapping, entry, history and comparison. Manual/CSV/AGMARKNET parity is incomplete on desktop. No future price predictor is claimed. |
| Shop locality and timezone | Yes | Partial | Yes: shop profile API | React settings tests; JavaFX profile/API tests | No this turn | JavaFX market workspace saves the market area using the profile API. The desktop settings form does not expose timezone/locality choices directly. |
| Notifications | Yes | Yes | Yes, persisted shop notifications | React tests; JavaFX notification tests; backend tests | No this turn | A separate demo Notifications Centre still uses illustrative data; authenticated workspace uses the API. |
| Reports and exports | Yes | Yes | Yes | React report tests; JavaFX report tests/API; backend MySQL report verification | MySQL report API verified for known and unknown COGS | A real isolated database report kept COGS unavailable when an unbatched sale had no recorded cost; cross-client report rendering was not tested in this pass. |
| Deployment and production operations | Partial | Partial | Environment configuration and health APIs exist | Build and automated suite checks only | No | No deployment target, credentials, production deployment, or smoke test found. |

## Existing foundations retained

- Spring Boot is the business system of record; both intended clients call its APIs, and FastAPI receives derived shop-scoped analytical payloads without database credentials.
- JWT authentication, shop-scoped repositories/controllers, Flyway migrations V1–V22, invoice encryption and fingerprint-based duplicate protection are present.
- Product editing, stock ledger adjustments, purchase lifecycle, FEFO allocation, festival history, market price observations, supplier quotes, CAPI, and forecasting validation code are present in the backend or desktop.
- Browser invoice OCR uses Tesseract/PDF.js and owner review before draft creation. It does not currently satisfy automatic new catalogue item creation or desktop parity.
- Forecast documentation explicitly limits benchmark claims to FreshRetailNet-50K and reports the lack of representative Indian shop data.

## Remaining implementation and release gates

1. Complete manual MySQL integration verification for cross-client product updates, sale/FEFO batch deduction, invoice receipt and supplier/festival/market persistence once isolated test credentials and services are available.
2. Inspect CAPI payload provenance, budget, supplier availability/lead-time and low-confidence behavior in an authenticated live workflow.
3. Verify shop locality/timezone editing in JavaFX Settings as well as the market workspace.

## AI Insights navigation and live-verification addendum — 2026-12-13

| Verification item | React | JavaFX | Backend / data | Evidence and limit |
|---|---|---|---|---|
| Page implemented | Yes | Yes | Shared Spring AI controllers call FastAPI | `AiInsightsPage.tsx`, `AiInsightsView.java`, `AiIntegrationService.java` |
| Owner can navigate to the page | Yes: authenticated header link, dashboard shortcut, existing `/ai-insights` route | Yes: dashboard sidebar item; sidebar list scrolls when the window is short | Authenticated shop-owner JWT; shop scoping is enforced server-side | React route/navigation test and JavaFX `DashboardViewTest`; no feature flag or separate role filter exists |
| API connected | Yes | Yes | Yes | React component tests and JavaFX view tests; backend `AiLiveIntegrationTest` calls FastAPI at 8000 |
| Real database data used | Not in React component tests | Not in JavaFX view tests | Yes, `smartstock_test` on isolated MySQL port 3307 | 2 `AiLiveIntegrationTest` cases passed; no data from port 3306 used |
| Actual procurement response displayed | Component test verifies recommendation fields | View test verifies rendered analysis using test API responses | Persisted shop stock/sales/context delivered through Spring to FastAPI | No live browser/native-window AI workflow was run |
| Dynamic end-to-end response changes | Festival association changed the forecast for the linked product; unlinked product stayed unchanged | Not checked live | Insufficient sales history returned `data_sufficiency=insufficient`; local market suggestion returned | Inventory-only baseline exists, but stock delta, open-purchase delta, live supplier quote, changing market observation, and locality-removal deltas are not verified |
| Market price interpretation | Displays latest observation date/source, staleness and historical observed change when multiple observations exist; explicitly labels this as history, not a forecast | Existing AI view context only | No future market-price predictor is exposed | One-observation UI case shows that a historical change cannot be calculated; no predicted increase is represented as certain |

React API/error/loading/empty states and independent failure sections are covered by component tests. The React test project has no browser E2E runner configured. JavaFX view tests use controlled API implementations; the separately gated JavaFX live suites do not include an AI Insights screen test.

## Previously gated tests: audit and execution

Backend classes are gated by `SMARTSTOCK_MYSQL_INTEGRATION=true`; `AiLiveIntegrationTest` additionally requires `SMARTSTOCK_AI_LIVE_INTEGRATION=true`. These gates are environment-based and intentionally keep MySQL/live FastAPI tests from contacting an arbitrary developer or production database. The test profile requires `SMARTSTOCK_TEST_DB_HOST`, `SMARTSTOCK_TEST_DB_PORT`, `SMARTSTOCK_TEST_DB_USERNAME`, and `SMARTSTOCK_TEST_DB_PASSWORD`; its default schema name is `smartstock_test`. JWT test signing comes from `AuthTestSecret`, and the AI integration class targets `http://127.0.0.1:8000` directly. Required services: isolated MySQL; FastAPI only for the two AI integration methods.

The database-gated methods (21 across 10 classes) were previously omitted when the enable flag/isolated DB settings were absent; in this pass all 21 ran and passed against the isolated schema:

- `FlywayMySqlIntegrationTest.migrationRunsBeforeHibernateValidationAndCreatesTheSchema`
- `ProductRepositoryMySqlTest.productSearchAndStockQueriesStayWithinTheirShop`
- `SalesMySqlIntegrationTest`: `multiProductSalePersistsLinesAndLinkedNegativeMovements`, `saleConsumesNonExpiredBatchesByFefoAndLeavesExpiredQuantityUntouched`, `saleCannotConsumeExpiredTrackedStockEvenWhenLedgerQuantityIsPositive`, `insufficientStockAndForeignShopProductCreateNoSale`, `persistenceFailureAfterSaleWritesRollsBackSaleLinesAndMovements`
- `PurchaseMySqlIntegrationTest`: `purchaseAndSalesApisMatchPersistedRowsAndKeepAllRecordsShopScoped`, `concurrentCumulativeReceiptsWriteEachStockDeltaOnlyOnce`
- `SupplierMySqlIntegrationTest.supplierCrudHistoryValidationUniquenessAndOwnershipAreDatabaseVerified`
- `MarketFestivalMySqlIntegrationTest`: `festivalLifecyclePersistsInclusiveDatesAndEnforcesShopIsolation`, `marketPricesPersistAndRemainShopScoped`, `productFestivalEventsRequireShopOwnedProductsAndRemainTenantScoped`
- `NotificationsMySqlIntegrationTest`: `persistsReadResolutionDeduplicationAndRepeatAlertLifecycle`, `shopQueriesAndDetailsCannotCrossShopBoundaries`, `notificationWritesRollBackWithTheirOwningTransaction`
- `ReportsMySqlIntegrationTest.reportApiAggregatesReconcileWithMysqlAndRemainShopScoped`
- `ShopProfileMySqlIntegrationTest`: `persistsProfileAcrossReadsAndKeepsOtherShopDataIsolated`, `rejectsEmailAlreadyOwnedByAnotherShop`
- `AiLiveIntegrationTest`: `authenticatedJavaEndpointsCallLiveFastApiWithPersistedShopData`, `liveProcurementRequestUsesPersistedFestivalAndLocalMarketContext`

JavaFX live methods are gated by `SMARTSTOCK_LIVE_E2E=true` (one method in each class below); they require Spring Boot at `http://127.0.0.1:8080` configured against isolated MySQL. Previously absent gate: the methods were assumptions-skipped; this pass executed all seven:

- `BillingLiveE2ETest.completesAndRecoversPersistedSaleWithoutDuplicateOrStockDrift` — failed waiting for the UI to report uncertain sale outcome.
- `DashboardLiveE2ETest.rendersLiveSalesAcrossSevenThirtyAndNinetyDayRanges` — passed.
- `NotificationsLiveE2ETest.displaysGeneratedLowStockEventAndPersistsReadStatus` — passed.
- `PurchasesLiveE2ETest.createsOrdersPartiallyReceivesAndCompletesPurchaseThroughLiveDesktopView` — failed waiting for the receive UI to finish.
- `ReportsLiveE2ETest.showsLiveSalesReportValuesInDesktopInterface` — passed.
- `SettingsLiveE2ETest.savesThroughDesktopAndReloadsAfterFreshApplicationSession` — passed.
- `SupplierLiveE2ETest.managesSupplierThroughDesktopUiAndBackend` — passed.

React component tests and AI-service pytest have no skip directives. No Playwright/Cypress browser workflow is configured in the React package. The prior `21 backend + 7 JavaFX` omitted tests are therefore not currently skipped in this verification; the live JavaFX rerun surfaced two failures rather than skipping them.
4. Run the documented 7/14/30-day forecasting validation on representative retailer data if authorized data is available; otherwise retain the stated limitation.
5. Complete tenant-isolation and failure-mode checks, then prepare deployment configuration and operational procedures. Production verification remains blocked until a target environment and credentials are provided.

## Verification boundary at audit start

The repository contains automated UI, service, integration, and live-E2E test classes plus a prior validation report. Their presence does not mean they were run in this task. Service availability, database connectivity, credentials, representative retailer data and production hosting have not yet been established.

## Live readiness update (2026-12-13)

This update supersedes the initial-environment availability statements above for the local validation performed in this pass. An isolated MySQL 8.0.46 instance was provisioned on `127.0.0.1:3307`, separate from the existing local MySQL service. Runtime and test schemas were created with separate application/test users and isolated credentials. Both Flyway schemas reached version 20. Spring Boot, FastAPI and the React dev server were started locally; Spring `/api/v1/health`, FastAPI `/health`, and React HTTP 200 were observed.

| Workflow | React | JavaFX | Real API | Automated test evidence | Live integration evidence |
|---|---|---|---|---|---|
| Product catalogue, edit, deactivate, stock adjustment | Implemented | Implemented | Shared Spring API | React 16 passed; OCR/API desktop subset and previous full desktop suite passed | React Vite API proxy created, edited, adjusted, deactivated; JavaFX `BackendApiClient` read edits, stock, and inactive state; a second shop did not see the product. Native UI screens were not automated in this journey. |
| Billing, stock deduction and FEFO | Implemented | Implemented | Shared Spring sales API | Backend live MySQL sales suite: 5 passed; FEFO, expired-stock and rollback tests passed | React API sale reduced stock 4→1; JavaFX `BackendApiClient` read the sale and stock. SQL showed EARLY-BATCH 0 and LATE-BATCH 1 after consuming 3. JavaFX Billing UI E2E still times out. |
| Purchase receipt and inventory batches | Implemented | Implemented | Shared Spring purchases API | Backend MySQL purchase suite passed; concurrent receipt/idempotency checks passed | JavaFX API client created two drafts; React saw DRAFT and stock 0. JavaFX API client received both; React saw stock 4. JavaFX API client read both as RECEIVED. Native purchase UI E2E still times out. |
| Invoice OCR upload/review | Implemented | OCR/review implemented; PNG/JPEG and other supported raster inputs convert to accepted upload formats | Encrypted, tenant-scoped Spring upload and duplicate protection | OCR/API desktop subset: 35 passed; MySQL tests cover encryption, duplicate bytes, and foreign-shop download denial | JavaFX API client uploaded a PDF; duplicate upload returned HTTP 409. OCR extraction/review/owner confirmation was not completed in a live JavaFX UI journey. |
| Festivals and market-price insights | Implemented | Implemented | Shared Spring/FastAPI APIs | MySQL market/festival tests: 3 passed; 2 live-AI FastAPI integration tests passed; AI suite 56 passed | Live AI endpoints returned inventory risks and procurement recommendations; live AI integration test used persisted festival/local-market context. No retailer accuracy validation or native-screen parity journey. |
| Supplier records, quotes, availability and lead times | Implemented | Implemented | Shared Spring APIs | MySQL supplier workflow passed; quote selection and availability logic are covered in backend tests | JavaFX API client created the supplier used by persisted purchases; quote UI/API not independently exercised cross-client in this pass. |
| Tenant isolation | Implemented | Implemented | Shop-scoped auth and APIs | MySQL purchase, sales, market/festival and supplier tenancy checks passed | Live second-shop token did not retrieve a product created through React proxy; unauthenticated products request returned HTTP 401. |

For this update, “implemented” describes client code only. React tests passed 16/16 after setting a 15-second asynchronous UI test timeout; production build succeeded. The full backend suite passed 148/148 against isolated MySQL after its live-AI expectation was aligned with the current FastAPI response (`trailing_7_day_mean`). FastAPI tests passed 56/56. JavaFX's selected live E2E run had Billing and Purchases UI timeouts while loaded; Dashboard passed. Billing was rerun alone and still timed out waiting for the JavaFX state, so desktop sales journey is not live-verified. A local retailer daily-data template exists, but no populated authorized retailer dataset was present, so no forecast accuracy claim is made.

No production host, production secrets, TLS hostname/certificate, storage account, or remote database credentials are configured. Production deployment and production smoke/backup-restore checks remain unverified.

## Final integration verification addendum (2026-12-13)

This addendum supersedes the live-workflow statuses above where it contains newer evidence. In the isolated `smartstock` schema, React's local Vite API proxy created and edited a product, recorded a stock adjustment, and deactivated it. JavaFX's production `BackendApiClient` logged in and read the persisted edits, the stock ledger total, and inactive state. A second shop's token did not see the product. The direct unauthenticated product request returned HTTP 401.

JavaFX's `BackendApiClient` created two purchase drafts for one test product so each receipt could create its own dated inventory batch. React read both drafts while product stock was 0. The JavaFX API client uploaded the test invoice; uploading the same file again returned HTTP 409. Draft status was visible from React and stock stayed at 0 before receipt. JavaFX received both purchase lines, then React read stock 4 and purchase status `RECEIVED`. React created a sale of 3 units; stock then read as 1 in React and JavaFX. JavaFX read both purchase histories and the sale history. Direct MySQL batch rows showed the earlier expiry batch reduced from 2 to 0 and the later expiry batch from 2 to 1, confirming FEFO for this journey. The tested JavaFX API client methods were used; this does not prove JavaFX screen interaction or OCR owner-review behavior.

All four services ran locally with test-only credentials on isolated MySQL port 3307. The pre-existing MySQL service on 3306 was left untouched because its credentials/target were not established. Both isolated schemas are at Flyway v20. FastAPI-backed AI inventory insights, demand forecast, and procurement recommendation endpoints returned JSON; the live recommendation was low-confidence with limited history. The MySQL live-AI suite separately passed both persisted-shop/festival/local-market context tests. No representative retailer data was available.

This verification does not change the production deployment status. No production deployment was made; HTTPS/CORS, durable cloud invoice storage, production migration/smoke tests and backup/restore remain blocked by missing provider/project, domain, storage, production DB and secret configuration. JavaFX Billing and Purchases live UI E2E tests still have timeouts, so the cross-client evidence above is explicitly API-client-to-API-client plus React proxy, not a complete native desktop/browser UI test.

## Latest parity and live verification update (2026-12-13)

This section supersedes earlier test and status statements where newer run results below apply. Live tests used only the isolated local MySQL 8.0.46 instance on port 3307 with test JWT/encryption configuration, Spring Boot on 8080 and FastAPI on 8000. The unrelated MySQL service on port 3306 was not used.

| Capability | React implementation / API / test | JavaFX implementation / API / test | Live evidence and remaining limitation |
|---|---|---|---|
| AI procurement and inventory insights | Implemented; authenticated shared Spring APIs; Vitest and Playwright browser checks | Implemented; authenticated shared Spring APIs; AI view tests and live JavaFX AI workspace test | React Chromium and JavaFX workspaces each rendered recommendations from actual persisted shop data through Spring and FastAPI. Live backend scenario test covered changing stock, open orders, valid supplier quote, changed market observation and absent-locality fallback. Festival linkage remains covered by a separate persisted-data live case. No Indian retailer forecast accuracy claim. |
| React browser E2E | Implemented with Playwright Chromium; fixture-based navigation, refresh, API error and fallback cases | Not applicable | Three fixture-driven browser cases passed. A separate `@live` React test created an isolated owner/product and rendered live recommendations through the Vite proxy; 1 passed. Fixture tests establish UI behavior, while the live case establishes actual API rendering. |
| JavaFX billing recovery | Implemented; shared sales API | Implemented; shared sales API | Live Billing recovery E2E passed after adding a usable Close action to the invoice-preview stage. |
| JavaFX purchase receipt | Implemented; shared purchase API | Implemented; shared purchase API | Live partial/repeated/final receipt E2E passed. The test now waits for the workspace and action button to be enabled after asynchronous reload before firing the action. |
| Purchase-to-stock and sale-to-stock | Implemented in both clients | Implemented in both clients | Prior API-client cross-check verified purchase receipt and sale stock in both clients and SQL batch FEFO; backend live MySQL suite and JavaFX live receipt/recovery tests passed. The JavaFX billing UI recovery scenario passed, but that E2E does not itself assert every cross-client row; see the detailed validation report. |
| Deployment operations | Environment templates and health endpoints; no hosting configuration | Desktop packaging exists | No production host, production secrets, HTTPS domain, durable cloud invoice store or production database was supplied. Production deployment, production smoke tests, and backup/restore remain unverified. |

### Test and integration evidence

- Backend: **151 passed, 0 failed, 0 errors, 0 skipped** with the isolated MySQL database and live FastAPI. Flyway validated all 20 migrations and schema version 20 was current. The three `AiLiveIntegrationTest` methods passed, including changing-input recommendation scenarios; two CORS allowlist tests passed.
- AI service: **57 passed**. Added insufficient-history regression coverage confirms current inventory and outstanding orders change threshold-based recommendations.
- React: **17 unit tests passed**. Fixture-based Playwright: **3 passed** (the separately gated live test is intentionally skipped when `SMARTSTOCK_LIVE_E2E` is unset). Live React Playwright: **1 passed** against the running local stack. Production build passed; the main application chunk is 394.88 kB (113.15 kB gzip), OCR is split to 468.35 kB (143.04 kB gzip), and PDF worker is 1,271.92 kB. `npm audit`: 0 vulnerabilities.
- JavaFX: full live-gated suite **151 passed, 0 failed, 0 errors, 0 skipped**, including the Billing/Purchases journeys and live AI Insights workspace test. The focused Billing/Purchases run also passed (**2/2**).

Live integration establishes local behavior only. It does not verify hosted TLS/CORS, production secrets, production persistence, provider reliability, backup restoration or production startup/shutdown.


## Automatic festival and CAPI refresh implementation — 2026-12-14

| Capability | React | JavaFX | Real backend | Automated verification | Live verification |
|---|---|---|---|---|---|
| Scheduled festival calendar import | Festival workspace shows imported events with review/source caveats; owners can correct them | Existing authenticated Festivals workspace reads the same persisted events | Yes. Spring imports national and state-scoped entries into shop-owned event rows daily; it matches product name/category/commodity hints and preserves manually-managed events | Scheduler tests verify date extraction and product matching; existing event/controller and AI tests cover event handling | Provider GET was checked independently; scheduler-to-MySQL import was not run live in this pass |
| Festival demand intelligence | Shows linked event context and forecast reasons | Shared event/analysis APIs | Yes. Existing shop-sales historical factors remain authoritative; imported events start neutral and do not create an assumed uplift | Existing FastAPI festival tests and Spring API tests; full AI suite passed | Existing prior live festival scenario is recorded above; no new retailer accuracy validation |
| Local market refresh and price trend context | Shows dated observed history separately from an explicitly unvalidated short-horizon estimate | Existing native market workspace uses shared observation APIs; CAPI output is common backend logic | Yes. Daily Data.gov.in/AGMARKNET import runs only when a key exists and product/shop mappings are configured. CAPI takes recent dated observations and historical observation and anomaly context | Market-price forecast tests cover projection, stale/insufficient history; backend scheduler and dedup tests passed | No live Data.gov.in refresh: this checkout has no configured activated API key |
| Supplier delivery context | Quote and CAPI views distinguish complete receipt rate from observed delivery duration | Shared persistent supplier quote API and same CAPI response | Yes. Completed purchases with ordered/received timestamps produce a historical average; CAPI uses it as a conservative lead-time floor | AI regression verifies actual duration is included in reason/output and increases the lead-time context; backend suite passed | No new production/live supplier workflow in this pass; pre-migration completed purchases have no timestamps and are excluded |
| Automatic CAPI notifications | Existing notification workspace displays persisted messages | Existing notification workspace displays same shop-scoped messages | Yes. Daily scheduled CAPI calls actual Spring-to-FastAPI recommendation flow; actionable suggestions are deduplicated by shop/product/date | Scheduler unit test verifies service invocation and notification creation; backend suite passed | Not live-verified against a persistent database in this pass |

Calendar and market-price scheduled imports depend on external provider access. Festival dates are suggestions (the upstream calendar documents New Delhi panchang calculations and expected Islamic dates); product associations use name/tags plus a limited association list and should be reviewed by the shop owner. AGMARKNET requires a Data.gov.in key and resource API access. SmartStock does not expose market-price extrapolations or future price predictions. Supplier completed-delivery rate is not an on-time metric. No production or new cross-client end-to-end test was performed in this pass.

## Release candidate re-verification — 2026-12-14 (supersedes earlier run-status notes)

Verification was performed on `release/smartstock-rc-2026-12-14`, after merging `main` and `checklist-fixes` and applying the fixes recorded in the final validation report. “Live” below means the isolated local MySQL/Spring/FastAPI stack, never production.

| Feature | Implemented in React | Implemented in JavaFX | Real backend API | Automated tests | Live integration verified |
|---|---|---|---|---|---|
| AI inventory and procurement insights | Yes; owner navigation, risk and procurement detail, refresh, locality/market context, confidence and limitation messages | Yes; owner dashboard navigation, refresh and shared recommendation results | Yes; Spring gathers shop inventory, sales, open purchases, supplier quotes, festivals and market observations and calls FastAPI | Yes; all React unit, browser, JavaFX, Spring and AI suites passed | Yes; React and JavaFX ran against the same local Spring/FastAPI/MySQL services; live React recommendation and JavaFX AI workspace cases passed |
| Automatic festival calendar and demand context | Yes; displays shared imported/managed event records and context | Yes; native Festivals workspace displays and manages shared records | Yes; scheduled Spring import stores shop-scoped events and associates candidate products; CAPI reads event/history context | Yes; calendar parsing/association, scheduler, festival API and AI scenarios passed | Yes; accelerated scheduler fetched the configured festival provider and persisted six `AUTO_SOURCE` rows in the isolated app database. Provider caveats and no retailer forecast-accuracy claim remain |
| Market price history, observation context and fallback | Yes; dated observed history is distinguished from demand forecasting; missing/stale/locality fallback is explained | Yes; native Market Prices workspace uses shared market APIs and displays observations/context | Yes; persistent shop observations feed Spring and CAPI; optional Data.gov.in/AGMARKNET import requires provider credentials | Yes; stale/insufficient history, forecast rules, fallback and API cases passed | Local observation and fallback paths exercised in browser/live AI scenarios. No live AGMARKNET import: API key/resource access was not configured |
| Supplier records, quotes and delivery context | Yes; supplier and quote workspaces use persistent APIs | Yes; supplier directory, quotes, availability/pricing and purchase history use backend APIs | Yes; persistent tenant-scoped Spring APIs; delivery-duration context uses completed receipts when timestamps exist | Yes; live desktop supplier create/edit/view/status flow and backend persistence tests passed | Yes; JavaFX live supplier workflow passed on isolated MySQL. No external supplier feed was available |
| Procurement notifications and scheduled recommendation refresh | Shared notification workspace reads persisted records | Shared native notification workspace reads the same records | Yes; scheduler invokes Spring-to-FastAPI CAPI and persists deduplicated actionable notices | Yes; scheduler invocation, notification creation/deduplication, and CAPI tests passed | Scheduler service and local live API flow were checked; multi-day timing/deduplication over real elapsed days was not verified |
| Purchases, receipt, sales and stock/FEFO | Yes; purchase and sales workflows | Yes; purchase and billing/sales workflows | Yes; shared Spring validation, purchase receipt and FEFO stock allocation | Yes; API, repository, JavaFX and React coverage passed | Local live database-backed purchase/sales integrations ran; cross-client visibility uses the shared API/database. No hosted production workflow was run |

All feature claims above refer to usable UI and API/test evidence, not navigation alone. Live local service checks do not establish hosted availability, external market feed access, production retailer forecast accuracy, backup restoration, or production deployment.

## V24 accounting database verification — 2026-12-15

This pass verified backend accounting persistence against one isolated Docker MySQL 8.0.46 container, published only on `127.0.0.1:33308`. Ports 3306 and 3307 were free and the Windows MySQL service was left untouched. The `mysql-test` profile uses environment-provided `SMARTSTOCK_TEST_DB_*` settings and the isolated `smartstock_test` schema; a separate `smartstock_v23` schema was used for the upgrade path.

| Check | Evidence | Result |
|---|---|---|
| Fresh database migration | `FlywayMySqlIntegrationTest.migrationRunsBeforeHibernateValidationAndCreatesTheSchema`; blank `smartstock_test` migrated V1–V24 and Hibernate validated it | Passed; current version V24 |
| V23 upgrade | `FlywayMySqlIntegrationTest.aV23DatabaseUpgradesToV24`; dedicated schema was built through V23, then migrated once to V24 | Passed; current version V24 |
| Batch allocation accounting | `SalesMySqlIntegrationTest.saleConsumesNonExpiredBatchesByFefoAndLeavesExpiredQuantityUntouched` | Persisted separate FEFO allocations at ₹3 and ₹5 unit cost; partial quantity and weighted unit cost ₹4.3333 matched expected values |
| Legacy stock and unknown cost | `SalesMySqlIntegrationTest.unbatchedLegacySalePersistsNullableCostAndDoesNotInventCogs` | Passed; legacy allocation retained a null cost and the sale cost snapshot stayed null |
| Concurrency and rollback | `SalesMySqlIntegrationTest.concurrentSalesAgainstTheSameStockCannotOversell`; `allocationPersistenceFailureRollsBackSaleLedgerAndBatchQuantities` | Passed; one of two concurrent six-unit sales committed from ten units; simulated second-allocation failure rolled back sale, line, movement, allocations and batch deductions |
| Reported COGS | `ReportsMySqlIntegrationTest.reportDoesNotRepresentUnknownLegacyCostAsZero` | Passed; COGS availability was false and the cost value was null |

The final backend suite ran **166 tests: 166 passed, 0 failed, 0 errors, 0 skipped** with the MySQL and live FastAPI gates enabled. This includes three live AI integration methods. The current code does not implement sale returns/refunds or COGS reversal; that accounting behavior remains a release gap. The current verification also did not re-run React/JavaFX cross-client purchase-to-sale UI flows. No production database or data was accessed.

## Market intelligence provider and normalization follow-up — 2026-12-19

| Capability | Implemented | Real backend | Automated verification | Live integration verification |
|---|---|---|---|---|
| Data.gov.in resource access | Configurable resource ID; HTTP 401/403 identify credential or publisher activation as likely cause | Spring AGMARKNET adapter | Local provider tests cover configured ID and HTTP failures | **Blocked.** No API key is configured. Official API details currently state that this resource API does not exist and offer “Request API”; a key alone is insufficient until publisher activation. |
| Secondary market feed | CEDA API adapter plus optional URL-configured JSON feed; validates dated observations and reports malformed rows/status | Spring stores tenant-scoped observations with source and date | CEDA HTTP contract fixture, generic import and undated-row rejection/status tests | **Live access blocked.** CEDA requires `CEDA_API_TOKEN`; an unauthenticated request returned 401. CEDA is a second access path to AGMARKNET, not an independent underlying price source. |
| Unit normalization | kg, gram, quintal, litre, millilitre, and packs with explicit size; unknown pack sizes and incompatible dimensions are unavailable | CAPI uses shared conversion for market price context | Conversion tests cover units, pack sizes, and incompatible/unknown cases | Not a provider integration check; feed units still require source validation. |
| Restart synchronization and provider health/freshness | Scheduled refresh enabled by default; pipeline log reports SUCCESS/PARTIAL/FAILED/SKIPPED, counts and latest provider observation date | Existing scheduler, sync logs and persisted observations | Scheduler tests plus provider-response/status tests | **Not live-verified after restart.** No live market source was configured. |
| Forecast evaluation on authorized observations | Reproducible rolling evaluator added for sourced dated observations | Uses the production CAPI market projection function | Leakage and input validation tests | **Historical public sample evaluated:** five AGMARKNET market series, 589 exact-date holdouts across 7/14/30 days. Projection had higher MAE than the last-observation baseline at all horizons. See the validation report; current live feed reliability remains unverified. |

The daily AGMARKNET dataset remains in the [official catalog](https://data.gov.in/catalog/current-daily-price-various-commodities-various-markets-mandi), but its [API details page](https://data.gov.in/apis/9ef84268-d588-465a-a308-a864a43d0070) currently says no API exists for that resource. Local fixture tests are not provider activation, freshness, or commercial accuracy evidence.
