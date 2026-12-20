# External provider and production validation

This checklist records work that requires an authorized provider account or a deployed environment. A checked item must include sanitized evidence in the table below; repository tests and mock HTTP fixtures do not satisfy these gates.

## Provider access and credential handling

- [ ] **Data.gov.in activation:** enable the AGMARKNET resource API for the configured resource UUID and confirm the account is allowed to call it.
- [ ] **Authenticated import:** store `DATA_GOV_IN_API_KEY` only in the production secret manager, run a real sync for an approved state, district and commodity, and retain the provider status, source record identity, date, unit and imported count without recording the key.
- [ ] **CEDA commercial use:** obtain written permission that covers this product and deployment, or document the selected commercial alternative, license, price and API terms.
- [ ] **Credential identification and rotation:** determine which historical credential was exposed from the incident or secret-scanning record. Do not infer that it was a CEDA token. Revoke it at the issuer, issue a replacement, and verify that no old value remains in source, CI variables, deployment settings, logs or backups.

The repository currently has a documented `DATA_GOV_IN_API_KEY` setting for Data.gov.in/AGMARKNET and no CEDA-named configuration. That finding does not identify the exposed credential; the incident record or secret-scanning alert is required before rotation can be marked complete.

## Production secret management

- [ ] Record the production secret-manager name, service identities, read permissions and audit-log location.
- [ ] Verify fresh values for `SMARTSTOCK_JWT_SECRET`, `INVOICE_ENCRYPTION_KEY`, `AI_SERVICE_TOKEN`, database credentials and any provider keys are injected at runtime and are absent from Git, images and deploy logs.
- [ ] Exercise the documented rotation procedure in a non-production slot, including the invoice-key recovery/re-encryption plan, then rotate production values with an owner and timestamp.
- [ ] Confirm health checks report configuration presence and key-length booleans only; they must never return secret material.

## Deployed-service recovery

- [ ] Capture deployment identifier, environment, timestamp and baseline health before each exercise.
- [ ] Stop and recover the database; verify application reconnect, request success, persisted writes and no partial transaction.
- [ ] Restart backend and AI services independently; verify in-flight failure behavior, retry/recovery, duplicate submission handling and transaction idempotency.
- [ ] Restart the scheduler host/process; verify missed work is safe to replay and exactly-once effects remain enforced.
- [ ] Deny or interrupt the live market provider, then restore it; verify temporary-unavailable status, stale-data handling, recovery import and duplicate suppression.
- [ ] Attach sanitized logs, request IDs, response codes, persistence checks and recovery timestamps for every scenario.

## Evidence log

| Check | Evidence location | Owner/date | Result |
|---|---|---|---|
| Data.gov.in activation and authenticated import |  |  | Pending |
| CEDA permission or commercial alternative |  |  | Pending |
| Exposed credential identified and rotated |  |  | Pending |
| Production secret management and rotation |  |  | Pending |
| Deployed database/backend/AI recovery |  |  | Pending |
| Scheduler restart recovery |  |  | Pending |
| Live-provider outage and recovery |  |  | Pending |

No item above is claimed as completed in this checkout because no provider account, incident record, secret manager, deployment target or production access was supplied.
