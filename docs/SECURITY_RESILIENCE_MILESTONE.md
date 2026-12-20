# Security and resilience validation milestone

## Automated work in this checkout

- OWASP Dependency-Check is a required CI job for the resolved backend Maven dependency graph. It emits HTML and JSON reports and fails the job at CVSS 7 or higher. Configure the GitHub Actions `NVD_API_KEY` secret to keep NVD requests reliable. This scan does not replace npm/pip auditing.
- A local run of Dependency-Check 13.1.0 fetched the NVD record set but did not finish report generation during this pass. No vulnerability count or clean-scan result is claimed.
- Cross-shop coverage already spans authenticated product endpoints and opt-in MySQL integration suites for sales, returns, purchases, suppliers, reports, profiles, notifications, market/festival data, product queries, and invoice storage. It is representative route coverage, not every endpoint/input pair.
- Existing automated tests cover transaction rollback, return idempotency/replay and conflicting payloads, duplicate invoice prevention, AI HTTP errors, and provider HTTP 503 fallback.
- Added a scheduler regression test that runs after a transient AI failure and verifies the next invocation processes recommendations. This checks callback recovery in-process; it does not simulate a process restart or prove scheduler recovery in a deployed service.
- Added a local HTTP fixture test that toggles AGMARKNET from 503 to a valid response and verifies a later request imports a record. This is fixture-based provider recovery only; it is not a live-provider outage/recovery test.

## Previously completed limited coverage

The fixture-based backend restart and market-provider recovery scenario remains recorded as **completed limited coverage**. Its result must not be used as evidence that database, backend, AI-service, scheduler-after-restart, or live-provider outage scenarios have passed.

## External operational validation still required

- Identify the intended CEDA credential and rotate it at its issuer. The repo currently documents `DATA_GOV_IN_API_KEY` for Data.gov.in/AGMARKNET and contains no CEDA-named setting. Configure the replacement only in the owning production secret manager, then verify access without printing the value.
- Inspect production secret storage, service identities/read permissions, rotation procedure, recovery materials for the invoice encryption key, and safe configuration health reporting.
- Against deployed services, induce and recover from database, backend, and AI-service outages; interrupt requests and retry duplicate submissions; verify transaction idempotency and scheduler recovery across process restarts; induce a live provider outage and observe recovery/stale-data behavior.
- Record actual deployment identifiers, timestamps, observed responses, persistence checks, and recovery outcomes separately from unit/fixture results.

No production endpoint, secret manager, or deployment credentials are configured in this workspace, so these external checks are not claimed as completed. The previously passing MySQL 8.0.46 procurement suite and V24 work are outside this milestone and should not be repeated as part of it.
