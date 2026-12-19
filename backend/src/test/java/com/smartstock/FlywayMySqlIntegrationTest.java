package com.smartstock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

@EnabledIfEnvironmentVariable(named = "SMARTSTOCK_MYSQL_INTEGRATION", matches = "true")
@ActiveProfiles("mysql-test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
class FlywayMySqlIntegrationTest {
    private static final Set<String> EXPECTED_TABLES = Set.of(
            "flyway_schema_history",
            "shops",
            "shop_owners",
            "products",
            "suppliers",
            "purchases",
            "purchase_items",
            "sales",
            "sale_items",
            "stock_movements",
            "notifications",
            "inventory_batches",
            "festival_events",
            "festival_event_products",
            "market_prices",
            "invoice_documents",
            "supplier_product_quotes",
            "market_bulletins",
            "market_price_predictions",
            "market_sync_logs",
            "sale_item_cost_allocations",
            "sale_returns",
            "sale_return_items",
            "sale_return_batch_allocations",
            "refund_transactions",
            "quarantined_inventory");

    @Autowired
    private Flyway flyway;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void migrationRunsBeforeHibernateValidationAndCreatesTheSchema() {
        MigrationInfo currentMigration = flyway.info().current();
        assertNotNull(currentMigration);
        assertEquals("30", currentMigration.getVersion().getVersion());
        assertEquals(java.util.stream.IntStream.rangeClosed(1, 30).mapToObj(String::valueOf).toList(),
                java.util.Arrays.stream(flyway.info().applied())
                        .map(info -> info.getVersion().getVersion())
                        .toList());

        List<String> tableNames = jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema = DATABASE() AND table_name IN "
                        + "('flyway_schema_history', 'shops', 'products', 'suppliers', 'purchases', "
                        + "'shop_owners', 'purchase_items', 'sales', 'sale_items', 'stock_movements', "
                        + "'notifications', 'inventory_batches', 'festival_events', 'festival_event_products', "
                        + "'market_prices', 'invoice_documents', 'supplier_product_quotes', 'market_bulletins', "
                        + "'market_price_predictions', 'market_sync_logs', 'sale_item_cost_allocations', 'sale_returns', "
                        + "'sale_return_items', 'sale_return_batch_allocations', 'refund_transactions', 'quarantined_inventory')",
                String.class);

        Set<String> missingTables = new HashSet<>(EXPECTED_TABLES);
        missingTables.removeAll(tableNames);
        assertTrue(missingTables.isEmpty(), () -> "Missing migrated tables: " + missingTables);

        assertEquals("suggested_batch_number", jdbcTemplate.queryForObject(
                "SELECT column_name FROM information_schema.columns WHERE table_schema = DATABASE() "
                        + "AND table_name = 'purchase_items' AND column_name = 'suggested_batch_number'",
                String.class));
        assertEquals("suggested_expiry_date", jdbcTemplate.queryForObject(
                "SELECT column_name FROM information_schema.columns WHERE table_schema = DATABASE() "
                        + "AND table_name = 'purchase_items' AND column_name = 'suggested_expiry_date'",
                String.class));

        List<String> inventoryColumns = jdbcTemplate.queryForList(
                "SELECT CONCAT(table_name, '.', column_name) FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() AND "
                        + "((table_name = 'products' AND column_name IN "
                        + "('category', 'purchase_price', 'low_stock_threshold', 'active')) "
                        + "OR (table_name = 'stock_movements' AND column_name = 'reason'))",
                String.class);
        Set<String> missingColumns = new HashSet<>(Set.of(
                "products.category",
                "products.purchase_price",
                "products.low_stock_threshold",
                "products.active",
                "stock_movements.reason"));
        missingColumns.removeAll(inventoryColumns);
        assertTrue(missingColumns.isEmpty(), () -> "Missing migrated columns: " + missingColumns);

        List<String> salesColumns = jdbcTemplate.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_schema = DATABASE() "
                        + "AND table_name = 'sales' AND column_name IN "
                        + "('subtotal', 'discount_amount', 'tax_rate', 'tax_amount', 'payment_method')",
                String.class);
        assertEquals(Set.of("subtotal", "discount_amount", "tax_rate", "tax_amount", "payment_method"),
                Set.copyOf(salesColumns));

        List<String> saleItemCostColumns = jdbcTemplate.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_schema = DATABASE() "
                        + "AND table_name = 'sale_items' AND column_name IN ('unit_cost_at_sale', 'cost_of_goods_sold')",
                String.class);
        assertEquals(Set.of("unit_cost_at_sale", "cost_of_goods_sold"), Set.copyOf(saleItemCostColumns));

        List<String> registrationProfileColumns = jdbcTemplate.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_schema = DATABASE() "
                        + "AND table_name = 'shops' AND column_name IN ('email_address', 'full_address') "
                        + "ORDER BY column_name",
                String.class);
        assertEquals(List.of("email_address", "full_address"), registrationProfileColumns);

        List<String> purchaseColumns = jdbcTemplate.queryForList(
                "SELECT CONCAT(table_name, '.', column_name) FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() AND "
                        + "((table_name = 'purchases' AND column_name IN "
                        + "('status', 'invoice_number', 'invoice_date', 'payment_status', 'payment_method', "
                        + "'notes', 'subtotal', 'discount_amount', 'tax_amount', 'additional_charges')) "
                        + "OR (table_name = 'purchase_items' AND column_name IN "
                        + "('received_quantity', 'discount_amount', 'tax_rate', 'tax_amount')))",
                String.class);
        assertEquals(Set.of(
                        "purchases.status",
                        "purchases.invoice_number",
                        "purchases.invoice_date",
                        "purchases.payment_status",
                        "purchases.payment_method",
                        "purchases.notes",
                        "purchases.subtotal",
                        "purchases.discount_amount",
                        "purchases.tax_amount",
                        "purchases.additional_charges",
                        "purchase_items.received_quantity",
                        "purchase_items.discount_amount",
                        "purchase_items.tax_rate",
                        "purchase_items.tax_amount"),
                Set.copyOf(purchaseColumns));

        List<String> notificationColumns = jdbcTemplate.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_schema = DATABASE() "
                        + "AND table_name = 'notifications'",
                String.class);
        assertEquals(Set.of("id", "shop_id", "notification_type", "title", "message", "severity",
                        "related_entity_type", "related_entity_id", "deduplication_key", "created_at", "read_at",
                        "resolved_at"), Set.copyOf(notificationColumns));

        List<String> notificationIndexes = jdbcTemplate.queryForList(
                "SELECT DISTINCT index_name FROM information_schema.statistics WHERE table_schema = DATABASE() "
                        + "AND table_name = 'notifications'",
                String.class);
        assertTrue(notificationIndexes.containsAll(List.of("PRIMARY", "ix_notifications_shop_created",
                "ix_notifications_shop_unread", "uq_notifications_shop_dedupe")));

        List<String> notificationForeignKeys = jdbcTemplate.queryForList(
                "SELECT constraint_name FROM information_schema.table_constraints WHERE table_schema = DATABASE() "
                        + "AND table_name = 'notifications' AND constraint_type = 'FOREIGN KEY'",
                String.class);
        assertTrue(notificationForeignKeys.contains("fk_notifications_shop"));

        List<String> batchColumns = jdbcTemplate.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_schema = DATABASE() "
                        + "AND table_name = 'inventory_batches'",
                String.class);
        assertEquals(Set.of("id", "shop_id", "product_id", "purchase_item_id", "batch_number", "expiry_date",
                "quantity", "created_at", "unit_cost"), Set.copyOf(batchColumns));
        List<String> batchIndexes = jdbcTemplate.queryForList(
                "SELECT DISTINCT index_name FROM information_schema.statistics WHERE table_schema = DATABASE() "
                        + "AND table_name = 'inventory_batches'",
                String.class);
        assertTrue(batchIndexes.containsAll(List.of("PRIMARY", "ix_inventory_batches_shop_expiry",
                "ix_inventory_batches_shop_product", "uq_inventory_batches_purchase_line")));

        assertEquals(Set.of("market_area", "timezone", "latitude", "longitude"), Set.copyOf(jdbcTemplate.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='shops' "
                        + "AND column_name IN ('market_area','timezone','latitude','longitude')", String.class)));
        assertEquals(Set.of("shop_id", "name", "start_date", "end_date", "demand_uplift", "notes"), Set.copyOf(jdbcTemplate.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='festival_events' "
                        + "AND column_name IN ('shop_id','name','start_date','end_date','demand_uplift','notes')", String.class)));

        List<String> shopProfileColumns = jdbcTemplate.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_schema = DATABASE() "
                        + "AND table_name = 'shops' AND column_name IN "
                        + "('shop_category', 'phone_number', 'city', 'state', 'pin_code')",
                String.class);
        assertEquals(Set.of("shop_category", "phone_number", "city", "state", "pin_code"),
                Set.copyOf(shopProfileColumns));
        assertEquals(Set.of("source_name", "source_key"), Set.copyOf(jdbcTemplate.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_schema = DATABASE() "
                        + "AND table_name = 'festival_events' AND column_name IN ('source_name', 'source_key')",
                String.class)));
        assertEquals(Set.of("date_confidence"), Set.copyOf(jdbcTemplate.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_schema = DATABASE() "
                        + "AND table_name = 'festival_events' AND column_name = 'date_confidence'", String.class)));

        assertEquals(Set.of("returned_quantity"), Set.copyOf(jdbcTemplate.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_schema = DATABASE() "
                        + "AND table_name = 'sale_items' AND column_name = 'returned_quantity'", String.class)));
        assertEquals(Set.of("sale_returns", "sale_return_items", "sale_return_batch_allocations",
                        "refund_transactions", "quarantined_inventory"),
                Set.copyOf(jdbcTemplate.queryForList(
                        "SELECT table_name FROM information_schema.tables WHERE table_schema = DATABASE() "
                                + "AND table_name IN ('sale_returns', 'sale_return_items', 'sale_return_batch_allocations', "
                                + "'refund_transactions', 'quarantined_inventory')", String.class)));
        List<String> tenantForeignKeys = jdbcTemplate.queryForList(
                "SELECT constraint_name FROM information_schema.table_constraints WHERE table_schema = DATABASE() "
                        + "AND constraint_type = 'FOREIGN KEY' AND constraint_name IN "
                        + "('fk_sale_returns_owner_tenant', 'fk_refund_tx_owner_tenant', "
                        + "'fk_return_batch_alloc_sale_alloc_tenant', 'fk_quarantined_batch')", String.class);
        assertTrue(tenantForeignKeys.containsAll(List.of("fk_sale_returns_owner_tenant", "fk_refund_tx_owner_tenant",
                "fk_return_batch_alloc_sale_alloc_tenant", "fk_quarantined_batch")));
        List<String> returnIndexes = jdbcTemplate.queryForList(
                "SELECT DISTINCT index_name FROM information_schema.statistics WHERE table_schema = DATABASE() "
                        + "AND ((table_name = 'refund_transactions' AND index_name = 'uq_refund_tx_shop_return') "
                        + "OR (table_name = 'sale_return_batch_allocations' AND index_name = 'uq_return_batch_alloc_original_lot'))",
                String.class);
        assertTrue(returnIndexes.containsAll(List.of("uq_refund_tx_shop_return", "uq_return_batch_alloc_original_lot")));
        assertTrue(jdbcTemplate.queryForList(
                "SELECT constraint_name FROM information_schema.table_constraints WHERE table_schema = DATABASE() "
                        + "AND constraint_type = 'CHECK' AND constraint_name IN "
                        + "('chk_sale_return_item_totals', 'chk_return_items_disposition_qty', 'chk_quarantined_unit_cost')",
                String.class).containsAll(List.of("chk_sale_return_item_totals", "chk_return_items_disposition_qty",
                        "chk_quarantined_unit_cost")));
    }
}
