# Market and festival source validation

Validation was performed on 2026-12-19. Tests used synthetic shop and sales data in a disposable MySQL 8.4.13 container bound to `127.0.0.1:3308`, with schema `smartstock_test`. The generated password is encrypted for the local Windows user under `%LOCALAPPDATA%\SmartStockTest`. Test output is under `%LOCALAPPDATA%\SmartStockTest\logs`.

## CEDA AGMARKNET

The CEDA API accepted the supplied bearer credential for its commodity and geography endpoints. The observed provider schema wraps records in `output.data`, names commodities `commodity_name`, and returns census geography rows as a flat list. The importer now accepts this current schema along with the legacy fixture shape. It parses the provider's month/day/year observation dates, checks the commodity and district identifiers, and normalizes prices from INR per quintal to INR per kilogram.

A live read-only request for Onion across selected Tamil Nadu districts returned 17,877 dated rows from 2019 onward. The newest was 2025-10-30. A live request for Chennai Onion over the configured 30-day window returned no rows. As a result, authentication and real provider data retrieval are verified, while a current live observation imported into the shop database is not. The adapter fixture verifies persistence and normalization with the real response envelope and date format.

CEDA's [API terms](https://ceda.ashoka.edu.in/api-terms-conditions/) allow no-cost API use for non-commercial purposes. They require a text credit and CEDA logo in applications using the data, and state that CEDA does not endorse those applications. The web and JavaFX clients include the text credit and logo. Obtain written permission before using the feed commercially. No credential is stored in the repository or test logs.

## Data.gov.in

The existing AGMARKNET adapter is configured to use a server-side API key. An unauthenticated request to the official resource was rejected for a missing authorization value. The [portal help](https://www.data.gov.in/help) says registered users can generate API keys. This account needs to be created before authenticated resource access can be checked. The user indicated that a new account is needed. Registration could not be completed because the local browser connection is unavailable here and the official registration form requires user account verification. No activation status or live import is claimed.

## Festival calendar

The application now requests state-filtered festival data for each shop's state and year, caches provider results for six hours, preserves any provider-supplied inclusive multi-day range, and requires owner review before imported events influence product recommendations. V30 adds `date_confidence` while preserving V29 rows. Fixed-date national events receive high confidence. Computed religious or regional dates are tentative and low confidence pending owner review. Provider limitations and date rules are retained with each event.

The public [India Festival Calendar API](https://api.dharun.dev/docs/festivals) documents Hindu, Tamil, Sikh, Jain, Buddhist, Islamic, and Christian calendars and state filtering from 1950 to 2100. It labels tabular Islamic dates as expected and notes that panchang calculations can differ from local almanacs. The live 2027 response contained 57 entries overall and state-filtered responses varied by state. Coverage is not exhaustive for every state, district, or locality, and some computed dates may differ from official notifications. For example, [Andhra Pradesh's 2027 holiday notification](https://apgenco.gov.in/asset/docs/file1/fileupload_261204_ea9bf866d98db73eb0909fa9c1cc1b11.pdf) differs from some computed dates. Owners should confirm dates against a local calendar before planning purchases.

Festival product suggestions compare persisted sales in earlier matching event windows with the preceding 28-day baseline. The MySQL integration test verifies insufficient history with one prior occurrence, then verifies a three-day recommendation after three matching observed periods. For the fixture, normal daily quantity is 1, event daily quantity is 3, and the event-length suggested additional quantity is 6. This is a synthetic integration test and does not establish regional forecast accuracy for live shops.

## Test evidence

- Backend focused market and festival suite including fresh V1–V30 MySQL migration and V29→V30 upgrade: 23 passed, 0 failed, 0 skipped.
- Final backend rerun after state-filtered API requests: 12 passed, 0 failed, 0 skipped.
- Frontend tests: 21 passed. Production build succeeded.
- Frontend Playwright checks: 3 passed, 1 live AI integration check skipped because live services were not enabled.
- JavaFX suite: 155 tests, 0 failures, 8 environment-gated live E2E tests skipped.
- CEDA actual provider authentication and read-only requests succeeded. The shop's current 30-day window contained no provider rows, so the database import path was verified using the actual response shape in a local HTTP fixture.

Logs are retained locally at `%LOCALAPPDATA%\SmartStockTest\logs\market-festival-mysql-20261219-rerun.log`, `market-festival-final-20261219.log`, `frontend-market-festival-20261219.log`, `frontend-e2e-market-festival-20261219.log`, and `desktop-market-festival-20261219.log`.

## Procurement approval and receipt workflow

The live MySQL integration test `AiLiveIntegrationTest.persistedRecommendationReviewIsReadOnlyAndOwnerApprovalReceivesPurchaseIntoStock` was run against the local FastAPI service and MySQL 8.4.13. It verifies the recommendation's stock and supplier selection against persisted records, repeats recommendation review and checks that purchase counts, stock movements, batches, and available stock stay unchanged, then creates an owner-approved draft from the recommended quantity, orders it, and receives it.

After receipt, MySQL assertions verify the purchase is `RECEIVED`, the purchase item received quantity equals the approved recommendation quantity, one purchase stock movement is recorded, the inventory batch has the same quantity and expected batch number, and product stock increases by that exact quantity. The end-to-end test passed with zero failures and zero skips. The full `AiLiveIntegrationTest` and `PurchaseMySqlIntegrationTest` regression run passed 6 tests with zero failures and zero skips. Logs are at `%LOCALAPPDATA%\SmartStockTest\logs\procurement-receipt-e2e-rerun-20261219.log` and `procurement-receipt-regression-20261219.log`.
