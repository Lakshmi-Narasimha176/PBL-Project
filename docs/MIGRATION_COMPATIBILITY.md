# Migration compatibility

The integration branch keeps the mainline Flyway history V1 through V29 unchanged. V29 removes the retired `market_price_predictions` table. Existing environments must not rename or edit an already-applied migration.

Release functionality that used duplicate V22 through V26 numbers is reconciled into new forward-only migrations:

- V30 adds festival source provenance columns.
- V31 creates tenant-scoped sale batch allocations.
- V32 adds return-service compatibility columns and the tenant-scoped sale return allocation ledger.
- V33 adds purchase-line lot suggestions.
- V34 repairs legacy allocation foreign keys with a Java migration.

Fresh databases apply V1 through V34 in order. Upgrade databases retain their recorded V1 through V29 checksums and receive only V30 onward. The legacy migration compatibility tests continue to apply the former release V24/V25/V26 scripts to isolated schemas and verify cross-shop foreign-key rejection before the reconciled migrations are exercised.

The migrations are intentionally forward-only. If an environment contains a partially applied duplicate release history, back it up and repair the Flyway history through the normal operator process before running V30; the application does not silently delete or rewrite applied history.
