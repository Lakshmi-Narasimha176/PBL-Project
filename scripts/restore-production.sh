#!/usr/bin/env bash
set -Eeuo pipefail
umask 077
: "${AGE_IDENTITY:?Set AGE_IDENTITY to the protected age identity file}"
: "${MYSQL_CONTAINER:?Set MYSQL_CONTAINER to the temporary restore MySQL container}"
: "${MYSQL_DATABASE:=smartstock_restore_$(date -u +%Y%m%d%H%M%S)}"
: "${MYSQL_USER:=root}"
: "${MYSQL_PASSWORD:?Set MYSQL_PASSWORD in the protected environment}"
: "${INVOICE_RESTORE_DIR:?Set a new temporary invoice restore directory}"
: "${DB_BACKUP:?Set the .sql.gz.age backup path}"
: "${INVOICE_BACKUP:?Set the invoices .tar.gz.age backup path}"
case "$MYSQL_DATABASE" in
  ''|*[!A-Za-z0-9_]* ) echo 'MYSQL_DATABASE must contain only letters, numbers, and underscores' >&2; exit 1 ;;
esac
test ! -e "$INVOICE_RESTORE_DIR" || { echo 'Refusing to overwrite invoice restore directory' >&2; exit 1; }
mkdir -p "$INVOICE_RESTORE_DIR"
staging=$(mktemp -d)
trap 'rm -rf "$staging"' EXIT
age -d -i "$AGE_IDENTITY" -o "$staging/db.sql.gz" "$DB_BACKUP"
age -d -i "$AGE_IDENTITY" -o "$staging/invoices.tar.gz" "$INVOICE_BACKUP"
gzip -t "$staging/db.sql.gz"
tar -tzf "$staging/invoices.tar.gz" >/dev/null
docker exec "$MYSQL_CONTAINER" mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" -e "CREATE DATABASE \`$MYSQL_DATABASE\`;"
gunzip -c "$staging/db.sql.gz" | docker exec -i "$MYSQL_CONTAINER" mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE"
tar -xzf "$staging/invoices.tar.gz" -C "$INVOICE_RESTORE_DIR"
echo "Restore completed into database $MYSQL_DATABASE and $INVOICE_RESTORE_DIR"
