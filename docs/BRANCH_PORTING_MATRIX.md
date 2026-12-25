# Release and Billing Branch Porting Matrix

Baseline is `main` at `a1527d4` (V1–V28). Work is being prepared on `codex/merge-all-branches`. No changes are being made to `main` or pushed to GitHub.

| Feature | Source branch and change | Target implementation on canonical `main` | Migration impact | Tests required | Present on `main`? | Port decision |
|---|---|---|---|---|---|---|
| Sale batch cost allocation and exact COGS | `origin/release/smartstock-rc-2026-12-14`, `7d8fe0f`, `4ef6f53` | `SaleItemCostAllocation`, V23/V24, sales and reports services | Release V23/V24 are incompatible alternatives. Keep canonical schema unchanged. | MySQL sales allocation, report COGS, fresh V1–V28 and upgrade tests | Yes | Do not duplicate. Preserve canonical V23/V24. |
| Returns, refunds, quarantine, tenant audit constraints | Release branch, `e2ed94b`; V25 return migration. Later release commits contain the older return package. | `ReturnService`, `ReturnsController`, V27/V28 and tenant-scoped audit keys | Release V25 conflicts with canonical V25–V28 and uses different return tables. | Return unit, tenant-negative, idempotency, rollback, V1–V28 fresh and upgrade tests | Yes | Do not port the older implementation or migrations. |
| Purchase receipt time and unit-cost migration chain | Release branch, `294183b`, `7d8fe0f`, `4ef6f53`; V22–V24 | Canonical V22–V24 use those versions for different market, festival, lot-cost, and COGS changes | Directly adding release migrations creates duplicate Flyway versions. | Full MySQL migration suite | Yes, with different canonical migrations | Keep canonical history. |
| Invoice OCR lot/expiry suggestions and language selection | Release branch, `0977f22`; V26 and OCR review/intake changes | Current browser and desktop-local OCR/review flows, purchase item/request/response, and purchase receive workflows | Added forward-only V29 migration for nullable suggestion columns on `purchase_items`. V1–V28 remain unchanged. | Backend persistence/API tests, desktop extraction/review/intake tests, frontend OCR API/review tests, V1–V29 fresh and V28→V29 MySQL upgrade | No for lot/expiry and language selection. Manual product creation and owner review already exist. | Ported on this integration branch. User-selectable supported OCR languages and reviewed suggestion autofill are in place. Manual creation and confirmation flows remain available. |
| Optional CEDA AGMARKNET adapter | Release branch, `e2ed94b` | Current `MarketPriceService` uses Data.gov.in. `MarketIntelligenceService` owns sync status and provider reporting. | No schema change. Provider provenance uses the current entity/API. | Mocked HTTP tests for exact geography/commodity matching, row validation, deduplication, failures, provider status; live smoke test requires a CEDA token | No | Ported as an optional provider in the canonical sync/status flow. Credentialed read-only CEDA calls succeeded on 2026-12-19. The API returned no observations in the configured 30-day window. Its newest tested Tamil Nadu Onion data was 2025-10-30. Actual insertion into the shop database remains unverified because the data is stale. |
| AGMARKNET, secondary wholesale, packaged grocery, and Open Food Facts metadata | Release branch includes older provider/scheduler changes. | Current `MarketIntelligenceService` supports Data.gov.in, configurable secondary and packaged feeds, and Open Food Facts metadata enrichment | No schema change required | Existing market sync/provider tests plus failure and stale-data cases | Yes | Do not add duplicate schedulers or provider pipelines. |
| Festival calendar synchronization, regional/date provenance, multi-day events | Release branch, `4228d04` and `824e33d` | `FestivalCalendarSyncService`, `FestivalCalendarSyncScheduler`, event provenance, product matching and forecast context | Added forward-only V30 confidence field and backfill. Preserves all V29 event history. | Calendar parsing, uncertain/multi-day dates, owner review, scheduler recovery, tenant tests, V29→V30 and fresh migration | Partially | Added a regional India festival provider with state-filtered responses, conservative date confidence, and V30 confidence migration. Historical product recommendations are covered by MySQL tests. Provider coverage and calculated lunar dates remain limited to the provider's published rules and need owner review. |
| Procurement scheduling, supplier quotes, expiry-aware CAPI | Release branch, `4228d04`; local billing branch commit `f7c71f4` | `ProcurementRecommendationScheduler`, current quote context, batch-level expiry inputs, CAPI cost objective and budget constraints | None | `test_procurement.py`, scheduler tests, contract and backend integration tests | Yes | Do not copy older schemas or duplicate scheduler. Add coverage only for a demonstrated gap. |
| Forecast evaluation and price validation | Release branch includes a 2025 evaluation JSON and earlier evaluator. | Current rolling-origin evaluation, baselines, leakage checks, and DoCA/FreshRetailNet validation scripts | None | Evaluator unit tests, dataset provenance checks, leakage and horizon tests | Yes, with a newer evaluator; release dataset provenance needs review | Keep canonical evaluator. Do not import the older dataset until provenance and licensing are verified. |
| Legacy-cost reporting and return accounting | Release branch, `e2ed94b`, `4ef6f53` | Current reports use persisted sale COGS/allocation data and explicit legacy-cost handling | None | MySQL report tests for complete and incomplete legacy costs | Yes | Do not port older report calculations. |
| Scheduler shop-owner loading fixes | Release branch, `824e33d` through `3dd0d81` | Canonical owner repository and current festival/procurement schedulers | None | Repository transaction and scheduler owner-fetch tests | Yes | Keep canonical repository/scheduler implementation. |
| AI CAPI expiry fields, zero-filled demand, safety stock, budget caps | Local `feature/billing-api-integration`, `f7c71f4` | Current `ProductContext` uses persisted batch details, stockout-aware observations, expiry risk, supplier quotes, and budget-aware recommendations | None | AI service forecast/procurement tests, schema contract tests, backend/desktop contract tests | Yes, with different canonical data contracts | Do not copy old fields or overwrite current AI contracts. Port only a specific missing behavior if tests establish a gap. |
| Live news signal collection and procurement opportunity context | `origin/release/smartstock-rc-2026-12-14` (`ai-service/app/services/news.py`, `opportunity.py`) | Not present on `codex/merge-all-branches`; canonical AI recommendations use persisted shop and market context without live news signals | None | Live RSS collection, source freshness/failure tests, API contract and recommendation-safety regression; keep news advisory and never auto-approve quantity changes | No | Feature is validated on the release worktree only: 19 recent RSS articles were collected and a matching headline reached its procurement API. Selective port into canonical integration is still required before this can be considered part of the release candidate. |
| AI demo seed, explainability panel, Render setup | `origin/ai-demo-integration` and its Copilot child branches | Already merged into this integration branch as `4f51ee6` | None | Seed script tests and full frontend tests/build | Yes on integration branch; not yet on main | Verified locally. Awaiting the rest of the integration. |

