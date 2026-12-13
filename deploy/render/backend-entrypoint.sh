#!/bin/sh
set -eu

invoice_dir="${INVOICE_STORAGE_DIRECTORY:-/var/data/smartstock/invoices}"
mkdir -p "$invoice_dir"
chown -R smartstock:smartstock /var/data/smartstock

exec gosu smartstock java \
  -XX:InitialRAMPercentage=15 \
  -XX:MaxRAMPercentage=65 \
  -jar /app/smartstock-backend.jar \
  --server.port="${PORT:-8080}"
