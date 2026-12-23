#!/usr/bin/env bash
set -Eeuo pipefail
umask 077
: "${BACKUP_DIR:=ops/backups}"
: "${MYSQL_CONTAINER:=smartstock-mysql-1}"
: "${MYSQL_DATABASE:=smartstock}"
: "${MYSQL_USER:=smartstock_app}"
: "${MYSQL_PASSWORD:?Set MYSQL_PASSWORD in the protected environment}"
: "${INVOICE_DIR:=/var/lib/docker/volumes/pbl-project_invoice-data/_data}"
: "${AGE_RECIPIENT:?Set AGE_RECIPIENT to the independent backup recipient key}"
: "${BACKUP_REMOTE:?Set BACKUP_REMOTE to an off-VM rclone destination}"
command -v age >/dev/null || { echo 'age is required' >&2; exit 1; }
command -v rclone >/dev/null || { echo 'rclone is required' >&2; exit 1; }
mkdir -p "$BACKUP_DIR"
timestamp=$(date -u +%Y%m%dT%H%M%SZ)
staging=$(mktemp -d)
trap 'rm -rf "$staging"' EXIT
docker exec "$MYSQL_CONTAINER" sh -c "mysqldump --single-transaction --routines --events --hex-blob -u\"$MYSQL_USER\" -p\"$MYSQL_PASSWORD\" \"$MYSQL_DATABASE\"" > "$staging/smartstock.sql"
gzip -c "$staging/smartstock.sql" > "$staging/smartstock.sql.gz"
tar -C "$INVOICE_DIR" -czf "$staging/invoices.tar.gz" .
age -r "$AGE_RECIPIENT" -o "$BACKUP_DIR/smartstock-$timestamp.sql.gz.age" "$staging/smartstock.sql.gz"
age -r "$AGE_RECIPIENT" -o "$BACKUP_DIR/invoices-$timestamp.tar.gz.age" "$staging/invoices.tar.gz"
printf '%s\n' "$timestamp" > "$BACKUP_DIR/$timestamp.complete"
rclone copy "$BACKUP_DIR/smartstock-$timestamp.sql.gz.age" "$BACKUP_REMOTE/" --immutable
rclone copy "$BACKUP_DIR/invoices-$timestamp.tar.gz.age" "$BACKUP_REMOTE/" --immutable
rclone copy "$BACKUP_DIR/$timestamp.complete" "$BACKUP_REMOTE/" --immutable
echo "Encrypted backup completed: $timestamp"