## Port sequence and verification

Integration work completed on `codex/merge-all-branches` on 2026-12-19. Earlier validation ran on the local disposable MySQL 8.4 instance bound to `127.0.0.1:3307`. The current V30-specific checks ran on a fresh, disposable MySQL 8.4.13 container bound to `127.0.0.1:3308`.

| Suite | Result |
|---|---|
| Backend full suite with MySQL integration, migration upgrade, and AI live integration enabled | 184 passed, 0 failed, 0 skipped |
| Fresh schema migrations | V1–V29 applied successfully |
| V24 upgrade and allocation preservation | Passed through V29, preserving seeded sale cost allocation history and tenant constraints |
| V28→V29 invoice-suggestion upgrade | Passed |
| AI service | 72 passed |
| Desktop full suite with live E2E enabled against the local backend | 155 passed, 0 failed, 0 skipped |
| Frontend tests and production build | 21 passed; build succeeded |
| V30 and market/festival MySQL focused checks | 23 passed, 0 failed, 0 skipped. Includes fresh V1–V30 migration and V29→V30 confidence backfill. |
| CEDA provider adapter tests | Current provider envelope and flat census geography, date parsing, exact commodity matching, and persisted normalization covered by HTTP fixtures. |
| Frontend festival/market checks and production build after confidence/attribution changes | 21 passed; build succeeded |
| Desktop suite after native festival provenance and CEDA attribution changes | 155 tests, 0 failed, 8 environment-gated live E2E tests skipped. |

Detailed logs were saved under `%LOCALAPPDATA%\SmartStockTest\logs`. Live CEDA authentication and provider calls succeeded. No observations were current enough for the configured 30-day import, so a live database import is not claimed. The tested Tamil Nadu Onion response contained 17,877 dated observations from 2019 onward, with the newest on 2025-10-30. The Data.gov.in authenticated request remains unavailable because a new account and key are required. The India Festival Calendar API returned 57 candidates for 2027, with varying state coverage. It is a computed calendar, not an official exhaustive regional registry. Only fixed-date national events are marked high confidence by default. Other computed dates are marked tentative and low confidence until an owner confirms them.

## Guardrails

- V1–V28 remain byte-for-byte unchanged.
- No secrets or production database credentials are added.
- CEDA's published terms restrict free API use to non-commercial purposes and require the logo and text attribution in applications. The browser and desktop show that attribution. Confirm permission and licensing before commercial deployment.
- OCR-derived lot values remain suggestions until an owner reviews and confirms receipt.
- No live CEDA/Data.gov.in success is claimed without an authorized credential-backed test.
- `main` and GitHub remain untouched. The user must separately authorize any push.

## December 19, 2026 release-candidate checks

The reviewed refs are `origin/codex/merge-all-branches` at `e8a4095` and
`origin/release/smartstock-rc-2026-12-14` at `bdb819a`. The integration branch
contains `408f732` (`feat: complete market and festival integration`); the release
branch does not. The refs have diverged (integration 21 commits ahead, release
18 ahead), so a fast-forward update is unavailable. `main` remains at `a1527d4`.

