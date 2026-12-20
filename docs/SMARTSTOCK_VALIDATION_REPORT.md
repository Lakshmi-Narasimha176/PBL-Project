# SmartStock validation gap execution report

**Branch:** `release/smartstock-rc-2026-12-14`
**Starting commit:** `aa8200bf6a0db2909801db75d59e637ad3bc3223`
**Run date:** 2026-12-19

## What changed

- Tightened festival import scope handling. Explicit state lists must match the shop state; an unscoped record is accepted only when the provider labels it national. Explicit locality/district/city lists must match the configured shop city. General candidates are no longer given a city label by inference.
- Added a Karnataka DPAR 2027 reference-date map for all 18 statewide general holiday names/aliases. For recognized Karnataka 2027 events the notification date takes precedence, conflicting third-party dates are retained in owner-review notes, and moveable Muslim dates remain tentative.
- Imported festival notes retain the `api.dharun.dev` source attribution and owner-review behavior. Expected, tentative, uncertain, or Islamic-date candidates are explicitly marked tentative and not government-confirmed. Existing owner-managed events remain protected from importer refresh.
- Added date, state, locality, uncertainty and attribution regression tests, plus a repeated-event case where unchanged ordinary sales must remain a stable signal.
- Added the Karnataka DPAR 2027 statewide holiday list, Kodagu-only locality dates and moon-dependent date note to `REAL_WORLD_VALIDATION_PLAN.md`.

## Validation performed

| Check | Result |
| --- | --- |
| Calendar scheduler focused tests | 5 passed, 0 failed |
| Festival service and scheduler focused tests | 14 passed, 0 failed (includes two legacy festival service tests) |
| Full backend suite with disposable MySQL 8.0.46 and live FastAPI (`py -3.12 scripts/verify_procurement_mysql.py`) | 183 passed, 0 failed, 0 errors, 0 skipped. Includes Flyway, MySQL persistence, authenticated AI calls and tenant-isolation integrations. Temporary services were stopped by the runner. |
| AI service full suite (`py -3.12 -m pytest -q`) | 102 passed, 0 failed; one Starlette/httpx deprecation warning |
| React unit suite (`npm test`) | 21 passed across 11 files |
| React production build (`npm run build`) | Passed |
| React Playwright mocked-workflow E2E (`SMARTSTOCK_E2E_PORT=4174 npm run e2e -- '--grep-invert=@live'`) | 3 passed. Verified request body, observed market-history display, API error display and locality-fallback display against this checkout's isolated Vite server. |
| JavaFX focused analytics dashboard UI test | 2 passed after raising its FX-thread action timeout to 30 seconds; the prior 10-second limit was too short here. |
| JavaFX full suite (`mvn -f desktop/pom.xml test`) | 154 tests, 0 failures, 0 errors, 8 skipped. Market/festival API request tests and client workspace tests passed. The 8 skipped tests are gated live-service scenarios. |

The React browser tests stub API responses. The desktop API-client tests use an HTTP test server. The MySQL integration workflow exercises authenticated backend requests, Flyway persistence, a real FastAPI process and tenant isolation; it does not constitute a deployed browser-to-production validation.

## Festival demand evidence and limitations

No authorized anonymized Indian shop sales data is present in the repository. The checked-in daily sales template contains no observations, and FreshRetailNet-50K is proxy grocery data rather than local kirana evidence. No real-shop uplift, recommendation accuracy, or procurement outcome is claimed.

The repeatable route for participant data is described in `LOCAL_RETAIL_VALIDATION.md`: run the leakage-safe daily-sales holdout for 7/14/30-day forecast comparisons, then preserve event identity, locality, source/revision, tentative status, linked products, date range and shop authorization alongside the shop's event-period sales. Review each product and occurrence, including stockout availability, before using a factor. The backend regression now also checks that repeated event association alone does not cause uplift when observed event sales equal baseline.

The service's existing festival comparison is a software signal based on product-linked past occurrences and a preceding 28-day baseline. That comparison does not establish causation, does not adjust for weekday/seasonality or censored availability in event periods, and is not field validated. Shops must review dates and event-to-product links; collection and paired evaluation of authorized sales and eventual procurement outcomes remain required before commercial claims.

