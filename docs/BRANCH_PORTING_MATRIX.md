# Release and Billing Branch Porting Matrix

Baseline is `main` at `a1527d4` (V1–V28). Work is being prepared on `codex/merge-all-branches`. No changes are being made to `main` or pushed to GitHub.

| Feature | Source branch and change | Target implementation on canonical `main` | Migration impact | Tests required | Present on `main`? | Port decision |
|---|---|---|---|---|---|---|
| Sale batch cost allocation and exact COGS | `origin/release/smartstock-rc-2026-12-14`, `7d8fe0f`, `4ef6f53` | `SaleItemCostAllocation`, V23/V24, sales and reports services | Release V23/V24 are incompatible alternatives. Keep canonical schema unchanged. | MySQL sales allocation, report COGS, fresh V1–V28 and upgrade tests | Yes | Do not duplicate. Preserve canonical V23/V24. |
| Returns, refunds, quarantine, tenant audit constraints | Release branch, `e2ed94b`; V25 return migration. Later release commits contain the older return package. | `ReturnService`, `ReturnsController`, V27/V28 and tenant-scoped audit keys | Release V25 conflicts with canonical V25–V28 and uses different return tables. | Return unit, tenant-negative, idempotency, rollback, V1–V28 fresh and upgrade tests | Yes | Do not port the older implementation or migrations. |
| Purchase receipt time and unit-cost migration chain | Release branch, `294183b`, `7d8fe0f`, `4ef6f53`; V22–V24 | Canonical V22–V24 use those versions for different market, festival, lot-cost, and COGS changes | Directly adding release migrations creates duplicate Flyway versions. | Full MySQL migration suite | Yes, with different canonical migrations | Keep canonical history. |
| Invoice OCR lot/expiry suggestions and language selection | Release branch, `0977f22`; V26 and OCR review/intake changes | Current browser and desktop-local OCR/review flows, purchase item/request/response, and purchase receive workflows | Added forward-only V29 migration for nullable suggestion columns on `purchase_items`. V1–V28 remain unchanged. | Backend persistence/API tests, desktop extraction/review/intake tests, frontend OCR API/review tests, V1–V29 fresh and V28→V29 MySQL upgrade | No for lot/expiry and language selection. Manual product creation and owner review already exist. | Ported on this integration branch. User-selectable supported OCR languages and reviewed suggestion autofill are in place. Manual creation and confirmation flows remain available. |
| Optional CEDA AGMARKNET adapter | Release branch, `e2ed94b` | Current `MarketPriceService` uses Data.gov.in. `MarketIntelligenceService` owns sync status and provider reporting. | No schema change. Provider provenance uses the current entity/API. | Mocked HTTP tests for exact geography/commodity matching, row validation, deduplication, failures, provider status; live smoke test requires a CEDA token | No | Ported as an optional provider in the canonical sync/status flow. Live-provider success remains unverified because no CEDA credential was configured. |
| AGMARKNET, secondary wholesale, packaged grocery, and Open Food Facts metadata | Release branch includes older provider/scheduler changes. | Current `MarketIntelligenceService` supports Data.gov.in, configurable secondary and packaged feeds, and Open Food Facts metadata enrichment | No schema change required | Existing market sync/provider tests plus failure and stale-data cases | Yes | Do not add duplicate schedulers or provider pipelines. |
| Festival calendar synchronization, regional/date provenance, multi-day events | Release branch, `4228d04` and `824e33d` | `FestivalCalendarSyncService`, `FestivalCalendarSyncScheduler`, event provenance, product matching and forecast context | Release V22/V26 conflict with canonical versions. No migration needed for the port. | Calendar parsing, uncertain/multi-day dates, owner review, scheduler recovery, tenant tests | Yes | Keep canonical service and schema. |
| Procurement scheduling, supplier quotes, expiry-aware CAPI | Release branch, `4228d04`; local billing branch commit `f7c71f4` | `ProcurementRecommendationScheduler`, current quote context, batch-level expiry inputs, CAPI cost objective and budget constraints | None | `test_procurement.py`, scheduler tests, contract and backend integration tests | Yes | Do not copy older schemas or duplicate scheduler. Add coverage only for a demonstrated gap. |
| Forecast evaluation and price validation | Release branch includes a 2025 evaluation JSON and earlier evaluator. | Current rolling-origin evaluation, baselines, leakage checks, and DoCA/FreshRetailNet validation scripts | None | Evaluator unit tests, dataset provenance checks, leakage and horizon tests | Yes, with a newer evaluator; release dataset provenance needs review | Keep canonical evaluator. Do not import the older dataset until provenance and licensing are verified. |
| Legacy-cost reporting and return accounting | Release branch, `e2ed94b`, `4ef6f53` | Current reports use persisted sale COGS/allocation data and explicit legacy-cost handling | None | MySQL report tests for complete and incomplete legacy costs | Yes | Do not port older report calculations. |
| Scheduler shop-owner loading fixes | Release branch, `824e33d` through `3dd0d81` | Canonical owner repository and current festival/procurement schedulers | None | Repository transaction and scheduler owner-fetch tests | Yes | Keep canonical repository/scheduler implementation. |
| AI CAPI expiry fields, zero-filled demand, safety stock, budget caps | Local `feature/billing-api-integration`, `f7c71f4` | Current `ProductContext` uses persisted batch details, stockout-aware observations, expiry risk, supplier quotes, and budget-aware recommendations | None | AI service forecast/procurement tests, schema contract tests, backend/desktop contract tests | Yes, with different canonical data contracts | Do not copy old fields or overwrite current AI contracts. Port only a specific missing behavior if tests establish a gap. |
| AI demo seed, explainability panel, Render setup | `origin/ai-demo-integration` and its Copilot child branches | Already merged into this integration branch as `4f51ee6` | None | Seed script tests and full frontend tests/build | Yes on integration branch; not yet on main | Verified locally. Awaiting the rest of the integration. |

## Port sequence and verification

Integration work completed on `codex/merge-all-branches` on 2026-12-19. Validation ran on the local disposable MySQL 8.4 instance bound to `127.0.0.1:3307`.

| Suite | Result |
|---|---|
| Backend full suite with MySQL integration, migration upgrade, and AI live integration enabled | 184 passed, 0 failed, 0 skipped |
| Fresh schema migrations | V1–V29 applied successfully |
| V24 upgrade and allocation preservation | Passed through V29, preserving seeded sale cost allocation history and tenant constraints |
| V28→V29 invoice-suggestion upgrade | Passed |
| AI service | 72 passed |
| Desktop full suite with live E2E enabled against the local backend | 155 passed, 0 failed, 0 skipped |
| Frontend tests and production build | 21 passed; build succeeded |

Detailed logs were saved under `%LOCALAPPDATA%\SmartStockTest\logs`. The CEDA adapter was verified with mocked provider responses. No credential-backed CEDA or Data.gov.in live import was claimed.

## Guardrails

- V1–V28 remain byte-for-byte unchanged.
- No secrets or production database credentials are added.
- OCR-derived lot values remain suggestions until an owner reviews and confirms receipt.
- No live CEDA/Data.gov.in success is claimed without an authorized credential-backed test.
- `main` and GitHub remain untouched. The user must separately authorize any push.
