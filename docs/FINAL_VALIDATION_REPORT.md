# Final validation report

## Future market-price prediction removal (2026-12-20)

The future market-price prediction path has been removed from the AI service and backend. Market observations remain available for current-price context, historical change, freshness, and observed anomaly detection. The prediction entity, repository, response fields, linear-regression/momentum calculation, prediction backtesting script/tests, and persistence/validation flow are deleted. Migration V29 drops the legacy `market_price_predictions` table from upgraded databases.

## Security and resilience milestone setup (2026-12-20)

OWASP Dependency-Check is now a required backend CI job (HTML/JSON report, CVSS 7 threshold); the scan result remains pending the first successful CI execution and should use the repository `NVD_API_KEY` secret. Added regression tests cover scheduler callback success after a transient AI failure and AGMARKNET fixture recovery after HTTP 503. These remain limited, simulated coverage. The previously completed fixture-based backend restart and market-provider recovery are retained as completed limited coverage and do not establish broad outage or deployed-service recovery.

Focused validation: `mvn --batch-mode '-Dtest=ProcurementRecommendationSchedulerTest,MarketPriceServiceTest' test` passed **4 tests, 0 failures**. `git diff --check` passed. A local OWASP Dependency-Check 13.1.0 run fetched the NVD record set but did not finish report generation in this pass; no scan result is claimed.

The follow-up resilience coverage adds AI client recovery after a 503, interrupted-request handling with interruption preservation, a fresh scheduler-instance recovery test, an opt-in Testcontainers MySQL stop/restart test, and an opt-in concurrent return idempotency test. The affected unit suites show **12 tests, 0 failures** (8 AI client, 2 scheduler, 2 market provider). The container and MySQL integration tests require Docker or the dedicated isolated MySQL configuration and were not run in this workspace.

Still pending are comprehensive cross-shop route coverage, database/backend/AI failure and recovery, interrupted-request and duplicate-submission concurrency scenarios, transaction idempotency across deployment retries, scheduler recovery across process restart, and live-provider outage handling. CEDA credential rotation/configuration, production secret-management/rotation verification, and recovery against deployed services require external access and are not completed here. See [`SECURITY_RESILIENCE_MILESTONE.md`](SECURITY_RESILIENCE_MILESTONE.md). V24 and the previously passing MySQL 8.0.46 procurement validation are not part of this work.

## Returns and refunds validation update (2026-12-15)

The current checkout already contained V27 plus shop-scoped return/refund APIs and transactional service logic. This pass added V28 composite tenant foreign keys for owner, batch, and original sale-cost allocation references, along with amount and disposition quantity checks. The Flyway schema assertion now expects V28 and checks the return/refund tables and tenant constraints. A separate opt-in MySQL test migrates a disposable schema from V24 through current, seeds a sale-cost allocation, and checks that allocation history survives the upgrade and that a cross-tenant owner reference is rejected. The MySQL integration suite also now includes a settlement failure rollback case.

Validation on this checkout: full backend suite **178 run, 0 failed, 25 skipped**; focused return service, controller, and repository tests passed. MySQL fresh-schema, V24 upgrade, concurrency, and rollback cases were skipped because `SMARTSTOCK_MYSQL_INTEGRATION` and the dedicated migration-test connection settings are not configured. Therefore migration SQL and DB-enforced behavior have test coverage defined, but were not executed against MySQL in this pass. No payment processor is connected; `SETTLED` records the shop's refund confirmation and payment reference.

## 2026-12-15 implementation pass

This pass started from a clean `main` checkout at `53ec68fa14add0278d74927ccf029b70dcbc989c`; this differs from the older requested baseline `f785a6c5…`. Existing edits were preserved. No commit, merge, push, deployment, or production database migration was performed.

Changes cover market provider provenance/normalization and operator status, safer external-feed record validation and bounded AGMARKNET paging/retries, a rolling-origin market forecast evaluator, festival date provenance and owner overrides, and lot-level receipt costing plus exact sale COGS allocations. Both invoice OCR clients now report review warnings and reject documents beyond five pages/frames rather than silently dropping pages. React exposes the market provider status endpoint and explicitly labels Open Food Facts as metadata-only.

Validation on this checkout: AI service full suite **72 passed**; React Vitest **18 passed** and production build passed; JavaFX OCR service tests **5 passed**; focused backend tests **22 passed**; full backend suite **166 run, 0 failed, 22 skipped**. The repository finder test now skips explicitly `@Query`-annotated methods because they are validated by their declared query rather than a derived method name. The 22 backend skips include opt-in MySQL and live-AI integration tests; fresh-schema/upgrade MySQL tests were not run without isolated database configuration. Live provider tests and multi-day scheduling recovery remain blocked by external credentials/resource activation and observation access. No local retailer outcomes were available for an accuracy claim.

The worktree remains uncommitted. The legacy release results later in this report describe their earlier checkout and must not be interpreted as evidence for these changes.

## Lot cost and COGS implementation update (2026-12-15)

Purchase receipts now preserve per-unit lot cost after line discounts and a proportional allocation of shared purchase charges by net line value. Purchase tax is excluded from inventory cost. Receipts create lots even when expiry is unknown; dated lots are consumed before undated lots, while expired lots remain unsellable. Sale-item cost allocations persist exact quantities, lot references and unit costs. COGS reporting uses the line's exact total cost snapshot rather than multiplying a rounded weighted-average unit cost. Existing lots with unknown cost and legacy unbatched stock use the catalogue purchase cost at sale time, tagged as legacy. Migrations V23 and V24 add these fields and allocation records without rewriting costs from unavailable historical lot data.

No live retailer/accounting data was used. See the current implementation-pass status above for test results and the remaining migration verification limits.

**Date:** 2026-12-13  
**Scope:** Release preparation; no major feature work.

## AI Insights first load

A clean JavaFX owner session was started against the local Spring Boot service, isolated MySQL database, and FastAPI service. The initial AI Insights load succeeded and rendered inventory risk, demand forecast, and procurement recommendations. The test shop had one recorded sale, so the forecast correctly reported low confidence and insufficient history.

The original failure was intermittent and did not recur during this fresh-session run. Code inspection found that `AiInsightsView` treated status, inventory, and product-list requests as one all-or-nothing operation. A failure in any one request replaced every AI section with an unavailable message, including sections whose requests had succeeded. The view now handles these requests independently, so a failing section no longer hides successful results. JavaFX `AiInsightsViewTest` passes.

## Grocery retail forecasting backtest

### Adaptive selector rerun (2026-12-13)

After adding leakage-safe rolling-origin model selection, the same seeded 300-series sample was rerun with stockout-constrained days excluded from fitting, internal validation, and scored targets. The selector compared trailing-7-day mean, weekly seasonal naive, and linear trend using only historical rolling 7-day folds; the official/final holdout was untouched until scoring. It retains the trailing mean unless an advanced model improves validation WAPE by at least 5% and 0.01 absolute without worse absolute bias. It selected the trailing mean for 224/300, 260/300, and 279/300 series at 7-, 14-, and 30-day horizons, respectively.

| Horizon | Adaptive MAE | Baseline MAE | Adaptive RMSE | Baseline RMSE | Adaptive mean WAPE | Baseline mean WAPE |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 7 days | 0.4038 | 0.4033 | 0.4908 | 0.4887 | 0.5940 | 0.6301 |
| 14 days | 0.4210 | 0.4262 | 0.5184 | 0.5162 | 0.6488 | 0.6758 |
| 30 days | 0.4503 | 0.4779 | 0.5578 | 0.5828 | 0.5820 | 0.5982 |

The adaptive selector improves aggregate mean WAPE at all three horizons in this sample, but the result is mixed: MAE is slightly worse at 7 days and RMSE is slightly worse at 14 days. Average WAPE improvements do not guarantee gains for each product; the adaptive model wins on roughly 38–53% of per-series comparisons across horizon/cohort segments. Only 43 complete evaluation windows had no out-of-stock hours. On those windows, mean WAPE was 0.6514 vs 0.6535 (7d), 0.6842 vs 0.6863 (14d), and 0.7590 vs 0.7590 (30d). The small uncensored subset is not strong evidence of broad improvement. Internal per-product WAPE and signed bias are used for selection and returned for procurement context; benchmark aggregate scores are not substitutes for shop-specific calibration.

