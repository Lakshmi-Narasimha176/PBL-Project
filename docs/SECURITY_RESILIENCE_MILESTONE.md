# Security and resilience validation milestone

## Automated work in this checkout

- OWASP Dependency-Check is a required CI matrix job for the resolved `backend` and `desktop` Maven dependency graphs. It emits HTML, JSON, and SARIF reports as workflow artifacts and fails each matrix job at CVSS 7 or higher. The job requires the repository GitHub Actions secret `NVD_API_KEY` and passes it through `nvdApiKeyEnvironmentVariable` so the key is not placed on the Maven command line. This scan does not replace npm/pip auditing.
- To configure the secret: open the repository's Settings → Secrets and variables → Actions, choose **New repository secret**, set the name to `NVD_API_KEY`, and paste the NVD API key as the value. The workflow fails early with an actionable message if it is missing.
- Cross-shop coverage already spans authenticated product endpoints and opt-in MySQL integration suites for sales, returns, purchases, suppliers, reports, profiles, notifications, market/festival data, product queries, and invoice storage. It is representative route coverage, not every endpoint/input pair.
- Existing automated tests cover transaction rollback, return idempotency/replay and conflicting payloads, duplicate invoice prevention, AI HTTP errors, and provider HTTP 503 fallback.
- Added a scheduler regression test that runs after a transient AI failure and verifies the next invocation processes recommendations. This checks callback recovery in-process; it does not simulate a process restart or prove scheduler recovery in a deployed service.
- Added a local HTTP fixture test that toggles AGMARKNET from 503 to a valid response and verifies a later request imports a record. This is fixture-based provider recovery only; it is not a live-provider outage/recovery test.
- Added AI client tests for recovery through the same client instance after a 503 and for interrupted requests, including preservation of the Java interruption flag.
- Added an opt-in Testcontainers MySQL test that stops the database container, verifies an existing connection fails, restarts the container, and verifies a new connection succeeds. Run it with `SMARTSTOCK_RESILIENCE_CONTAINERS=true`; CI has a dedicated Docker-backed job for it.
- Added an opt-in MySQL integration test for two concurrent return submissions with the same idempotency key. Both callers must receive the same result and exactly one persisted refund transaction is allowed.

## Previously completed limited coverage

The fixture-based backend restart and market-provider recovery scenario remains recorded as **completed limited coverage**. Its result must not be used as evidence that database, backend, AI-service, scheduler-after-restart, or live-provider outage scenarios have passed.

## External operational validation still required

The detailed operator checklist and evidence template is in [`EXTERNAL_OPERATIONAL_VALIDATION.md`](EXTERNAL_OPERATIONAL_VALIDATION.md). It covers Data.gov.in activation, CEDA permission or replacement, identification of the actually exposed credential, production secret rotation, and deployed recovery exercises.

- Identify the intended CEDA credential and rotate it at its issuer. The repo currently documents `DATA_GOV_IN_API_KEY` for Data.gov.in/AGMARKNET and contains no CEDA-named setting. Configure the replacement only in the owning production secret manager, then verify access without printing the value.
- Inspect production secret storage, service identities/read permissions, rotation procedure, recovery materials for the invoice encryption key, and safe configuration health reporting.
- Against deployed services, induce and recover from database, backend, and AI-service outages; interrupt requests and retry duplicate submissions; verify transaction idempotency and scheduler recovery across process restarts; induce a live provider outage and observe recovery/stale-data behavior.
- The repository does not have credentials or a deployment target for those actions. The automated scheduler restart coverage is component reconstruction, not a process restart; the live-provider test remains blocked until an authorized provider and observation window are available.
- Record actual deployment identifiers, timestamps, observed responses, persistence checks, and recovery outcomes separately from unit/fixture results.

No production endpoint, secret manager, or deployment credentials are configured in this workspace, so these external checks are not claimed as completed. The previously passing MySQL 8.0.46 procurement suite and V24 work are outside this milestone and should not be repeated as part of it.
