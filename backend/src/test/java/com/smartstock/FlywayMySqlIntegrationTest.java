package com.smartstock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Value;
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
            "market_bulletins",
            "market_price_predictions",
            "market_sync_logs",
            "invoice_documents",
            "supplier_product_quotes",
            "sale_batch_allocations");

    @Autowired
    private Flyway flyway;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Value("${spring.datasource.url}")
    private String datasourceUrl;

    @Value("${spring.datasource.username}")
    private String datasourceUsername;

    @Value("${spring.datasource.password}")
    private String datasourcePassword;

    @Test
    void migrationRunsBeforeHibernateValidationAndCreatesTheSchema() {
        MigrationInfo currentMigration = flyway.info().current();
        assertNotNull(currentMigration);
        assertEquals("27", currentMigration.getVersion().getVersion());
        assertEquals(java.util.stream.IntStream.rangeClosed(1, 27).mapToObj(String::valueOf).toList(),
                java.util.Arrays.stream(flyway.info().applied())
                        .map(info -> info.getVersion().getVersion())
                        .toList());

        List<String> tableNames = jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema = DATABASE() AND table_name IN "
                        + "('flyway_schema_history', 'shops', 'products', 'suppliers', 'purchases', "
                        + "'shop_owners', 'purchase_items', 'sales', 'sale_items', 'stock_movements', "
                        + "'notifications', 'inventory_batches', 'festival_events', 'festival_event_products', "
                        + "'market_prices', 'market_bulletins', 'market_price_predictions', 'market_sync_logs', "
                        + "'invoice_documents', 'supplier_product_quotes', 'sale_batch_allocations')",
                String.class);

        Set<String> missingTables = new HashSet<>(EXPECTED_TABLES);
        missingTables.removeAll(tableNames);
        assertTrue(missingTables.isEmpty(), () -> "Missing migrated tables: " + missingTables);

        assertEquals(Set.of("sale_returns", "sale_return_items", "sale_return_allocations", "refund_transactions"),
                Set.copyOf(jdbcTemplate.queryForList("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema = DATABASE() AND table_name IN "
                        + "('sale_returns', 'sale_return_items', 'sale_return_allocations', 'refund_transactions')", String.class)));

        Set<String> marketIntelligenceColumns = Set.copyOf(jdbcTemplate.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_schema = DATABASE() "
                        + "AND table_name = 'market_prices' AND column_name IN "
                        + "('min_price', 'max_price', 'arrival_quantity', 'arrival_unit', 'product_type', 'brand', 'pack_size')",
                String.class));
        assertEquals(Set.of("min_price", "max_price", "arrival_quantity", "arrival_unit", "product_type", "brand", "pack_size"),
                marketIntelligenceColumns);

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
                        + "AND table_name = 'sale_items' AND column_name = 'unit_cost_at_sale'",
                String.class);
        assertEquals(List.of("unit_cost_at_sale"), saleItemCostColumns);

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
                        + "'notes', 'subtotal', 'discount_amount', 'tax_amount', 'additional_charges', 'ordered_at', 'received_at')) "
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
                        "purchases.ordered_at",
                        "purchases.received_at",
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
                "quantity", "unit_cost", "created_at"), Set.copyOf(batchColumns));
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

        Set<String> allocationColumns = Set.copyOf(jdbcTemplate.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_schema = DATABASE() "
                        + "AND table_name = 'sale_batch_allocations'",
                String.class));
        assertEquals(Set.of("id", "shop_id", "sale_item_id", "inventory_batch_id", "quantity", "unit_cost",
                "allocation_type", "created_at"), allocationColumns);
    }

    @Test
    void aV23DatabaseUpgradesThroughV27() throws SQLException {
        String v23Url = datasourceUrl.replace("/smartstock_test?", "/smartstock_v23?");
        assertNotEquals(datasourceUrl, v23Url, "test profile must point at the isolated smartstock_test schema");

        String adminUrl = v23Url.substring(0, v23Url.indexOf("/smartstock_v23?")) + "/?";
        try (var connection = DriverManager.getConnection(adminUrl, datasourceUsername, datasourcePassword);
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE IF NOT EXISTS smartstock_v23 CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
        }

        // This is a dedicated, separately provisioned integration schema. Reset only this test schema
        // so the V23 -> V24 path remains repeatable when the same MySQL container is reused.
        Flyway.configure()
                .dataSource(v23Url, datasourceUsername, datasourcePassword)
                .locations("classpath:db/migration")
                .cleanDisabled(false)
                .load()
                .clean();

        Flyway v23 = Flyway.configure()
                .dataSource(v23Url, datasourceUsername, datasourcePassword)
                .locations("classpath:db/migration")
                .target(MigrationVersion.fromVersion("23"))
                .load();
        v23.migrate();
        assertEquals("23", v23.info().current().getVersion().getVersion());

        Flyway upgrade = Flyway.configure()
                .dataSource(v23Url, datasourceUsername, datasourcePassword)
                .locations("classpath:db/migration")
                .target(MigrationVersion.fromVersion("27"))
                .load();
        upgrade.migrate();
        assertEquals("27", upgrade.info().current().getVersion().getVersion());

        JdbcTemplate v23Jdbc = new JdbcTemplate(new org.springframework.jdbc.datasource.DriverManagerDataSource(
                v23Url, datasourceUsername, datasourcePassword));
        assertEquals(1, v23Jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() "
                        + "AND table_name = 'inventory_batches' AND column_name = 'unit_cost'", Integer.class));
        assertEquals(1, v23Jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() "
                        + "AND table_name = 'sale_batch_allocations'", Integer.class));
    }
}
