# MySQL procurement opportunity verification

This report records the isolated verification run on 2026-12-19. It starts from release branch `release/smartstock-rc-2026-12-14`, commit `bdb819ab4a93b5bfefbccb6d027cab35269640c2`.

## Environment and workflow

Run `python scripts/verify_procurement_mysql.py` from the repository root for the complete backend suite. Add `--focused` to run only the procurement opportunity and Flyway tests. The runner starts a disposable `mysql:8.0.46` Docker container. It publishes a random loopback port, creates a fresh `smartstock_test` database and a separate `smartstock_v23` migration database, uses random temporary credentials, starts FastAPI against a temporary SQLite news store containing a dated PIB fixture, and runs the Spring Boot integration tests with the MySQL test profile. It stops the container and FastAPI process on completion. It does not read or modify the developer MySQL service or production data.

Spring Boot applies Flyway V1–V26 to the fresh test database. `FlywayMySqlIntegrationTest` verifies the fresh schema and runs the V23 to V24 upgrade exercise against the separate migration database. The opportunity test calls the authenticated Spring endpoint, which collects persisted shop products, stock movements, dated sales, supplier quotes, expiry batches and market history, then makes a real HTTP call to FastAPI. The news feed is a deterministic persisted fixture. No repository in the workflow is mocked.

## Executed results

- `ProcurementOpportunityMySqlIntegrationTest`: 2 passed, 0 failed, 0 skipped.
- `FlywayMySqlIntegrationTest`: 2 passed, 0 failed, 0 skipped.
- `AiLiveIntegrationTest`: 3 passed, 0 failed, 0 skipped against the live FastAPI process and disposable MySQL database.
- Full Maven backend run with the MySQL and AI integration gates enabled: 181 tests, 0 failures, 0 errors, 0 skipped.

The primary opportunity fixture was based on persisted onion stock of 1 kg, 35 dated daily sales of 3 kg, two local Bengaluru price observations rising from ₹100 to ₹110, a current quote at ₹10/kg with 7-day lead time, and a ₹1,000 budget. The owner-facing suggestion was 40 kg and the assessment asked the owner to consider an earlier purchase. The estimate did not claim an upstream transmission delay and its limitations retained the warning that headline association does not establish causation.

Review did not create a purchase, stock movement or batch. Increasing persisted stock to 1,001 kg reduced the proposed quantity from 40 kg to zero. Persisting faster sales increased the 30-day forecast from 90 kg to 180 kg. A lower, faster quote changed the displayed supplier to ₹8/kg and lead time to 2 days. A ₹5 budget capped the suggestion to 0.625 kg. Persisted expiry exposure changed the result to review and displayed the expiry limitation.

The owner then created a purchase through the purchase endpoint, explicitly marked it ordered, and received it through the receipt endpoint. Persisted stock changed from 1 kg to 2 kg after the first kilogram was received, then to 41 kg after the remaining receipt. A conflicting lot on a partial receipt returned HTTP 400 and rolled back the attempted stock movement. Repeating the completed receipt left stock and movement counts unchanged. The purchase, received quantity, stock movement and original lot batch were read back from MySQL.

Missing and stale market observations each produced a review assessment with no asserted local price change. Fresh local observations enabled the 10% observed-change context. The second-shop scenario verified that authenticated access to the first shop's purchase, inventory movements and receipt returned 404. Its procurement endpoint returned only the second shop's product and no first-shop news evidence.

## Limitations and compatibility

The local repeatable provider fixtures verify application behavior, not commercial forecast accuracy or live external news and market feed reliability. The test exercises the actual Spring service and FastAPI over HTTP, but uses Spring `MockMvc` rather than an external browser or a deployed Spring server. Purchase approval is the existing owner action of marking a draft as ordered. There is no separate approval workflow or accounting ledger API in the current application, so verification covers persisted purchase totals, payment status, receipt, inventory batch and stock movement records.

An initial attempt with MySQL 8.4 failed because the current V24 migration's composite foreign key references a `(shop_id, sale_item_id)` pair without a matching unique key on `sale_items`. No migration was changed. The existing project MySQL integration documentation and prior local verification use MySQL 8.0.46, and the successful run used that version. MySQL 8.4 compatibility remains open.

The report output recorded the proposal at 40 kg, stock of 1 kg before receipt, 2 kg after the partial receipt, and 41 kg after the complete receipt. Purchase total, unit cost and persisted batch unit cost were also checked against MySQL. After adding those final assertions, the focused suite is rerun before commit.

AI service tests: 102 passed, 0 failed, with one Starlette/httpx deprecation warning. React tests: 21 passed across 11 files. React production build passed. Desktop tests were not run because this change exercises the existing server-side integration and does not change desktop code or shared client contracts.
