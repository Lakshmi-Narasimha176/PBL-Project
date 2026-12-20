package db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/** Standardizes legacy V24/V25 tenant FKs on explicit unique parent keys. */
public class V34__standardize_sale_allocation_foreign_keys extends BaseJavaMigration {
    @Override public Integer getChecksum() { return 2702026; }

    @Override public boolean canExecuteInTransaction() { return false; }

    @Override public void migrate(Context context) throws Exception {
        var connection = context.getConnection();
        // IF NOT EXISTS in the compatibility SQL preserves partial V24/V25 objects. Refuse
        // to bless an unrelated or truncated object as repaired; never drop its data.
        MigrationSupport.requireColumns(connection, "sale_items", "shop_id", "id");
        MigrationSupport.requireColumns(connection, "inventory_batches", "shop_id", "id");
        MigrationSupport.requireColumns(connection, "sale_batch_allocations", "id", "shop_id", "sale_item_id",
                "inventory_batch_id", "quantity", "unit_cost", "allocation_type");
        MigrationSupport.requireColumns(connection, "sale_returns", "id", "shop_id", "sale_id", "owner_id",
                "idempotency_key", "request_hash", "status", "reason");
        MigrationSupport.requireColumns(connection, "sale_return_items", "id", "shop_id", "sale_return_id",
                "sale_item_id", "requested_quantity", "approved_quantity");
        MigrationSupport.requireColumns(connection, "sale_return_allocations", "id", "shop_id", "sale_return_item_id",
                "source_sale_batch_allocation_id", "inventory_batch_id", "quantity", "disposition");
        MigrationSupport.requireColumns(connection, "refund_transactions", "id", "shop_id", "sale_return_id",
                "owner_id", "amount", "status", "idempotency_key");
        MigrationSupport.ensureUniqueIndex(connection, "sale_items", "uq_sale_items_shop_id", "shop_id", "id");
        MigrationSupport.ensureUniqueIndex(connection, "inventory_batches", "uq_inventory_batches_shop_id", "shop_id", "id");
        MigrationSupport.ensureUniqueIndex(connection, "sale_batch_allocations", "uq_sale_batch_allocations_shop_id", "shop_id", "id");

        MigrationSupport.ensureForeignKey(connection, "sale_batch_allocations", "fk_sale_batch_allocations_item",
                new String[]{"shop_id", "sale_item_id"}, "sale_items", new String[]{"shop_id", "id"}, true);
        MigrationSupport.ensureForeignKey(connection, "sale_batch_allocations", "fk_sale_batch_allocations_batch",
                new String[]{"shop_id", "inventory_batch_id"}, "inventory_batches", new String[]{"shop_id", "id"}, true);
        MigrationSupport.ensureReturnForeignKeys(connection, true);
    }
}

