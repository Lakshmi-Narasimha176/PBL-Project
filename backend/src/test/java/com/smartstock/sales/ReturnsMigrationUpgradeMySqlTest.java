package com.smartstock.sales;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * Creates an isolated throwaway schema, migrates it to V24, seeds legacy lot-cost
 * history, and upgrades through the return/refund migrations. Requires a test MySQL
 * account allowed to CREATE and DROP a database.
 */
@EnabledIfEnvironmentVariable(named = "SMARTSTOCK_MYSQL_MIGRATION_UPGRADE", matches = "true")
class ReturnsMigrationUpgradeMySqlTest {
    @Test
    void upgradesFromV24ThroughCurrentWithoutChangingExistingSaleCostAllocations() throws Exception {
        String host = requiredEnv("SMARTSTOCK_MIGRATION_TEST_HOST");
        String port = System.getenv().getOrDefault("SMARTSTOCK_MIGRATION_TEST_PORT", "3306");
        String username = requiredEnv("SMARTSTOCK_MIGRATION_TEST_USERNAME");
        String password = requiredEnv("SMARTSTOCK_MIGRATION_TEST_PASSWORD");
        String schema = "smartstock_return_upgrade_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String serverUrl = "jdbc:mysql://" + host + ":" + port + "/?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";
        String schemaUrl = "jdbc:mysql://" + host + ":" + port + "/" + schema
                + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";

        try (Connection connection = DriverManager.getConnection(serverUrl, username, password);
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE `" + schema + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
        }

        try {
            Flyway.configure().dataSource(schemaUrl, username, password)
                    .locations("classpath:db/migration").target("24").load().migrate();

            DriverManagerDataSource dataSource = new DriverManagerDataSource(schemaUrl, username, password);
            JdbcTemplate jdbc = new JdbcTemplate(dataSource);
            jdbc.update("INSERT INTO shops (id, name, location) VALUES (1, 'Migration Test', 'Test Locality')");
            jdbc.update("INSERT INTO products (id, shop_id, name, sku, unit, selling_price) "
                    + "VALUES (1, 1, 'Test Product', 'MIG-1', 'kg', 20.0000)");
            jdbc.update("INSERT INTO sales (id, shop_id, sold_at, total_amount, subtotal, discount_amount, tax_rate, tax_amount) "
                    + "VALUES (1, 1, CURRENT_TIMESTAMP(6), 20.0000, 20.0000, 0.0000, 0.0000, 0.0000)");
            jdbc.update("INSERT INTO sale_items (id, shop_id, sale_id, product_id, line_number, quantity, unit, unit_price, line_total, unit_cost_at_sale, cost_of_goods_sold) "
                    + "VALUES (1, 1, 1, 1, 1, 1.0000, 'kg', 20.0000, 20.0000, 12.0000, 12.0000)");
            jdbc.update("INSERT INTO sale_item_cost_allocations (shop_id, sale_item_id, inventory_batch_id, allocated_quantity, unit_cost, cost_source) "
                    + "VALUES (1, 1, NULL, 1.0000, 12.0000, 'LEGACY_BATCH_CATALOG')");
            long initialAllocationCount = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM sale_item_cost_allocations WHERE shop_id = 1 AND sale_item_id = 1", Long.class);
            assertEquals(1L, initialAllocationCount);

            Flyway.configure().dataSource(schemaUrl, username, password)
                    .locations("classpath:db/migration").load().migrate();

            assertEquals("35", Flyway.configure().dataSource(schemaUrl, username, password)
                    .locations("classpath:db/migration").load().info().current().getVersion().getVersion());
            assertEquals(initialAllocationCount, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM sale_item_cost_allocations WHERE shop_id = 1 AND sale_item_id = 1", Long.class));
            assertEquals(0, jdbc.queryForObject(
                    "SELECT allocated_quantity FROM sale_item_cost_allocations WHERE shop_id = 1 AND sale_item_id = 1",
                    java.math.BigDecimal.class).compareTo(new java.math.BigDecimal("1.0000")));
            assertEquals(0, jdbc.queryForObject(
                    "SELECT unit_cost FROM sale_item_cost_allocations WHERE shop_id = 1 AND sale_item_id = 1",
                    java.math.BigDecimal.class).compareTo(new java.math.BigDecimal("12.0000")));
            assertEquals("LEGACY_BATCH_CATALOG", jdbc.queryForObject(
                    "SELECT cost_source FROM sale_item_cost_allocations WHERE shop_id = 1 AND sale_item_id = 1", String.class));
            assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM flyway_schema_history WHERE version = '25' AND success = 1", Integer.class) == 1);

            jdbc.update("INSERT INTO shops (id, name, location) VALUES (2, 'Other Shop', 'Other Locality')");
            jdbc.update("INSERT INTO shop_owners (id, shop_id, owner_name, email, password_hash) "
                    + "VALUES (2, 2, 'Other Owner', 'other@example.test', 'test-hash')");
            assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () -> jdbc.update(
                    "INSERT INTO sale_returns (shop_id, sale_id, owner_id, return_type, status, reason, "
                            + "subtotal_amount, discount_amount, tax_amount, total_refund_amount) "
                            + "VALUES (1, 1, 2, 'PARTIAL', 'PENDING', 'cross tenant', 1.0000, 0.0000, 0.0000, 1.0000)"));
        } finally {
            try (Connection connection = DriverManager.getConnection(serverUrl, username, password);
                    Statement statement = connection.createStatement()) {
                statement.execute("DROP DATABASE `" + schema + "`");
            }
        }
    }

    private static String requiredEnv(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " must be configured for the migration-upgrade test.");
        }
        return value;
    }
}