## Karnataka 2027 reference and remaining date validation

The DPAR 12 HHL 2026 notification (21 November 2026) lists 18 statewide general holidays, identifies Kail Muhuruth (3 September), Tula Sankramana (18 October) and Huthri (13 December) as Kodagu District-only, and says Muslim-fraternity holidays may be granted on the observed date if the notified date changes. The importer uses its 18 statewide dates for recognized names when importing 2027 events for Karnataka shops. See the detailed date table and source link in `REAL_WORLD_VALIDATION_PLAN.md`.

Automated tests compare all 18 reference dates and exercise conflicting-date handling, state and locality matches, missing scope, tentative-date flagging and provider notes. Names the mapper does not recognize and years other than 2027 still use third-party dates and require an applicable notice audit. Owner confirmation of shop-local observances remains open. Local observances must not be inferred from Karnataka-wide dates.

## Live workflow and production limitations

Automated React and JavaFX checks cover request construction, UI display and error behavior, while backend MySQL tests cover persisted records and cross-shop boundaries. Manual live React and JavaFX sign-in workflows and an externally deployed production validation were not performed. External market-data credentials are not required for the deterministic test fixtures; live source-feed availability and real-shop commercial usefulness remain unverified.

## Final status

Code and test work is complete for the identified validation gaps. No real-shop validation is possible with the data currently provided. The MySQL integration ran successfully; manual live React/JavaFX sign-in scenarios and real-shop validation remain outstanding. Commit and push status are recorded in the task completion message.

## Follow-up: release branch reconciliation and live-service checks (2026-12-19)

The release branch was inspected at `4a8eacaceb80e225a521220ab667a2b484e1ebf3`; it already contains the live RSS news collector, API integration, React display, tests, and news documentation. Integration commit `408f732` is not safe to apply wholesale: its branch removes those release news files and assumes a different migration chain for festival provenance. See [`SELECTIVE_BRANCH_RECONCILIATION.md`](SELECTIVE_BRANCH_RECONCILIATION.md). Compatible CEDA parsing improvements were ported and covered for both provider response formats, flat census geography, aliases, and slash dates.

Added `ai-service/scripts/validate_festival_demand.py` and synthetic tests. These are repeatable software checks only: no authorized shop dataset was found. The runner requires two earlier usable event occurrences, excludes censored observations from event periods and matched-weekday baselines, and flags co-moving controls. Field results remain unavailable.

| Follow-up check | Result |
| --- | --- |
| Backend focused CEDA test | **3 passed, 0 failed** |
| Full backend suite with disposable MySQL 8.0.46 and FastAPI | **185 passed, 0 failed, 0 errors, 0 skipped** |
| Full AI suite | **104 passed, 0 failed**; one Starlette/httpx deprecation warning |
| React unit suite | **21 passed across 11 files** |
| JavaFX standard suite | **155 tests, 0 failures, 0 errors, 8 gated skips** |
| Synthetic festival-demand evaluator tests | **2 passed, 0 failed** |
| Live JavaFX festival/market UI + API workflow | **Passed** on a fresh isolated Spring/MySQL/FastAPI stack: saved and displayed a market observation; loaded an owner-scoped event and its insufficient-history analysis |
| Live React festival/market browser journey | **1 passed, 0 failed** on the isolated live Spring/MySQL stack; persisted event analysis and dated market history displayed |

The existing optional live React AI Insights test displayed the inventory product but its procurement request returned HTTP 403 in this isolated run; it did not produce a recommendation. This is separate from the passing market/festival browser journey. The independent backend/FastAPI AI integration tests pass. This remains an explicit client-level issue to investigate, not a successful live AI verification. The live JavaFX market/festival journey passed.

No market provider credentials were present. The current official AGMARKNET resource page says the resource API does not exist and offers a request action; an API key alone will not unblock import until the publisher enables it. No live authenticated import or per-district freshness was verified. No public host/deployment credential, authorized shop sales data, or production target was available, so deployment and real-shop demand validation remain field/operator requirements.
