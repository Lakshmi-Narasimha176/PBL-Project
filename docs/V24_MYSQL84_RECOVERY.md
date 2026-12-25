# V24 MySQL 8.4 migration compatibility and recovery

## What changed

V24 and V25 remain SQL migrations with their existing version, description, and Flyway type. They now conditionally add exact unique `(shop_id,id)` parent keys before declaring tenant-scoped foreign keys, and reuse existing tables/indexes instead of replacing them. V27 standardizes the legacy allocation/return foreign keys on those unique keys. It validates expected columns, checks for orphan rows, and stops on an unexpected constraint or conflicting index; it does not discard rows or disable MySQL foreign-key validation.

Keeping V24/V25 as SQL migrations matters for Flyway history. `repair` updates their changed checksums in place. Replacing them with Java migrations caused Flyway to record the old SQL migrations as deleted, so that approach was discarded.

## Before recovering an installation

1. Take and verify a restorable database backup. Run recovery during a maintenance window with application writes stopped.
2. Confirm the intended database, MySQL version, and Flyway history. Never run these commands against a production database without its approved backup and maintenance process.
3. Inspect every V24/V25-created table, index, constraint, and row count. Compare definitions to the release migrations. This recovery intentionally does not drop objects. If an existing object has an unexpected definition, a required column is missing, or the orphan checks find rows, stop and investigate that database before proceeding.
4. Preserve a copy of the current `flyway_schema_history` and record the allocation count and a query verifying each allocation still joins its sale item and inventory batch on `shop_id` plus ID.

## State A: Fresh schema at V23

Run the normal Flyway migration sequence. V24/V25 create exact unique parent keys before their FKs. V27 checks the resulting structures and rebuilds the named allocation/return FKs against exact unique keys. No `repair` is required for a fresh schema.

## State B: Failed old V24 on MySQL 8.4

The reproduced state has a failed V24 history row, V24's nonunique `ix_inventory_batches_shop_id` left behind, and no `sale_batch_allocations` table. MySQL DDL can persist despite Flyway marking the migration failed.

After the preflight above, deploy the corrected release migrations. Run `flyway repair` for the target schema to remove the failed V24 history entry, then run `flyway migrate`. The corrected V24 detects/reuses valid keys and safely leaves the legacy nonunique index in place; it does not assume the disposable failure state is clean. V25 creates the remaining tables and V27 verifies the definitions and relationships. Run `repair` and `migrate` again to verify idempotency. Confirm there is one successful V24 row, no failed V24 row, successful later migrations, and no Flyway `DELETED` rows.

Do not run `repair` before inspecting the partial DDL: Flyway's repair changes history metadata and does not undo migration DDL. If unexpected tables exist, compare their definitions and data first. The V27 migration fails safely on missing required columns, conflicting named indexes/constraints, or orphan rows; preserve that database and resolve the discrepancy before retrying.

## State C: Old V24/V25 already succeeded

Do not recreate the database or remove allocation rows. Deploy corrected V24/V25 and V27, then run `flyway validate` first. The expected V24/V25 checksum mismatch is explicit because their SQL files have been corrected while retaining their migration identities. After confirming versions/descriptions/types match the old release and the backup/preflight is satisfactory, run `flyway repair` to reconcile those checksums in place, then `flyway migrate` to apply V27. Verify the V24/V25 history rows remain SQL and successful, no rows were marked deleted, and the allocation count and parent relationships are unchanged. V27 checks for orphan relationships before rebuilding each FK and stops without deleting data if any exist.

An 8.0-to-8.4 server upgrade can retain old nonunique-parent FKs and emit deprecation warnings. V27 replaces these with standard unique-parent FKs after upgrade; it does not rely on the deprecated behavior for new constraints.

## Verification

Disposable MySQL 8.0.46 tests cover fresh V1–V27, successful V24–V26 old history with seeded allocation preservation and checksum repair, and repeat migrate/repair. Disposable MySQL 8.4.13 tests cover fresh V1–V27, the old partial V24 failure and recovery, and a representative V26 database physically upgraded from MySQL 8.0.46 with its old allocation history and legacy foreign keys. For every upgraded allocation fixture, the observed allocation count and the count joined to both parent rows were 1 before and after recovery.

Test logs are written outside the repository under `%LOCALAPPDATA%\SmartStockTest\logs`.
