# Production operations

## Provisioning

1. Run `scripts/New-ProductionSecrets.ps1 -CorsOrigin https://app.example.com` on the deployment host. It generates fresh 256-bit JWT, invoice-encryption, DB, and Flyway credentials and restricts the file to the current user.
2. Set `MYSQL_ROOT_PASSWORD` outside Git through the secret manager or protected process environment.
3. Build and publish the ARM64 images, then start `docker-compose.production.yml` with the protected environment file. Run the MySQL initialization SQL once; the runtime account has DML only and Flyway uses the separate migrator account.
4. Put TLS/reverse-proxy termination in front of backend port 8080 and set `SMARTSTOCK_CORS_ALLOWED_ORIGINS` to the exact HTTPS frontend origin. Wildcards, paths, credentials, and HTTP production origins are rejected by the application.

MySQL and FastAPI are on the `internal` Docker network and have no host-published ports. The backend is bound to loopback for the reverse proxy. Do not expose Docker's MySQL or FastAPI ports through cloud security groups.

## Backup

Install `age` and `rclone` on a separate backup worker. Configure an age recipient and an independent remote destination, then schedule:

```bash
BACKUP_REMOTE=s3-prod:smartstock-backups \
AGE_RECIPIENT='age1...' \
MYSQL_PASSWORD='from-secret-manager' \
./scripts/backup-production.sh
```

For a Linux VM, install the supplied systemd units and protected environment template:

```bash
sudo install -m 0644 ops/backup/smartstock-backup.service /etc/systemd/system/
sudo install -m 0644 ops/backup/smartstock-backup.timer /etc/systemd/system/
sudo install -d -m 0750 /etc/smartstock
sudo install -m 0600 ops/backup/backup.env.example /etc/smartstock/backup.env
# Replace every placeholder in /etc/smartstock/backup.env using the secret manager.
sudo systemctl daemon-reload
sudo systemctl enable --now smartstock-backup.timer
systemctl list-timers smartstock-backup.timer
```

The job creates encrypted database and invoice archives, uploads them to the independent remote, and writes a completion marker only after both uploads succeed. Retain multiple generations according to the business policy and monitor the marker/upload logs. The backup worker and remote must not be the production VM's local disk or Docker volume.

## Restore drill

Restore only into a separate temporary MySQL instance and empty invoice directory:

```bash
AGE_IDENTITY=/secure/backup.agekey \
MYSQL_CONTAINER=smartstock-restore-mysql \
MYSQL_PASSWORD='temporary-root-password' \
INVOICE_RESTORE_DIR=/srv/restore/invoices-$(date +%F) \
DB_BACKUP=/secure/smartstock-<timestamp>.sql.gz.age \
INVOICE_BACKUP=/secure/invoices-<timestamp>.tar.gz.age \
./scripts/restore-production.sh
```

Verify the restored Flyway version, row counts, invoice decryption/download through a temporary backend, and representative billing/procurement/AI workflows. Record the timestamp, backup marker, restored schema, checks performed, and any deviations. Never restore over production in place.

## Secret verification

Before release, run `git grep` for secret values, inspect image history/configuration, and search application logs for `PASSWORD`, `JWT_SECRET`, `INVOICE_ENCRYPTION_KEY`, and key material. Production secrets must exist only in the secret manager/protected environment file and must never be passed as Dockerfile `ARG`, committed, or printed.
