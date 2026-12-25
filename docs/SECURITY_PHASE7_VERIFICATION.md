# Phase 7 security verification

Verification date: 2026-12-19.

## Results

- Tenant isolation: the focused MySQL integration run passed 28 tests with zero skips across fresh/upgrade migrations, sales, returns, purchases, suppliers, reports, shop profiles, notifications, market/festival data, product queries, invoice storage, and CORS. These tests exercise representative cross-shop reads and writes. They are not a proof that every possible endpoint/input combination is covered.
- Invoice upload and download: the focused invoice/CORS suite passed 6 tests with zero skips. It checks AES-GCM at-rest encryption and authenticated round-trip, missing key refusal, cross-shop upload/download lookups, greater-than-20-MB rejection, unsupported file content rejection, exact CORS origins, disabled credentialed CORS, and invalid wildcard/path/credential origins.
- Frontend dependencies: `npm audit --audit-level=moderate` reported zero vulnerabilities.
- Backend dependencies: Maven resolved the runtime dependency graph to 97 exact Maven package versions. OSV batch queries reported zero advisories. The OWASP Dependency-Check attempt did not complete because its NVD feed repeatedly retried. See the local OSV report at `backend/target/security-phase7-osv-report.json` and the scanned graph at `backend/target/security-phase7-dependency-tree.json`.
- Follow-up: OWASP Dependency-Check is configured as a required GitHub Actions matrix scan for both Maven modules (`backend` and `desktop`) with HTML/JSON/SARIF artifact output and a CVSS 7 failure threshold. The workflow requires the repository `NVD_API_KEY` secret and fails early when it is absent. A successful hosted Actions run is still required to claim the CI check itself as passed.
- JWT: access tokens use HS256, a 15-minute lifetime, a required issuer, and standard decoder validation for expiry and not-before claims. The signing key must be valid Base64 for at least 32 bytes. The backend is stateless and does not create server sessions. JWT secret values are not stored in source control.
- AI token: Spring and FastAPI accept `AI_SERVICE_TOKEN` from environment configuration. Configure matching nonempty values in production and restrict network access to the AI service.
- Invoice key: uploads fail closed if `INVOICE_ENCRYPTION_KEY` is absent or not Base64 for exactly 32 bytes. AES-GCM uses a fresh nonce per stored document. The key is read from process configuration and is not committed.

## Production key management status

The checked-in deployment readiness record says Render deployment has not started and this workspace has no Render account/service access. There is no production service or attached secret store available here to inspect. Therefore there are no production JWT or invoice keys whose rotation/access policy can be confirmed. Production key verification is not applicable until a deployment exists.

Before accepting production traffic, provision independent random values for `SMARTSTOCK_JWT_SECRET` (Base64 for at least 32 random bytes) and `INVOICE_ENCRYPTION_KEY` (Base64 for exactly 32 random bytes) in the deployment provider's secret manager. Provision a distinct shared `AI_SERVICE_TOKEN` for Spring and FastAPI. Restrict secret read permissions to the corresponding service identities, disable secret echo in CI/deploy logs, document rotation, and retain a protected recovery copy of the invoice key. Changing the invoice key requires a planned re-encryption migration for existing files. Verify configuration presence and decoded key lengths through deployment health checks that report booleans only, never secret contents.

## Scope limits

The automated cross-shop suite covers representative application paths, rather than a separate negative test for every route. No production deployment is available for live key-manager inspection or key-rotation testing. The OWASP NVD-backed scan did not finish in Phase 7; the independent OSV scan is the completed backend advisory result. See [`SECURITY_RESILIENCE_MILESTONE.md`](SECURITY_RESILIENCE_MILESTONE.md) for current automated and external validation scope. Fixture-based backend restart and market-provider recovery remain completed limited coverage, not proof of broader outage scenarios.