| Check | Result | Evidence / limitation |
|---|---|---|
| Release migration compatibility on MySQL 8.4.13 | **Failed on release ref** | Fresh release schema fails in V24 with MySQL error 6125: `fk_sale_batch_allocations_item` references `sale_items(shop_id,id)` without a unique referenced key. Log: `%LOCALAPPDATA%\SmartStockTest\logs\release-v24-mysql-20261219.log`. |
| Canonical integration migrations on MySQL 8.4.13 | **Passed** | Integration V23 provides composite unique keys before allocations; fresh V1–V30 and V24→V30/allocation-preservation checks passed. Logs: `%LOCALAPPDATA%\SmartStockTest\logs\market-festival-mysql-20261219-rerun.log`, `%LOCALAPPDATA%\SmartStockTest\logs\integration-v24-mysql-20261219.log`. |
| Live news provider to procurement analysis | **Passed, limited scope** | Real PIB and Economic Times RSS feeds yielded 19 recent filtered articles; a real headline was returned as one matching signal by the procurement API using synthetic stock/sales/market context. It did not create a purchase or alter the recommendation quantity. Logs: `%LOCALAPPDATA%\SmartStockTest\logs\news-provider-live-20261219.log`, `%LOCALAPPDATA%\SmartStockTest\logs\news-opportunity-live-20261219.log`. |
| Authenticated live market prices | **Incomplete** | CEDA authentication/read-only retrieval worked, but no observations were recent enough for the configured 30-day window; no live database price import is claimed. Authenticated Data.gov.in testing remains unavailable. |
| Deployed-service React procurement and receipt | **Passed on local deployment** | Spring Boot, FastAPI, React/Vite, and disposable MySQL 8.4.13 on localhost. The browser test created a synthetic shop/product, displayed a persisted-data recommendation, proved review left purchases and stock unchanged, created a purchase draft in the UI, marked it ordered, received the full amount, and verified MySQL-backed stock increased by exactly the receipt quantity. Test: `frontend/e2e/procurement-receipt-live.spec.ts`. Log: `%LOCALAPPDATA%\SmartStockTest\logs\procurement-browser-e2e-20261219.log`. This is not a public production deployment. |
| Frontend unit suite and production build after receipt fix | **Passed** | `npm test -- --run`: 11 files, 21 tests passed. `npm run build`: TypeScript and Vite production build succeeded. |

The browser run exposed a controlled-state update issue in receipt quantity inputs.
The form now uses functional state setters for cumulative quantities and optional
batch numbers. The live browser test passed after the fix. No release or `main`
ref was changed. The existing candidate gap remains: reconcile the canonical
migration history with release-only features through selective forward ports,
then rerun the full branch validation before any branch synchronization.

### V24 migration-state analysis

The failure was inspected on MySQL 8.4.13 with
`restrict_fk_on_non_standard_key=ON` (the server default). On the release branch:

1. V1 creates `sale_items` with `PRIMARY KEY(id)` and
   `UNIQUE(shop_id,id,product_id)`. The latter is unique as a three-column tuple;
   it does not establish uniqueness for the referenced two-column tuple
   `(shop_id,id)` in the index metadata MySQL requires.
2. V24 first adds non-unique `inventory_batches(shop_id,id)`, then creates
   `sale_batch_allocations` with a composite FK to `sale_items(shop_id,id)`.
   Its matching child lookup index does not satisfy the parent-key requirement.
3. The disposable failed schema has Flyway V24 `success=0`, retains the first
   statement's `ix_inventory_batches_shop_id`, and has no
   `sale_batch_allocations` table or allocation FKs. Existing V23 tables and
   rows remain intact. Thus this failure is a partial DDL state, not a rollback.
4. The canonical integration V23 explicitly creates a unique
   `sale_items(shop_id,id)` key before creating allocation FKs, and its batch
   composite key is unique as well. That makes V24's release-only allocation
   migration an incompatible alternative to the canonical V23/V24 history.

MySQL documents that 8.4 defaults to rejecting new foreign keys on non-unique or
partial referenced keys. It also documents that upgrade from MySQL 8.0 can retain
existing nonstandard foreign keys, with warnings; such keys are deprecated and
should be migrated to standard unique parent keys. See the [MySQL 8.4 foreign key
rules](https://dev.mysql.com/doc/refman/8.4/en/create-table-foreign-keys.html),
[8.4 variable default and behavior](https://dev.mysql.com/doc/refman/8.4/en/server-system-variables.html#sysvar_restrict_fk_on_non_standard_key),
and [8.4 upgrade notes](https://dev.mysql.com/doc/relnotes/mysql/8.4/en/news-8-4-0.html).

This gives three distinct database states which a future migration plan must
cover: fresh V23 databases where V24 has never run; failed V24 databases with
partial DDL plus a failed Flyway history row; and older environments where V24
successfully created the nonstandard FK while the MySQL 8.4 restriction was off
(or on an earlier MySQL release). The third state may contain allocation history
and an old V24 checksum. It must be verified rather than treated like the failed
fresh schema. No migration SQL was changed during this analysis. Before selecting
a repair/forward-migration strategy, inventory which of these states exists in
actual deployments and confirm backup/restore and Flyway repair procedures.
