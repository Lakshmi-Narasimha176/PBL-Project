# SmartStock zero-monthly-cost deployment plan

> **Provider update:** This earlier OCI-only plan is retained as history. The current provider request is Render; use [`RENDER_DEPLOYMENT_READINESS.md`](RENDER_DEPLOYMENT_READINESS.md) for the active service and environment review. Render's free plans do not meet this app's MySQL and persistent invoice-storage requirements.

## Selected hosting

Use only Oracle Cloud Infrastructure (OCI) Always Free eligible resources, with a small Ubuntu ARM64 VM in the account's home region. Run Caddy, the React static site, Spring Boot, FastAPI and MySQL 8 on this one VM. Put MySQL's data directory and encrypted invoice files on persistent OCI block storage. Store encrypted backup bundles in a private OCI Object Storage bucket. Use a free DuckDNS hostname and Caddy's automatic Let's Encrypt HTTPS certificate. Serve the React site and `/api/v1` under the same hostname so the browser uses same-origin requests; keep Spring and FastAPI bound to loopback.

This layout avoids expired trial-only services and paid compute. OCI publishes Always Free limits of 1,500 A1 OCPU-hours and 9,000 GB-hours monthly (equivalent to 2 OCPUs and 12 GB if kept running all month), 200 GB combined block-volume capacity and 20 GB object storage. Resource availability depends on region capacity and account limits. Use only resources explicitly labeled Always Free; do not upgrade the tenancy, use trial-only resources, or provision beyond free limits. [OCI Always Free resources](https://docs.oracle.com/en-us/iaas/Content/FreeTier/freetier_topic-Always_Free_Resources.htm), [OCI Free Tier](https://www.oracle.com/cloud/free/)

OCI signup requires payment-card verification. Oracle says this can place a temporary authorization hold which is removed and is not an actual charge. Since the project owner is under 18, an adult parent/guardian must handle cloud signup and billing settings; do not send card details or cloud passwords in chat. [Oracle Free Tier FAQ](https://www.oracle.com/cloud/free/faq/)

This is a small, single-machine deployment, not a high-availability or SLA-backed production service. A VM, its disk, or the provider account can become unavailable. Keep independent backups and continue using this only for non-critical data unless a paid resilient environment becomes available. Oracle Always Free Compute and MySQL do not include an SLA; Always Free MySQL also lacks point-in-time recovery and manual service backups, so this plan uses verified logical MySQL dumps. [OCI MySQL Always Free limits](https://docs.oracle.com/en-us/iaas/mysql-database/doc/features-mysql-heatwave-service.html)

## Free-tier service map

| Task | Selected service/configuration | Cost constraint |
|---|---|---|
| React, Spring Boot, FastAPI | Same OCI A1 VM; React built to static assets, Spring and FastAPI as systemd services | Use at most the Always Free 2 OCPU / 12 GB continuous allocation. |
| MySQL | MySQL 8 bound only to `127.0.0.1:3306` on the VM | Persistent data directory on the OCI volume; no public database listener. |
| HTTPS | DuckDNS subdomain plus Caddy automatic ACME certificate | No paid domain or certificate. Keep TCP 80/443 reachable for certificate issuance/renewal. |
| CORS | Exact `https://<chosen-hostname>` origin | No wildcard; app and API share one origin. |
| Secrets | Fresh random production JWT, database, invoice and AI-service token values in root-owned environment files; keep `/etc/smartstock/backend.env` at mode `0600` and `/etc/smartstock/ai.env` at mode `0640` with group `smartstock` | No values copied from local/test `.env` files, GitHub, or committed examples. The identical non-empty `AI_SERVICE_TOKEN` must be present in backend.env and ai.env. Keep a protected offline recovery copy of the invoice key. |
| Invoice storage | `/srv/smartstock-data/invoices` on a persistent block volume | Keep application-level AES invoice encryption enabled; restrict directory ownership and permissions. |
| Backups | Encrypted MySQL + invoice bundle in a private OCI Object Storage bucket | Keep each backup below the Always Free storage quota; configure quota alerts and prune only known old backup objects. |

The exact hostname is not chosen yet. Replace `smartstock.example.duckdns.org` in [`deploy/free-tier/Caddyfile`](../deploy/free-tier/Caddyfile) and the CORS origin in the server's private environment file with the exact DuckDNS hostname selected by the owner. The committed environment example deliberately contains placeholders.

## Ordered deployment checklist

1. **Create the account and free resources.** An adult/guardian creates an OCI Free Tier account and selects a home region near the shop. Do not upgrade to Pay As You Go. Create only the Always Free A1 VM (maximum 2 OCPU / 12 GB), its Always Free boot/block volume allocation and a private Always Free object-storage bucket. If the selected region lacks capacity, stop rather than creating paid resources.
2. **Provision MySQL 8.** Install MySQL 8 on the VM; bind it to loopback; create a `smartstock` schema and a unique least-privilege application user. Keep SSH, HTTP and HTTPS as the only public inbound ports. The database and backend must not be internet accessible.
3. **Configure secrets and HTTPS.** Generate a unique strong DB password, Base64 JWT key (at least 32 random bytes) and Base64 invoice key (exactly 32 random bytes) on the VM. Put them in a root-owned mode-0600 environment file. Do not use test secrets. Register a DuckDNS hostname pointing to the VM and enable Caddy HTTPS.
4. **Set exact CORS.** Set `SMARTSTOCK_CORS_ALLOWED_ORIGINS` to exactly `https://<chosen DuckDNS hostname>`; use no wildcard, path, or trailing route. `SERVER_ADDRESS=127.0.0.1` keeps the Spring API behind Caddy.
5. **Set up persistent invoices.** Mount the persistent volume at `/srv/smartstock-data`, create `/srv/smartstock-data/invoices` owned by the `smartstock` service user with restrictive permissions, and set `INVOICE_STORAGE_DIRECTORY` to that path.
6. **Deploy and migrate.** Build the React bundle, Java package and Python environment from this repository. Install the provided systemd units and Caddy configuration. Configure DB/JWT/invoice/AI environment variables outside Git. Start MySQL, FastAPI, then Spring Boot. Spring Flyway migrations run at backend startup; verify the migration history and application health before allowing owner traffic.
7. **Backup and restore test.** Before live use, prepare and review an operator-controlled backup procedure that creates an encrypted logical MySQL dump plus invoice archive in the private bucket. No backup automation is included in this repository yet. Download one test backup, verify its checksum, restore MySQL into a separate `smartstock_restore` schema, restore invoice files to a temporary directory, and verify row/file counts. Do not drop or overwrite the live production schema as part of the rehearsal.
8. **Smoke test.** Verify HTTPS, login, product create/read, purchase receipt/stock increase, sale/FEFO/stock decrease, invoice upload/duplicate rejection/download, AI Insights, and a second-shop isolation check. Record results separately from local tests.

## Prepared files

- `deploy/free-tier/Caddyfile`: HTTPS static frontend and API reverse proxy template.
- `deploy/free-tier/smartstock-api.service`: hardened loopback Spring service unit.
- `deploy/free-tier/smartstock-ai.service`: loopback FastAPI service unit.
- `deploy/free-tier/backend.env.example`: safe placeholders only.
- `deploy/free-tier/ai.env.example`: safe placeholder for the FastAPI service token file.
- Backend configuration accepts `SERVER_ADDRESS` so API traffic can be limited to loopback.

## Current blockers and completion state

- No OCI account exists for this project, so MySQL/VM/storage resources cannot be provisioned or tested yet.
- An adult/guardian must complete OCI account verification. Oracle may place a temporary card authorization hold; Oracle describes it as not a charge. Do not share payment or login details in chat.
- A free DuckDNS hostname has not been selected; therefore Caddy's example hostname and backend CORS origin remain placeholders.
- Cloud deployment, real production migrations, remote backup/restore, and production smoke tests remain **not executed**. Local integration tests do not count as production evidence.
- Public cloud free tiers have no operational availability guarantee. If “production” means always-available business-critical service, the entirely-free constraint conflicts with that requirement.
