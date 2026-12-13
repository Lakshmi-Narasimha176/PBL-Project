# Final validation report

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
