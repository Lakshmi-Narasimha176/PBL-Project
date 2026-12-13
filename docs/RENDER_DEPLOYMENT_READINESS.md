# Render deployment readiness

## Status

The repository is connected to GitHub, but Render deployment has not been started. Container build files are prepared for Spring Boot and FastAPI. There is no `render.yaml` or Render account/service access in this workspace, and no app display name or icon has been supplied yet. The user asked to defer deployment until those brand details are provided.

The current free-tier requirement cannot be met safely on Render for this application. Render Free web services sleep after 15 minutes of inactivity and have ephemeral filesystems; Free Postgres is limited to 1 GB and expires after 30 days. The application requires MySQL and durable encrypted invoice files. Render persistent disks and always-on compute are paid. Do not create production services until the account owner has reviewed the current Render estimate and selected an allowed spend limit. See [Render free deployment limits](https://render.com/docs/free), [persistent disks](https://render.com/docs/disks), and [pricing](https://render.com/pricing).

## Proposed Render service layout

| Service | Render type | Required settings |
|---|---|---|
| React | Static Site | Root `frontend`; build `npm ci && npm run build`; publish `dist`; set `VITE_API_BASE_URL=https://<backend-host>/api/v1`. |
| Spring Boot | Docker Web Service | Repository root as build context, Dockerfile `backend/Dockerfile`; bind `0.0.0.0:$PORT`; health check `/api/v1/health`; attach a paid persistent disk at `/var/data/smartstock`; mount invoice files at `/var/data/smartstock/invoices`. |
| FastAPI | Docker Web Service | Root directory `ai-service`, Dockerfile `Dockerfile`; start Uvicorn on `0.0.0.0:$PORT`; health check `/health`; restrict access to the Spring service where possible. |
| MySQL 8 | Private Docker Service | Run a supported MySQL 8 image on private networking; attach a paid persistent disk at `/var/lib/mysql`; expose no public port; use regular logical backups and tested restores. |

Render does not provide a managed MySQL service in its current service list. A custom MySQL service with a disk is therefore needed to keep the existing Spring/JPA/Flyway MySQL integration. Render disk snapshots must not be used to restore a custom database; restore from verified logical backups instead. The proposed MySQL arrangement, always-on API services, and invoice disk are paid resources.

## Environment variable inventory

Configure secret values in Render's private service environment UI, never in Git or a `render.yaml` literal.

| Service | Variable | Value/source |
|---|---|---|
| Spring Boot | `DB_URL` | `jdbc:mysql://<private-mysql-host>:3306/smartstock?serverTimezone=UTC` (enable TLS if supported by the private DB configuration). |
| Spring Boot | `DB_USERNAME`, `DB_PASSWORD` | Unique least-privilege MySQL application account. |
| Spring Boot | `SMARTSTOCK_JWT_SECRET` | Fresh Base64 secret decoding to at least 32 random bytes. |
| Spring Boot | `SMARTSTOCK_CORS_ALLOWED_ORIGINS` | Exact React origin, e.g. `https://<chosen-frontend-host>`; no wildcard or path. |
| Spring Boot | `INVOICE_STORAGE_DIRECTORY` | `/var/data/smartstock/invoices` on its attached persistent disk. |
| Spring Boot | `INVOICE_ENCRYPTION_KEY` | Fresh Base64 value decoding to exactly 32 random bytes; securely retain a recovery copy. |
| Spring Boot | `AI_SERVICE_URL` | Private FastAPI URL reachable from Spring Boot. |
| Spring Boot | `PORT` | Supplied by Render; Spring configuration now reads this before `SERVER_PORT`. |
| React | `VITE_API_BASE_URL` | Public Spring Boot base URL ending in `/api/v1`; this is build-time configuration, not a secret. |
| FastAPI | `PORT` | Supplied by Render and passed to Uvicorn's bind port. |
| MySQL | `MYSQL_DATABASE`, `MYSQL_USER`, `MYSQL_PASSWORD`, `MYSQL_ROOT_PASSWORD` | Fresh service-specific values; root access must not be used by Spring Boot. |

Optional market-data integration may use `DATA_GOV_IN_API_KEY` on Spring Boot. It is not required for startup. No JWT, database, or invoice key should be copied from development/test environments.

## Checks required before deployment

1. Provide the final app name and icon, then select a public React hostname so the exact CORS origin and frontend API URL can be set.
2. Confirm an adult account owner can connect the GitHub repository to Render and review the service plan and monthly estimate. Do not add a payment method or deploy paid resources without that account owner's decision.
3. Build and push a Render Blueprint only after selecting the final public hostname and confirming the paid resource design and supported plans. Container build files are in `backend/Dockerfile` and `ai-service/Dockerfile`; `.dockerignore` excludes local configuration and build artifacts.
4. Provision MySQL privately with its persistent disk and test backups before starting Spring Boot. Flyway runs at Spring Boot startup; inspect migration history and health before any real shop data is entered.
5. Verify invoice encryption and persistence through restart/redeploy, then test logical database backup and restoration into a separate schema.
6. Smoke test auth, product, purchase receipt, sale/FEFO, invoice duplicate rejection/download, AI Insights, and tenant isolation against the deployed services.

Until these steps run against actual Render services, migration, backup/restore, and production smoke-test status is **not verified**.
