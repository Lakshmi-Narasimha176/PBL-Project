package com.smartstock.purchases;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** Verifies the forward-only lot-suggestion migration against a disposable schema. */
@EnabledIfEnvironmentVariable(named = "SMARTSTOCK_MYSQL_MIGRATION_UPGRADE", matches = "true")
class InvoiceLotSuggestionMigrationMySqlTest {
    @Test
    void upgradesV28SchemaWithoutChangingEarlierMigrationHistory() throws Exception {
        String host = requiredEnv("SMARTSTOCK_MIGRATION_TEST_HOST");
        String port = System.getenv().getOrDefault("SMARTSTOCK_MIGRATION_TEST_PORT", "3306");
        String username = requiredEnv("SMARTSTOCK_MIGRATION_TEST_USERNAME");
        String password = requiredEnv("SMARTSTOCK_MIGRATION_TEST_PASSWORD");
        String schema = "smartstock_lot_v29_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String serverUrl = "jdbc:mysql://" + host + ":" + port + "/?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";
        String schemaUrl = "jdbc:mysql://" + host + ":" + port + "/" + schema
                + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";

        try (Connection connection = DriverManager.getConnection(serverUrl, username, password);
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE `" + schema + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
        }

        try {
            Flyway.configure().dataSource(schemaUrl, username, password)
                    .locations("classpath:db/migration").target("28").load().migrate();
            JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(schemaUrl, username, password));
            assertEquals(0, columnCount(jdbc, "suggested_batch_number"));
            assertEquals(0, columnCount(jdbc, "suggested_expiry_date"));

            Flyway upgraded = Flyway.configure().dataSource(schemaUrl, username, password)
                    .locations("classpath:db/migration").load();
            upgraded.migrate();

            assertEquals("30", upgraded.info().current().getVersion().getVersion());
            assertEquals(1, columnCount(jdbc, "suggested_batch_number"));
            assertEquals(1, columnCount(jdbc, "suggested_expiry_date"));
            assertEquals(28, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM flyway_schema_history WHERE success = 1 AND version <= 28", Integer.class));
        } finally {
            try (Connection connection = DriverManager.getConnection(serverUrl, username, password);
                    Statement statement = connection.createStatement()) {
                statement.execute("DROP DATABASE `" + schema + "`");
            }
        }
    }

    private static int columnCount(JdbcTemplate jdbc, String column) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() "
                + "AND table_name = 'purchase_items' AND column_name = ?", Integer.class, column);
    }

    private static String requiredEnv(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) throw new IllegalStateException(name + " must be configured for this migration test.");
        return value;
    }
}