This rerun supersedes the earlier linear-trend-only comparison below for the current adaptive production path. Historical figures are retained as prior verification evidence.

The Python forecasting function used by the Java backend was run against [FreshRetailNet-50K](https://huggingface.co/datasets/Dingdong-Inc/FreshRetailNet-50K), an openly released fresh-grocery dataset with 50,000 store-product 90-day series across 898 stores and 18 cities, 865 perishable products, daily sales, and stockout-hour annotations. Sales amounts are globally normalized. It is a stronger grocery-domain match than general online retail, but it is not an Indian kirana or independently owned neighborhood shop. The dataset is available under CC BY 4.0. The benchmark used publisher revision `08c1fab7f9257bc73679d415d65d644165d351d4`; downloaded train and evaluation SHA-256 values were `6706832db892bbae4969c19d87e07975d2543d2ba7d7d4756360654785de5a3d` and `1b118840664280c6b88bffc84c80ee1f54c05d911e354b7599e5da10995e960e`.

The reproducible runner is [`ai-service/scripts/validate_forecast_fresh_retailnet.py`](../ai-service/scripts/validate_forecast_fresh_retailnet.py). With seed 42, it selected 300 store-product series, stratified by coefficient of variation calculated on the first 60 days only. It called the production `demand_forecast` function and compared it with a trailing 7-day mean. The official 7-day evaluation split was used for the 7-day horizon; 14- and 30-day tests used the final 14 or 30 days of the 90-day training sequences, with only the preceding prefix passed to either forecast. Test-window sales were never used for training or sample selection. Stable, moderate, and volatile groups were assigned using training-only CV (<0.5, 0.5–1.0, and ≥1.0). Weekly seasonality was flagged from training-only lag-7 correlation.

Overall per-series mean metrics (WAPE is calculated per series before averaging):

| Horizon | Forecast | MAE | RMSE | Mean WAPE |
| ---: | --- | ---: | ---: | ---: |
| 7 days | Linear trend | 0.5110 | 0.6041 | 0.6610 |
| 7 days | Trailing 7-day mean | 0.4661 | 0.5673 | 0.5415 |
| 14 days | Linear trend | 0.4862 | 0.5967 | 0.5671 |
| 14 days | Trailing 7-day mean | 0.4586 | 0.5733 | 0.5383 |
| 30 days | Linear trend | 0.5197 | 0.6359 | 0.6484 |
| 30 days | Trailing 7-day mean | 0.4682 | 0.5881 | 0.5322 |

Mean WAPE by training-only demand behavior:

| Horizon | Cohort | Linear trend | Trailing 7-day mean |
| ---: | --- | ---: | ---: |
| 7 days | Stable | 0.3866 | 0.3874 |
| 7 days | Moderate | 0.5883 | 0.4971 |
| 7 days | Volatile | 1.2846 | 0.9000 |
| 14 days | Stable | 0.3730 | 0.3575 |
| 14 days | Moderate | 0.5380 | 0.4801 |
| 14 days | Volatile | 0.8951 | 0.8955 |
| 30 days | Stable | 0.4017 | 0.3676 |
| 30 days | Moderate | 0.6018 | 0.4983 |
| 30 days | Volatile | 0.9643 | 0.7458 |

For the weekly-seasonal subset (selected by training-only lag-7 correlation ≥0.3), mean WAPE was 0.6395 vs 0.4365 at 7 days, 0.5996 vs 0.4814 at 14 days, and 0.6579 vs 0.5384 at 30 days (trend vs baseline).

The current trend model has worse overall MAE, RMSE, and WAPE than the trailing-mean baseline at every horizon. It underperforms on moderate-demand and weekly-seasonal products. Volatile-product results are mixed at 14 days and notably worse at 7 and 30 days. Across cohorts, the trend forecast has lower WAPE on only 28–49% of individual series-horizon pairs. This is evidence that the current method does not reliably improve on a simple baseline in grocery data.

Stockout censoring limits interpretation: 6,179 of 15,300 target days (40.4%) in this deterministic sample had at least one out-of-stock hour. Scores are against observed sales, which may understate unconstrained demand on those dates. Only 39 of the 900 sampled series-horizon windows had no stockout hours for the full test window, too few for a robust uncensored-demand conclusion; within those 39 windows the trend model still had mixed WAPE results across horizons. Forecast amounts are normalized and are not directly interpretable product units. Procurement recommendations were not separately scored because the dataset lacks shop inventory, supplier quotes, budget, and purchasing outcomes.

Reproduce with the train and evaluation Parquet files in a local folder:

```powershell
cd ai-service
uv run --with pyarrow --with-requirements requirements.txt python -m scripts.validate_forecast_fresh_retailnet --data-dir C:\path\to\freshretailnet50k --sample-series 300
```

This is multi-store grocery-chain evidence, not local small-shop validation. A purported [Lucknow kirana practice dataset](https://www.kojohhi.com/projects/kirana-store-sales-free) was excluded because its publisher explicitly states the transactions are synthetic. A real Indian neighborhood retailer backtest still requires anonymized daily product sales and stock availability from local shops. The earlier UCI online-retail proxy below is not used for the grocery conclusions above.

## Earlier non-grocery proxy backtest

The service's linear time-trend forecast was compared with a trailing 7-day mean using the [UCI Online Retail dataset](https://archive.ics.uci.edu/dataset/352/online%2Bretail), a public UK online retailer transaction history. The evaluation used positive quantities, the top 10 SKUs selected from data available at each of three chronological cutoffs (2011-06-01, 2011-08-02, 2011-10-03), calendar-filled training history ending at each cutoff, and 7-, 14-, and 30-day holdouts. Each forecast used only its training prefix. There were 30 SKU series per cutoff and 90 SKU-origin-horizon evaluations per model (180 paired model/baseline metric rows). Metrics below are averages across SKU series; WAPE is computed per series before averaging.

| Horizon | Model | MAE | RMSE | Mean WAPE | Median WAPE |
| ---: | --- | ---: | ---: | ---: | ---: |
| 7 days | Linear trend | 123.704 | 192.746 | 1.411 | 1.000 |
| 7 days | Trailing 7-day mean | 129.955 | 206.774 | 1.274 | 0.934 |
| 14 days | Linear trend | 115.099 | 198.711 | 1.210 | 1.000 |
| 14 days | Trailing 7-day mean | 124.132 | 217.910 | 1.421 | 0.955 |
| 30 days | Linear trend | 109.170 | 211.903 | 1.262 | 1.005 |
| 30 days | Trailing 7-day mean | 115.531 | 227.134 | 1.408 | 0.952 |

The trend model has lower average MAE and RMSE at all horizons; mean WAPE is worse at 7 days and better at 14 and 30 days. Median WAPE is worse at all three horizons, indicating the average gains are not consistent across products. Errors are large and the sample is small. This dataset covers a UK online gift retailer, not a representative neighborhood grocery shop, and it does not validate festival demand or local seasonality. Treat these results as a leakage-aware proxy check, not production accuracy evidence. Representative local retail histories are still required before making an accuracy claim.

## Market and supplier failure handling

- Supplier quote service and AI procurement unit tests pass. A regression test now verifies expired quotes are marked stale. Procurement integration filters expired, inactive, or unavailable supplier quotes before constructing AI context; AI tests cover quote selection and availability caps.
- Market-price locality fallback and stale-price exclusion are covered in `AiIntegrationServiceTest`. Manual market-price persistence and shop scoping are covered by the MySQL market/festival integration test.
- The AGMARKNET sync path returns an explicit temporary-unavailable error on provider request failures and retains manual-entry/CSV paths. A live provider outage was not induced during this run because no external API credential was configured. Provider behavior is verified from code, not from a live outage test.

## Cross-client and release checks

- JavaFX live workflow: signed in with an isolated verification owner, loaded persisted inventory, and viewed AI inventory, forecast, and procurement sections against the live backend and AI service.
- Backend focused tests: supplier quote and AI integration test classes pass. AI service full suite: **56 passed** in the current local-validation milestone. JavaFX AI Insights tests: passed. The earlier complete backend run passed **145 tests**; the complete suite was not rerun for this report.
- React production build: `npm run build` passed. Vite reports a large JavaScript chunk (835.90 kB) and PDF worker (1,271.92 kB); code splitting is a release optimization item.
- Fresh isolated MySQL migration verification for Flyway V1–V20 passed in the prior verification run. A new deployment was not performed in this validation pass.
- A complete React owner workflow, full owner journey across both clients, production deployment, and live external-provider outage test remain outstanding. No representative local grocery sales history was available.

## Release assessment

Builds and targeted cross-service checks are healthy. The AI Insights all-or-nothing rendering defect is addressed. The adaptive-selector FreshRetailNet rerun improves aggregate WAPE over the trailing-mean baseline, but per-product results are mixed and only a small subset of test windows is fully uncensored. It does not establish local small-retailer accuracy or procurement decision quality. Local retailer histories and purchasing outcomes, live provider failure behavior, a complete React and JavaFX owner journey, and production deployment remain release gates. The system is not production-verified.

## Local retailer evidence and procurement decisions

No anonymized local Indian retailer sales and availability records are present in this checkout, so no local retailer accuracy or purchasing-outcome claim can be made. A repeatable CSV backtest was added at [validate_local_retail.py](../ai-service/scripts/validate_local_retail.py); its data contract, chronological split, privacy handling and procurement-review fields are documented in [LOCAL_RETAIL_VALIDATION.md](LOCAL_RETAIL_VALIDATION.md). It uses the production adaptive selector on the pre-test history and scores it against the trailing-7-day baseline on a final untouched horizon, excluding stockout-constrained days. Real purchasing decision quality still requires shop-authorized decision snapshots and eventual outcomes.

## Operational resilience and suite verification (2026-12-13)

Market-data and geocoding HTTP clients now use a 3-second connect timeout and 5-second response timeout. AGMARKNET's base URL is configurable for controlled test environments. A local provider-503 test confirms that synchronization returns the manual-entry/CSV fallback and writes no records. Existing AI client tests exercise HTTP errors and connection refusal; AI POST debug logs omit request bodies.

- Backend: **148 tests**, 0 failures, 0 errors; 21 opt-in tests skipped, including MySQL and live-AI integration suites.
- AI service: **56 passed**.
- React: **12 passed**; production Vite build succeeded with the existing large-chunk warning.
- JavaFX desktop: **142 tests**, 0 failures, 0 errors; 7 skipped.

This is automated verification, not a complete live owner workflow. The repository contains no deployment manifest or configured production target. The local backend, frontend, and AI service ports were not listening, so live React-to-Spring-to-AI and JavaFX-to-backend journeys were not rerun. MySQL accepted a local TCP connection, but the dedicated test database credentials and opt-in integration flag were absent; no integration test was pointed at the application database. Production deployment and operational checks therefore remain pending.

## Web product and sales parity work (2026-12-13)

The audit baseline was branch `feature/billing-api-integration`, commit `281c519`, clean working tree. The initial React app exposed product reads to other screens but lacked a catalogue workspace and sales/billing route. The shared Spring APIs and JavaFX product/billing flows already existed.

React now has a product workspace for shop-scoped search, creation with opening stock, full product edits, deactivation, and audited stock adjustments. Product price edits are explicit; saving a purchase cost does not change the selling price implicitly. React now also has a sales workspace using the shared sales endpoint for product selection, bill percentage discount, tax rate, payment method, sale history, completed bill details, and refreshed shared catalogue stock. The backend remains authoritative for validation, persistence, stock deduction and FEFO allocation. This does not add payment tender settlement fields that the existing API does not store.

Automated coverage verifies the product create/edit/adjustment requests and the web sale request, discount/tax amounts, sale history response, and post-sale catalogue refresh. Frontend production build succeeds; Vite continues to report the existing large-chunk warning (PDF worker ~1.27 MB, main JS ~853 KB).

The product and sales screens were not manually launched in a browser and no live sale was completed. The full React suite rerun completed with **14 passed, 0 failed, 0 skipped** across 8 files. The MySQL integration suite remains opt-in and skipped because the isolated test-schema credentials and enable flag are not configured. Cross-client persistence, FEFO batch allocation, invoice workflows, CAPI live payload inspection and production deployment remain unverified.

## Desktop/web parity continuation (2026-12-13)

This pass continued from the current `feature/billing-api-integration` checkout and preserved its working tree. JavaFX product editing, deactivation, audited stock adjustment, and billing were confirmed to use the existing backend workflows; no duplicate desktop implementation was added. JavaFX now has native Festival and Market Prices workspaces for event CRUD/product linkage and demand analysis, locality settings, commodity mappings, market-price entry/history, and market locations. Supplier Quotes now reads and writes persistent quote records through the backend API, alongside the existing backend-backed supplier records/availability/pricing workspace. React now exposes AI inventory insights and procurement recommendations from the actual AI endpoints, with shop inventory, product, festival, and market context plus confidence, supplier, reasons, and model limitations.

Automated verification for this continuation: React **16 passed, 0 failed, 0 skipped** (9 files); JavaFX **144 run, 0 failures, 0 errors, 7 skipped**; backend **148 run, 0 failures, 0 errors, 21 skipped**; AI **56 passed**. React production build succeeded. `git diff --check` passed. The first parallel run caused timeouts in JavaFX and React UI tests under resource contention; both were rerun separately and passed. Vite reports large chunks (PDF worker ~1.27 MB and main JS ~864 KB).

JavaFX purchase invoice OCR is still a gap: JavaFX has no native OCR/review flow or invoice attachment upload control in this pass. The existing backend encrypted, tenant-scoped invoice upload/download workflow and React OCR workflow remain available. JavaFX OCR requires a supported desktop OCR/PDF extraction runtime and owner review UI before claiming parity. New JavaFX festival/market and supplier quote endpoints are unit/contract tested, but no live integration journey was run. The MySQL test credentials/enable flag and live service configuration are unavailable for this run; skipped integration tests are not live verification. No deployment was performed.

The feature-parity matrix records implementation, API connectivity, automated evidence, and live-verification status per feature. Production readiness is not established until JavaFX invoice OCR, real integration runs, complete cross-client owner workflows, and deployment/operational checks are completed.

## JavaFX purchase invoice OCR and readiness gate (2026-12-13)

JavaFX Purchases now has a local OCR review path for PDFs and raster images. Tess4J/Tesseract processes English text (up to five PDF pages or image frames); ImageIO plug-ins cover PNG/JPEG, BMP, GIF, TIFF, WebP, PSD, PNM and TGA. The file selector also allows other files decodable by the configured ImageIO readers. Raster images beyond the backend's supported PDF/JPEG/PNG upload formats are packaged as PDF before sending. File-size and pixel bounds are enforced. OCR table parsing is intentionally conservative; supplier and product are preselected only on exact normalized-name/SKU matches. Owners must verify/edit fields and confirm. Duplicate supplier/invoice identities and duplicate file contents are rejected by existing backend checks. Purchase creation creates a draft; stock changes only after the existing explicit receiving action.

Targeted desktop verification passed: **35 tests, 0 failures, 0 errors, 0 skipped** across `InvoiceOcrServiceTest` (including an actual OCR extraction from a generated invoice image and image-format conversion), `InvoiceOcrReviewViewTest`, `BackendApiClientTest` (authenticated multipart upload), and `PurchasesViewTest`. The new OCR path was not run against a live backend/MySQL instance.

Live cross-client verification is blocked in this environment. MySQL accepts TCP connections on port 3306, but `SMARTSTOCK_MYSQL_INTEGRATION`, `SMARTSTOCK_TEST_DB_URL`, `SMARTSTOCK_TEST_DB_USERNAME`, and `SMARTSTOCK_TEST_DB_PASSWORD` are unset. `SMARTSTOCK_JWT_SECRET` and `SMARTSTOCK_INVOICE_ENCRYPTION_KEY` are also unset. Local application ports 5173 (React), 8080 (Spring Boot), and 8000 (FastAPI) are not listening. Therefore React-to-JavaFX product visibility, purchase receipt stock changes, sale FEFO allocation, festival/market recommendations, supplier history, and tenant isolation were not live-verified.

Production deployment was not possible: this checkout has no configured hosting target, deployment credentials, production secrets, HTTPS hostname/certificate, production CORS allowlist, or persistent invoice storage target. No production-like MySQL target was available for migrations. Startup/shutdown, backup/restore, and smoke tests were not run. Deploying the four services and claiming production readiness require those environment-specific inputs and an authorized target.

The complete JavaFX suite was also rerun after OCR integration: **150 tests run, 0 failures, 0 errors, 7 skipped**. The skipped desktop tests are opt-in live workflows; the targeted OCR tests above ran locally without backend or database access.

## Isolated integration and deployment readiness pass (2026-12-13)

An isolated MySQL 8.0.46 instance was started at `127.0.0.1:3307` with a dedicated data directory under the ignored local `work/` tree. The existing MySQL service on port 3306 and its data were left untouched. Separate `smartstock` and `smartstock_test` schemas and application/test users were created, and both schemas validated/applied Flyway migrations V1–V20. Random local JWT and invoice-encryption secrets were used for the run and stored only in the ignored local environment file. They are not production secrets and are not deployment configuration.

Spring Boot, FastAPI, and React/Vite were started together. Spring health, FastAPI `/health`, and React HTTP 200 were observed. The complete backend suite then passed **148 tests, 0 failures, 0 errors, 0 skipped** with `SMARTSTOCK_MYSQL_INTEGRATION=true` and `SMARTSTOCK_AI_LIVE_INTEGRATION=true`, pointed at the isolated MySQL and running FastAPI. This included live MySQL migration, product, purchase, invoice document, supplier, market/festival, sales/FEFO, tenant-scoped, and live AI cases. A stale AI model-name assertion in `AiLiveIntegrationTest` was updated to the actual current contract value `trailing_7_day_mean`; assertion strength was unchanged. The full AI suite passed **56/56**. React passed **16/16** and the production Vite build succeeded (existing large-chunk warning: PDF worker ~1.27 MB, app JS ~864 KB). The Vitest per-test timeout is now 15 seconds because valid UI workflows exceeded the 5-second default on this machine; checks/assertions were not changed.

Selected JavaFX live E2E tests were run against the same local backend/MySQL: Dashboard passed, while Billing and Purchases timed out waiting for expected JavaFX UI state. Billing was rerun alone and reproduced a JavaFX state timeout. These failures mean a successful desktop owner sale/purchase journey is not demonstrated. The historical JavaFX suite result remains **150 run, 0 failures, 7 skipped** (opt-in integration workflows); this does not override the new live E2E failures. Database-backed backend tests verify FEFO, purchase/stock and tenant behavior, but do not constitute React-created-to-JavaFX-read proof. Cross-client OCR upload/confirmation was not run live.

The services were stopped after checks; the isolated MySQL test instance was stopped without deleting its data directory. No production startup/shutdown, backup/restore, or production smoke test was performed. No `mysqldump`/restore tool was available on PATH, and no configured hosting account, production database, production secrets manager, TLS domain/certificate, allowed browser origin, or persistent invoice storage target was provided. Production CORS and HTTPS cannot be set safely without the production origin/hosting design. No deployment was made. No populated, authorized representative Indian retailer dataset was available; forecast accuracy on Indian shop data remains unverified despite the checked-in template and the automated/FreshRetailNet benchmark coverage.

### Files changed in this readiness pass

- `backend/src/test/java/com/smartstock/ai/AiLiveIntegrationTest.java` — current AI response contract expectation.
- `frontend/vitest.config.ts` — test timeout for multi-step async UI coverage.
- `docs/FEATURE_PARITY_MATRIX.md` — per-client/API/test/live verification evidence and remaining boundaries.
- `docs/FINAL_VALIDATION_REPORT.md` — local service, migration, test, operational and deployment results.

### Remaining release blockers

1. Fix the reproducible JavaFX Billing live-E2E UI timeout and rerun Billing/Purchases against a live isolated instance; complete browser/desktop cross-client creation and read-back workflows.
2. Supply authorized representative Indian retailer history for 7/14/30-day forecast validation.
3. Provide a production hosting target and credentials, MySQL endpoint/credentials, secrets-management path, HTTPS hostname/certificate, browser origin/CORS decision, and durable private invoice-storage location.
4. Run production-like migrations, live smoke tests, and verified backup/restore and service lifecycle checks in that environment.

## Final integration verification — Phase 1 (2026-12-13)

### Initial repository and environment

- Initial branch `feature/billing-api-integration`, commit `6a237c1`, clean tracked working tree. No source changes were made in this verification pass; only the two status reports were updated. No commit or push was made.
- Local MySQL service on port 3306 was present and left untouched because its credentials and target schema were not established. All application verification used the separate test MySQL 8.0.46 instance on 127.0.0.1:3307 and isolated `smartstock` / `smartstock_test` schemas.
- Both Flyway schemas were at v20. Spring connected to `smartstock`, validated 20 migrations, and reported “up to date.” Backend integration tests validated the test schema as well.
- Test-only JWT and AES invoice keys and separate app/test DB users came from the local ignored validation environment file. No production secrets were available or used. Invoice bytes were stored only in the local validation storage directory.
- No Dockerfile, Compose file, deploy manifest, local all-in-one start script, cloud CLI, configured hosting project, TLS domain, production database, secrets manager, or remote invoice bucket was found. MySQL on port 3306 was not used for test writes.

### Service startup, migrations and API health

Spring Boot started on 8080, FastAPI/Uvicorn on 8000, and Vite/React on 5173. Observed responses: `/api/v1/health` = HTTP 200 `{"service":"backend","status":"ok"}`, FastAPI `/health` = `{"status":"ok"}`, and React root = HTTP 200. Vite's `/api` proxy successfully reached Spring. All service requests used the local isolated environment; services were stopped after validation. No production service startup was attempted.

### Live cross-client evidence (API client path, not complete screen automation)

1. **Product create/read:** the React Vite proxy created an authenticated product in MySQL; JavaFX `BackendApiClient` logged in and read the persisted product. Response stock was 5.0000.
2. **Edit, audited adjustment, deactivation:** the React proxy edited the product and selling/purchase details; posted an adjustment of +3 with reason `Cross-client integration adjustment`; and deactivated it. The movement endpoint returned the reason. JavaFX `BackendApiClient` read the edited product at stock 8.0000, then read it at stock 8.0000 and `active=false`. A second shop token's product list did not include it.
3. **Draft and receipt:** JavaFX `BackendApiClient` created two `DRAFT` purchase records for one test product (two purchase records are needed because one purchase line maps to one dated batch). JavaFX attached the test PDF invoice. A repeat upload of the same bytes returned HTTP 409. React read the draft and stock 0 before receipt. JavaFX ordered and received both purchases, with different future expiries. React then read `RECEIVED` and stock 4.0000.
4. **Sale, stock and FEFO:** React posted a sale for 3 units. React and JavaFX `BackendApiClient` both read stock 1.0000 and JavaFX read the persisted sale and both purchases. Direct SQL against isolated MySQL showed `EARLY-BATCH=0.0000` and `LATE-BATCH=1.0000`, confirming the earlier expiry batch was consumed first. Backend FEFO tests separately verify that expired stock is not consumed and that failed writes roll back.
5. **Auth and tenant boundary:** unauthenticated `GET /api/v1/products` returned HTTP 401. The second shop token did not see the first shop product. The database integration suite additionally verifies foreign-shop purchase, sales, supplier, festival, market and invoice-download boundaries.
6. **Invoice protection:** live JavaFX API upload succeeded and the exact duplicate returned HTTP 409. The backend MySQL integration suite also inspected stored invoice bytes (ciphertext differs from source), verified authenticated download bytes, rejected duplicate file contents, and returned 404 when a different shop attempted download. The JavaFX OCR service/review tests use generated PDF/image inputs, but the live upload used a test PDF and did not exercise OCR recognition or owner confirmation in a running JavaFX screen.
7. **AI service integration:** with FastAPI running, authenticated Spring AI inventory insights, demand forecast and procurement recommendation requests returned responses. A low-history test product was reported with low forecast confidence; no accuracy claim is inferred. `AiLiveIntegrationTest` passed both persisted-shop/live-FastAPI cases, including persisted festival and local market context.

This cross-client evidence uses the React Vite API proxy and JavaFX's actual `BackendApiClient`, so it verifies persisted shared-backend reads/writes. It is not a complete React browser UI plus JavaFX native-window owner journey. Existing opt-in JavaFX Dashboard E2E passed, but Billing and Purchases live UI E2E tests timed out waiting for the JavaFX UI state; Billing was also rerun alone and timed out. These limits remain material.

### Tests and failure-mode evidence

| Area | Command / evidence | Result |
|---|---|---|
| Backend + isolated MySQL + live FastAPI | `$env:SMARTSTOCK_MYSQL_INTEGRATION='true'; $env:SMARTSTOCK_AI_LIVE_INTEGRATION='true'; mvn -f backend/pom.xml test` | **148 run, 0 failed, 0 errors, 0 skipped.** Includes Flyway v20, MySQL sales (5), purchase/duplicate/invoice/tenant and concurrent receipt cases, supplier, market/festival (3), reports and shop-profile integration, plus 2 live AI cases. |
| AI service | `py -3.12 -m pytest` in `ai-service` | **56 passed**, one Starlette/httpx deprecation warning. |
| React UI/API tests | `npm test -- --run` in `frontend` | **16 passed across 9 files**, after setting Vitest's async test timeout to 15 seconds; assertions were not changed. |
| React production bundle | `npm run build` in `frontend` | Passed. Existing large chunks: PDF worker ~1.27 MB; app JavaScript ~864 kB. |
| JavaFX invoice OCR and API client | `mvn -f desktop/pom.xml '-Dtest=InvoiceOcrServiceTest,InvoiceOcrReviewViewTest,BackendApiClientTest,PurchasesViewTest' test` | **35 run, 0 failed, 0 errors, 0 skipped.** Includes generated image OCR and image conversion, OCR review UI, API client, purchases view. |
| JavaFX selected live UI journey | `SMARTSTOCK_LIVE_E2E=true mvn -f desktop/pom.xml '-Dtest=DashboardLiveE2ETest,PurchasesLiveE2ETest,BillingLiveE2ETest' test` | **3 run, 1 passed, 2 failed** (Billing and Purchases timed out). Isolated rerun of Billing: **1 run, 1 failed** waiting for JavaFX UI state. API-client cross-checks above passed but do not erase these screen-level failures. |
| Security and provider handling | `AuthControllerTest`, `PurchaseMySqlIntegrationTest`, `SalesMySqlIntegrationTest`, `AiClientTest`, market-data service tests in backend suite | Expired/invalid JWT, unauthorized access, tenant boundaries, invoice access/duplicates/encryption, invalid inputs, duplicate transactions, AI HTTP failure, and external provider-503 fallback are covered by passing automated tests. Only unauth 401 and shop product isolation were separately exercised in the live app in this pass. |

Database connectivity failure was not deliberately induced against the running system. A production backup/restore was not attempted; no production data target or configured dump/restore path was supplied. The test database files were retained locally, and no data from the existing 3306 service was changed.

### Forecast, remaining blockers, and release recommendation

No authorized anonymized daily sales plus full-day stock-availability data from Indian grocery retailers was present. `docs/LOCAL_RETAIL_VALIDATION.md` and `ai-service/scripts/validate_local_retail.py` define the leakage-aware 7/14/30-day WAPE, signed-bias and stockout-censoring plan; they need real shop-authorized data. FreshRetailNet benchmark evidence remains external multi-store grocery evidence, not local kirana accuracy or procurement field validation.

Production remains blocked: choose/connect the hosting provider and project; provide a production MySQL endpoint and credentials; configure production JWT and invoice-encryption keys in a secrets manager; select an HTTPS hostname and certificate and the React allowed origin/CORS policy; provide private persistent invoice storage; then run production migrations, smoke tests, and verified backup/restore. These missing provider-specific inputs were not fabricated. The checkout is not production-verified.

**Recommended next release milestone:** eliminate the JavaFX screen-level Billing/Purchases timeouts and complete the OCR review/owner-confirm journey in a real JavaFX window; then deploy only to an authorized production-like environment and run the listed migration, backup/restore, smoke and purchase-to-sale acceptance steps before any production-readiness claim.

## AI Insights access and integration verification — 2026-12-13

### Findings and changes

AI Insights was implemented and routed before this pass. React `App.tsx` already exposed the authenticated `/ai-insights` route and header link, and JavaFX `DashboardView` already had an “AI Insights” sidebar action. The practical visibility gap was layout: React's 11-link header could overflow narrow windows, JavaFX's 12-item sidebar had no vertical scrolling, and React's dashboard had no direct shortcut. No feature flag or additional role-based hiding was found; the clients show the workspace after owner authentication, and the backend scopes requests to the authenticated shop.

The React header now wraps at tablet and phone widths, and the existing route is linked from the dashboard. JavaFX wraps the sidebar navigation in a vertical `ScrollPane`. Market observations now show a date-bounded observed change when at least two observations exist and say explicitly that this is historical context, not a price forecast. A single observation, stale row, missing locality and insufficient market history are clearly presented as limitations. No future market-price prediction is shown.

The React page requests the real product catalogue, shop profile, festival events, AI inventory insights, AI procurement recommendations and—when product commodity and shop locality are present—local market-price history. Spring's existing integration service assembles persisted sales, stock and stockout history, outstanding purchase quantities, valid supplier quotes/lead times, festival context and locality market observations for FastAPI. The existing AI page displays the service response; no static recommendation was added. The main Refresh action now submits the visible forecast horizon, lead time and optional budget, matching the dedicated recommendation action.

### Access and evidence by client

| Claim | Result | Evidence / limit |
|---|---|---|
| Page implemented | Yes, React and JavaFX | Existing `AiInsightsPage` and `AiInsightsView` |
| Reachable from navigation | Yes in both | New authenticated React route test; existing JavaFX `DashboardViewTest` checks the navigation item; React dashboard shortcut and responsive header; JavaFX sidebar scroll |
| API connected | Yes | React API component tests and JavaFX view tests; live Spring-to-FastAPI integration tests |
| Real database data used | Yes for API integration | Isolated `smartstock_test` database at 127.0.0.1:3307; no writes to the unrelated service on 3306 |
| Complete live recommendations verified | Partially | Real persisted inventory, insufficient-history forecast, procurement response, persisted festival and local market context passed. No live browser or native JavaFX AI screen was driven end to end |
| Changing-data scenarios A–G | Partial | D (linked festival affects linked-product forecast; unlinked product unaffected) and G (insufficient history is returned) are covered by `AiLiveIntegrationTest`. The test also observes a local market alternative. It does not compare before/after stock, outstanding purchase, quote, changing price history or locality-removal states. Those scenario deltas remain unverified |
| Cross-client AI screen parity | Not live-verified | JavaFX view tests use API fixtures and React tests use mocked HTTP; live backend data uses shared business logic, but neither client UI was operated in a live AI session |

### Skipped-test audit and execution

Before enabling the gates, backend had 21 omitted MySQL/live-AI test methods in 10 classes, each gated by `SMARTSTOCK_MYSQL_INTEGRATION=true`; `AiLiveIntegrationTest` also requires `SMARTSTOCK_AI_LIVE_INTEGRATION=true`. They require `SMARTSTOCK_TEST_DB_HOST`, `SMARTSTOCK_TEST_DB_PORT`, `SMARTSTOCK_TEST_DB_USERNAME`, and `SMARTSTOCK_TEST_DB_PASSWORD` for the `smartstock_test` schema; FastAPI on port 8000 is additionally needed for the two live AI methods. `AuthTestSecret` provides the test JWT key; the AI test's Spring URL is set in its test configuration. The exact class/method list and original gate reason are in `docs/FEATURE_PARITY_MATRIX.md` under “Previously gated tests: audit and execution.” All 21 were enabled and executed here.

The seven JavaFX live methods were gated by `SMARTSTOCK_LIVE_E2E=true` (six use `assumeTrue`, Purchases uses `@EnabledIfEnvironmentVariable`). They require Spring Boot at 127.0.0.1:8080 with the isolated MySQL configuration; see the parity-matrix addendum for all seven class/method names. All seven were executed: Dashboard, Notifications, Reports, Settings and Supplier passed. Billing recovery failed waiting for the “outcome is uncertain” JavaFX state; Purchases receipt failed waiting for the receipt UI to complete. These are actual failures, not skips. They are in the live UI test layer; persisted backend/API workflows and the separate desktop API/view unit tests passed, but those results do not clear the UI failures.

React has no skipped component tests and no configured browser E2E runner (no Playwright/Cypress dependency or suite was found). AI-service pytest has no skip directives.

### Commands and results

| Area | Command / configuration | Result |
|---|---|---|
| Backend, isolated MySQL, live FastAPI | `SMARTSTOCK_MYSQL_INTEGRATION=true`, `SMARTSTOCK_AI_LIVE_INTEGRATION=true`; `mvn test` in `backend` | **148 run, 148 passed, 0 failed, 0 errors, 0 skipped.** Flyway validated 20 migrations and schema v20 was current. AI live integration: 2 passed. |
| AI service | `py -3.12 -m pytest` in `ai-service` | **56 passed**, 1 Starlette/httpx deprecation warning |
| React | `npm test -- --run` in `frontend` | **17 passed across 10 files**, 0 failed or skipped; includes route visibility, current-settings refresh and AI content tests |
| React production build | `npm run build` in `frontend` | Passed; Vite reports large chunks (PDF worker ~1.27 MB, JS ~864 kB) |
| JavaFX, integration gates disabled | `mvn test -q` in `desktop` | **150 run, 0 failed, 0 errors, 7 gate skips**; AI Insights view tests 3 passed; Dashboard navigation tests 3 passed |
| JavaFX, `SMARTSTOCK_LIVE_E2E=true` and isolated backend running | `mvn test` in `desktop` | **150 run, 148 passed, 2 failed, 0 errors, 0 skipped.** Failures: Billing recovery and Purchases receipt JavaFX UI timeouts described above. |
| Live services | FastAPI `127.0.0.1:8000`; Spring Boot `127.0.0.1:8080`; MySQL isolated port `3307` | FastAPI returned successful AI calls; Spring health returned HTTP 200; backend integration test verified the DB and Flyway. The React/Vite browser workflow was not started for this pass. |

### Remaining verification limits

Dynamic comparative scenarios A, B, C, E and F still need controlled live fixtures and before/after assertions. The React market display test uses a single observation, so it verifies dated provenance and the no-comparison explanation, not a computed historical delta. No recommendation accuracy is inferred from the limited fixture. No complete browser React or live JavaFX AI screen run was performed. The two JavaFX live failures remain open. Production deployment, production secrets, HTTPS, persistent production invoice storage, backup/restore and production smoke tests were not attempted. No changes were committed or pushed.

## Latest release verification — 2026-12-13

This addendum supersedes earlier results in this report when the same test or workflow is listed here.

### Fixes and changes

- JavaFX invoice preview now includes a Close action so Billing recovery can dismiss the preview window. The Billing live E2E passed.
- Purchase live E2E now waits until the workspace and Receive stock button are enabled after the async purchase reload. The previous test could fire a disabled button before the UI refresh completed, producing no API request. Partial receipt, repeated cumulative receipt, final receipt and stock checks now pass.
- Low-history procurement recommendations now account for outstanding purchase quantities as well as current stock. Added AI regression coverage.
- Persisted live AI tests now exercise stock, open orders, supplier quote availability/price/lead time, changed market observations and market-locality fallback. The UI surfaces fallback reason in both React and JavaFX.
- Added a gated React Chromium test and a gated JavaFX screen E2E that create test owner/product data, call real Spring and FastAPI services, and assert actual recommendation content.
- React AI refresh abort handling now avoids showing abort exceptions as API failures. Playwright E2E is configured separately from Vitest, and Vitest includes only `src/**/*.test.{ts,tsx}`.
- Spring CORS is configurable through `SMARTSTOCK_CORS_ALLOWED_ORIGINS`; it accepts explicit HTTP(S) origins only, rejects wildcard/path/credential entries, and disables cookies/credentialed CORS. Add the deployed React origin before exposing the API.
- Invoice OCR is dynamically imported so PDF/OCR processing is loaded only when a user starts the invoice flow. Final Vite main bundle: 394.88 kB / 113.15 kB gzip; OCR chunk: 468.35 kB / 143.04 kB gzip; PDF worker: 1,271.92 kB. The standalone PDF worker remains large.
- Updated Vitest to a patched compatible version and ran `npm audit`: **0 vulnerabilities**.

### Live AI results

The three `AiLiveIntegrationTest` methods passed against isolated MySQL and running FastAPI. Comparative scenarios verified that (1) increasing stock reduces the suggested threshold quantity, (2) open purchase quantities are included and can reduce the suggestion to zero, (3) a current supplier quote supplies its supplier, price and lead time, (4) changing a newer local-market observation changes expected procurement cost, and (5) the no-local-observation path identifies the fallback locality and reason. A separate persisted-festival integration test verifies linked festival context changes forecast demand for a linked product and does not change an unlinked product. AI service unit tests cover insufficient-history confidence and incoming-purchase behavior.

React Chromium and JavaFX AI Insights screens both ran against live Spring Boot, FastAPI and isolated MySQL. Each test generated unique test owner/product records and asserted a live low-confidence recommendation. React also ran three fixture-driven browser cases for navigation/refresh, API error handling and fallback explanations; fixture cases establish UI behavior and are not counted as live database evidence.

### Test totals

| Area | Result |
|---|---|
| Spring Boot/backend + isolated MySQL + live FastAPI | **151 passed, 0 failed, 0 errors, 0 skipped.** Flyway validated 20 migrations; test schema `smartstock_test` is at v20. Includes API contracts, tenant isolation, 3 live AI scenario methods and 2 CORS allowlist tests. |
| AI service | **57 passed.** One upstream Starlette/httpx deprecation warning. |
| React Vitest | **17 passed, 0 failed, 0 skipped** across 10 files. |
| React Playwright fixtures | **3 passed.** Full default run reports the separately gated live test skipped when live mode is off. |
| React Playwright live AI screen | **1 passed** against the local services and isolated MySQL. |
| React production build | Passed. Main app 394.88 kB; lazy OCR 468.35 kB; PDF worker 1,271.92 kB. |
| npm security audit | **0 vulnerabilities.** |
| JavaFX complete suite with `SMARTSTOCK_LIVE_E2E=true` | **151 passed, 0 failed, 0 errors, 0 skipped.** This includes Billing recovery, purchase receipt and AI Insights UI tests. |
| Focused JavaFX Billing/Purchases live tests | **2 passed, 0 failed, 0 skipped** in one combined run. |

Local tests used only isolated MySQL on 127.0.0.1:3307. Test-only JWT and invoice encryption values were read from the ignored local test environment; no secrets were committed or displayed. The separate MySQL service on port 3306 was not used.

### Deployment and operational blockers

No production hosting provider/project, production database endpoint and credentials, production secret-manager values, HTTPS hostname/certificate, approved production React origin, or private persistent invoice-storage location was supplied. CORS is now configurable and wildcard origins are blocked, but its production allowlist cannot be filled without the actual frontend origin. Therefore no production deployment or production migration/smoke test was run. No production backup or restore was performed; the only database used here was isolated local test data. Production deployment, a backup/restore rehearsal, and production smoke checks remain blocked on the external environment configuration. Representative Indian shop sales/stock history is also unavailable, so practical forecast accuracy and festival/market recommendation quality remain unverified.


## Scheduled festival and CAPI intelligence — 2026-12-14

Implemented scheduled shop-scoped festival calendar imports, mapped AGMARKNET refresh, and daily CAPI recommendation notifications. The festival importer refreshes current and next year for each shop state, imports only national entries when state is unset, keeps owner-maintained calendar records authoritative, suggests product associations from source tags/names and a small association dictionary, and stores a neutral demand multiplier. CAPI still applies festival uplift only when shop history supports it. Imported event rows include source/review caveats in the owner UI.

The market importer runs only when `DATA_GOV_IN_API_KEY`, shop state/city, and product commodity mappings are configured. CAPI now supplies up to 90 days of selected-locality prices to an explicitly unvalidated robust trend extrapolation. The estimate requires at least five observations with the latest no older than seven days, bounds its movement, and appears separately from historical observed-price change. This does not establish forecast accuracy. The Data.gov.in key/resource access was not configured, so no live market import was verified.

Completed received purchases now record order and receipt timestamps for future supplier delivery-duration evidence. Supplier quote and CAPI displays distinguish complete-delivery rate from average duration; the latter is used as a conservative supplier lead-time floor when enough timestamped history exists. Older completed purchases lack these newly tracked timestamps and are excluded. This is not an on-time guarantee. Daily CAPI notifications call the existing Spring-to-FastAPI flow and deduplicate by shop/product/local date.

| Area | Verification |
|---|---|
| AI service | `python -m pytest -q`: **69 passed, 0 failed, 0 skipped**. Includes trend projection and actual supplier delivery-duration regression tests. |
| Spring Boot backend | `mvn test -q`: **154 passed, 0 failed, 0 errors, 22 skipped**. Skips are environment-gated integration tests; this run did not use a live MySQL/provider stack. |
| React | `npm test -- --run`: **18 passed across 10 files**. |
| React production build | `npm run build`: passed. Main JS 398.44 kB (114.31 kB gzip); lazy invoice OCR chunk 468.35 kB (143.04 kB gzip); PDF worker 1,271.92 kB. |
| JavaFX | Not rerun in this pass; no JavaFX files changed. Prior JavaFX evidence above remains scoped to its earlier run. |
| Live provider / complete workflow | Festival provider endpoint was independently reachable earlier, but no app-to-provider/MySQL import, live Data.gov.in integration, scheduled notification, production deployment or new cross-client journey was performed in this pass. |

The upstream festival provider documents state filtering but calculates panchang dates at New Delhi and marks Islamic dates as expected; owners must review dates and extend multi-day events for their locality. AGMARKNET import may require Data.gov.in resource access activation in addition to a key. No production retailer data was available for validating festival uplift or market-price projections.

## Complete all-gates test rerun — 2026-12-14

All environment-gated suites were enabled and executed against a fresh local MySQL 8.0.46 instance running as an unprivileged process on `127.0.0.1:3307`. Separate schemas and accounts were used: `smartstock_test` for backend integration tests and `smartstock` for the running API used by the UI E2E tests. The system MySQL service on port 3306 was not started or modified. Test-only database passwords, JWT key, invoice encryption key, and AI service token were generated for this run and stored only under the operating-system temp directory, outside the repository. FastAPI ran at 8000 and Spring Boot at 8080; Spring health returned `UP`.

The first enabled backend attempt lacked the required test JWT secret and failed context startup; I supplied a newly generated test-only key and reran the full suite. The final suite completed successfully with all prior environment-gated cases executed. The Flyway integration test had also been pinned to schema v20 despite the new V21 migration; its expectation was updated to v21 and it now asserts both `purchases.ordered_at` and `purchases.received_at`.

| Suite | Command / configuration | Final result |
|---|---|---|
| Spring Boot backend and MySQL integrations | `mvn test -q`; MySQL and live-AI gates enabled, isolated `smartstock_test` on 3307, FastAPI live at 8000 | **154 passed, 0 failed, 0 errors, 0 skipped.** Fresh schema migrated through V21; Flyway verified all migrations and the new receipt timestamp columns. |
| FastAPI AI service | `python -m pytest -q` | **69 passed, 0 failed, 0 skipped.** |
| JavaFX desktop and live UI E2E | `mvn test -q` with `SMARTSTOCK_LIVE_E2E=true`; Spring/MySQL/FastAPI running | **152 passed, 0 failed, 0 errors, 0 skipped**, including all formerly gated desktop workflows. |
| React unit/component suite | `npm test -- --run` | **18 passed across 10 files.** |
| React browser E2E | `npm run e2e -- --reporter=list` with `SMARTSTOCK_LIVE_E2E=true` | **4 passed, 0 skipped**: one real Spring/FastAPI/MySQL recommendation workflow and three UI/error/fallback cases. |
| React production build | `npm run build` | Passed. Main JS 398.44 kB (114.31 kB gzip); OCR JS 468.35 kB (143.04 kB gzip); PDF worker 1,271.92 kB. |

The complete current application test set now has no skipped tests under the configured local integration environment. External AGMARKNET provider access, production hosting, and production retailer data are outside these automated tests and are not claimed as verified. The isolated MySQL and app test services were shut down after test completion; the isolated temp data directory was retained for auditability and is not part of the repository.

## Final release-candidate verification — 2026-12-14 (supersedes earlier counts/status)

**Release branch:** `release/smartstock-rc-2026-12-14`<br>
**Source baseline before this final E2E timing fix:** `3dd0d812a2ec983540c0c58e057c328047f52fea`
The final working change adds a wait for the supplier action control after its record update, preventing the JavaFX live test from racing the virtualized table render. No application feature or assertion was weakened.

| Suite | Final command/configuration | Result |
|---|---|---|
| Spring Boot, repositories, APIs, Flyway and live integrations | Full Maven backend test suite; isolated MySQL 8.0.46 schemas on `127.0.0.1:3307`, FastAPI live; integration gates enabled | **161 passed, 0 failed, 0 errors, 0 skipped.** Fresh test schema migrated through Flyway V22. |
| FastAPI AI | `python -m pytest` with integration configuration | **74 passed, 0 failed, 0 skipped.** |
| JavaFX | Full `mvn test -q`, `SMARTSTOCK_LIVE_E2E=true`, Spring/FastAPI/MySQL running | **152 passed, 0 failed, 0 errors, 0 skipped.** Includes live supplier workflow and gated desktop/API cases. |
| React component/unit tests | `npm test -- --run` | **18 passed across 10 files.** |
| React browser E2E | Playwright with `SMARTSTOCK_LIVE_E2E=true`, `SMARTSTOCK_API_URL=http://127.0.0.1:8080` | **4 passed, 0 failed, 0 skipped.** Includes live owner/product/recommendation workflow plus navigation, error and market fallback coverage. |
| React production build | `npm run build` | **Passed.** Previously measured main chunk 398.45 kB (114.33 kB gzip), OCR chunk 468.35 kB (143.04 kB gzip), PDF worker 1,271.92 kB. |

During the first repeat of browser E2E, a one-off `VITE_API_BASE_URL` override pointed at the backend root without `/api/v1`, bypassing the configured Vite proxy and the fixture request routes. The rerun removed that override, kept the live E2E API URL separate, and passed all four tests. The first full JavaFX rerun exposed a test/UI timing race after supplier update; the focused case then passed, followed by the full desktop suite with no skips.

The integration environment used fresh test-only credentials outside the repository and an isolated MySQL service; no production database or credentials were used. Flyway V1–V22 were applied to the isolated integration schema. Local React and JavaFX E2E ran against the same local Spring/FastAPI services and isolated app database. The accelerated festival scheduler fetched its configured provider and inserted six `AUTO_SOURCE` events in the isolated database. The provider uses New Delhi panchang calculations and expected Islamic dates; imported dates and inferred product links need owner review.

**Still unverified / blocked:** no `DATA_GOV_IN_API_KEY` or secondary/packaged-goods feed was configured, so live AGMARKNET/market collection and its scheduled updates were not verified. Forecasts were not validated over multiple days against representative retailer sales. Supplier delivery records are not proof of on-time performance. Multi-day notification deduplication was not observed over real elapsed days. No production hosting, public TLS/CORS, persistent production invoice storage, production migration, production backup/restore, or production smoke test was performed. These are deployment and external-data blockers, not passing integration results.

At report writing, application code and reports remain on the release branch; pushing this branch does not deploy the application or alter the GitHub default branch.

## Real-world accuracy and festival coverage follow-up — 2026-12-15

No authorized shop sales history or market-price series was found in the repository. The checked-in retailer CSV is header-only; third-party package fixture CSVs were excluded. Therefore no real Indian retailer 7/14/30-day demand result, later-observed market-price error, market/horizon breakdown, festival uplift, or procurement outcome can be calculated. FreshRetailNet remains proxy grocery evidence only.

The implementation review confirms the festival importer consumes one candidate date and writes a one-day event. It does not model multi-day duration or resolve official-calendar disagreements. The provider documents New Delhi panchang reckoning and expected tabular Islamic dates. Current official government calendars also distinguish Delhi, state and moon-dependent observances; for example, the DoPT 2027 memorandum explicitly allows state changes for specified dates. These sources establish why per-state verification is required; they do not establish full coverage or correctness of every imported event. See [REAL_WORLD_VALIDATION_PLAN.md](REAL_WORLD_VALIDATION_PLAN.md) for the data contract, holdout procedure, required metrics, and audit gates.

Targeted software checks on this branch: `mvn -Dtest=IndianFestivalCalendarSchedulerTest test` — **2 passed, 0 failed, 0 skipped**; `python -m pytest tests/test_market_price.py tests/test_forecast.py -q` — **13 passed**. These verify scheduler parsing/matching and forecast behavior only; no calendar authority comparison or commercial accuracy is implied. Maven printed unauthenticated private-feed metadata warnings, but dependency resolution and the requested test completed successfully.

No production or forecast accuracy claim is made. Field validation remains blocked until participating retailers provide authorized anonymized sales, stock availability, event and procurement outcomes, and comparable dated market prices with source/market/unit provenance.

## V24 isolated MySQL accounting verification — 2026-12-15

Docker was invoked using the previously verified executable path. One temporary `mysql:8.0` container ran MySQL 8.0.46 and published port 33308 only on `127.0.0.1`. Ports 3306 and 3307 were free; the existing Windows MySQL service was not started or changed. The `mysql-test` profile targets `smartstock_test` and obtains host, port, username and password from `SMARTSTOCK_TEST_DB_HOST`, `SMARTSTOCK_TEST_DB_PORT`, `SMARTSTOCK_TEST_DB_USERNAME`, and `SMARTSTOCK_TEST_DB_PASSWORD`. Test-only values were used; no development or production database credentials were used.

The blank `smartstock_test` schema successfully applied Flyway V1–V24, and the Spring/JPA context validated the migrated schema. A separately provisioned `smartstock_v23` schema was migrated from blank through V23 and then upgraded with V24. Both schemas reported V24 after verification. The V23 migration test resets only this dedicated test schema so it can be rerun against the same isolated service.

| Suite | Command/configuration | Result |
|---|---|---|
| Spring Boot full backend suite | `mvn -q test`; MySQL and live AI gates enabled; isolated MySQL at `127.0.0.1:33308`; FastAPI at `127.0.0.1:8000` | **166 passed, 0 failed, 0 errors, 0 skipped.** |
| Flyway database integration | Included in full suite; blank-database V1–V24 and V23→V24 paths | **2 passed.** |
| Sales allocation integration | Included in full suite; mixed-cost FEFO, partial batch consumption, legacy unknown cost, concurrent sales, and allocation-write rollback | **8 passed.** |
| Reports MySQL integration | Included in full suite; known-cost reconciliation and unknown COGS behavior | **2 passed.** Unknown cost remained unavailable/null, not zero. |
| Live FastAPI integration | Included in full suite with an integration-only service token | **3 passed.** FastAPI health and authenticated status both returned HTTP 200 before the run. |

The first migration attempt revealed that MySQL requires a composite `(shop_id, id)` index on `inventory_batches` for V24's tenant-scoped foreign key. V24 now adds that index before creating the allocation table. Full application context startup then exposed two constructors marked as required autowiring on `SalesService`; the obsolete annotation was removed so Spring injects the constructor with the allocation repository. Both fixes were followed by the successful full-suite run.

The final suite verified persisted batch IDs, quantities and unit costs. Selling six units consumed two units at cost 3 and four at cost 5, persisted weighted unit cost 4.3333, and left the expected remainder. A legacy unbatched sale retained null COGS. A controlled second-allocation persistence exception rolled back the sale, lines, ledger movement, allocation writes and batch quantities. Two simultaneous six-unit sales against ten units produced exactly one completed sale and four units remaining. Reports kept unknown COGS unavailable.

After verification, the temporary MySQL container and local FastAPI process were stopped and removed. The only schemas were the isolated test schemas created inside that container; the normal development database and production data were not touched.

**Accounting milestone status: incomplete.** The database migration and sale-allocation checks passed, but the repository still has no sale returns/refunds workflow to define restocking eligibility, preserve/reverse original allocation COGS, and account for damaged or expired returns. Cross-client React/JavaFX purchase-to-stock and sale-to-stock verification was not part of this run. These gaps are not represented as verified.

## Market intelligence provider readiness — 2026-12-19

The Data.gov.in adapter now takes `DATA_GOV_IN_RESOURCE_ID` (defaulting to the existing AGMARKNET UUID) and distinguishes provider HTTP errors from transport outages. HTTP 401/403 guidance points operators to the API key/resource activation without logging the key or response body. A CEDA adapter uses the documented bearer authenticated commodity, geography and price endpoints, matches the shop state/district and commodity, and preserves source dates and market IDs. Configure `CEDA_API_TOKEN` from [CEDA API registration](https://api.ceda.ashoka.edu.in/). CEDA uses AGMARKNET data, so it provides another access path to the same underlying source. The optional JSON feed rejects undated and future-dated observations and records status, rejected rows and latest source date. Provider transactions are isolated so a failed provider can be logged and retried on the next scheduled run.

CAPI market-price normalization now handles kg, grams, quintals, litres, millilitres and explicitly sized packs. Unknown pack sizes and cross-dimension comparisons produce no comparable price instead of an assumed conversion.

| Verification | Result |
|---|---|
| Backend | Full Maven suite: **176 passed, 0 failures, 0 errors, 0 skipped** with isolated MySQL and live AI integration enabled. After the final metadata validation change, the focused provider, conversion, market and Flyway suites passed **17 tests**, with no failures or skips. Package build passed. |
| AI | Full pytest suite: **76 passed, 0 failed, 0 skipped**. One dependency deprecation warning. |
| AI market and evaluator tests | `pytest tests/test_market_price.py tests/test_market_intelligence.py tests/test_validate_market_prices.py -q`: **8 passed, 0 failed, 0 skipped**. |
| Data.gov.in response/resource activation | Anonymous request returned HTTP 400; no `DATA_GOV_IN_API_KEY` was configured. The official API page reports that the resource API does not exist and offers an API request action. Authenticated response and activation remain unverified. [API details](https://data.gov.in/apis/9ef84268-d588-465a-a308-a864a43d0070), [catalog record](https://data.gov.in/catalog/current-daily-price-various-commodities-various-markets-mandi). |
| CEDA secondary access | Documented API adapter and local HTTP contract tests implemented. Anonymous request returned HTTP 401. No `CEDA_API_TOKEN` was configured, so authenticated price import and provider freshness remain unverified. [API documentation](https://api.ceda.ashoka.edu.in/documentation/). |
| Restart/failure recovery and freshness | A packaged backend and isolated MySQL were restarted against a controlled HTTP provider. An HTTP 503 recovered on the scheduled retry, another scheduled import ran after restart, and one observation remained after deduplication. Three fixture requests. Authenticated live-provider freshness remains unverified. |
| Forecast evaluator | Ran the production projection on five public historical AGMARKNET market series, **589 exact-date holdouts**. See results below and [per-series report](market-forecast-evaluation-2025.json). |

### Historical price evaluation

The sample uses the public 2025 compilation of DMI/AGMARKNET prices under the Government Open Data License India. Source, pinned revision, input hash, unit assumption, selection and reproduction instructions are in [REAL_WORLD_VALIDATION_PLAN.md](REAL_WORLD_VALIDATION_PLAN.md). The script evaluates the production CAPI projection with only observations available at each origin, using the same commodity, market, variety and grade. A forecast is scored only when the exact target date is present. Prices are assumed INR/quintal; the compilation does not contain a unit column. Windows are sampled every seven days and the highest coverage series for each of five commodities is selected using coverage across the input file.

| Horizon | Windows | Projection MAE | Last price MAE | Projection WAPE | Last price WAPE | Projection direction accuracy |
|---|---:|---:|---:|---:|---:|---:|
| 7 days | 206 | 100.08 | 86.46 | 4.73% | 4.09% | 65.05% |
| 14 days | 202 | 155.61 | 131.56 | 7.33% | 6.20% | 64.85% |
| 30 days | 181 | 256.14 | 214.34 | 12.17% | 10.19% | 60.22% |

The projection had higher MAE and WAPE than the last-price baseline at every horizon. The 30-day weekday baseline achieved 65.75% directional accuracy versus 60.22% for the projection. The 3% increase threshold scores a target-day change; it does not establish a sustained increase. These selected public markets do not establish current feed availability, nationwide accuracy, or retailer purchasing outcomes.

**Remaining market blockers:** configure an activated Data.gov.in resource/key and/or a CEDA token, then verify authenticated imports, actual restart recovery and source freshness. Validate forecasts against current local observations and shop outcomes before relying on them for purchasing decisions.
