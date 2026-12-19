package com.smartstock.festival;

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

/** Checks migration of persisted event-confidence defaults without rewriting existing history. */
@EnabledIfEnvironmentVariable(named = "SMARTSTOCK_MYSQL_MIGRATION_UPGRADE", matches = "true")
class FestivalDateConfidenceMigrationMySqlTest {
    @Test
    void addsConfidenceAndBackfillsByExistingOwnerAndProviderStatus() throws Exception {
        String host = requiredEnv("SMARTSTOCK_MIGRATION_TEST_HOST");
        String port = System.getenv().getOrDefault("SMARTSTOCK_MIGRATION_TEST_PORT", "3306");
        String username = requiredEnv("SMARTSTOCK_MIGRATION_TEST_USERNAME");
        String password = requiredEnv("SMARTSTOCK_MIGRATION_TEST_PASSWORD");
        String schema = "smartstock_festival_confidence_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String serverUrl = "jdbc:mysql://" + host + ":" + port + "/?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";
        String schemaUrl = "jdbc:mysql://" + host + ":" + port + "/" + schema
                + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";

        try (Connection connection = DriverManager.getConnection(serverUrl, username, password);
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE `" + schema + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
        }
        try {
            Flyway.configure().dataSource(schemaUrl, username, password).locations("classpath:db/migration")
                    .target("29").load().migrate();
            JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(schemaUrl, username, password));
            jdbc.update("INSERT INTO shops (id, name, location) VALUES (1, 'Calendar migration', 'Test locality')");
            jdbc.update("INSERT INTO festival_events (shop_id, name, start_date, end_date, source_name, date_status, date_tentative) "
                    + "VALUES (1, 'Owner event', '2027-01-01', '2027-01-01', NULL, 'OWNER_ENTERED', FALSE), "
                    + "(1, 'Owner confirmed', '2027-01-02', '2027-01-02', 'Calendar', 'OWNER_OVERRIDE', FALSE), "
                    + "(1, 'Tentative event', '2027-01-03', '2027-01-03', 'Calendar', 'TENTATIVE', TRUE), "
                    + "(1, 'Provider candidate', '2027-01-04', '2027-01-04', 'Calendar', 'PROVIDER_CANDIDATE', FALSE)");

            Flyway.configure().dataSource(schemaUrl, username, password).locations("classpath:db/migration").load().migrate();

            assertEquals("30", Flyway.configure().dataSource(schemaUrl, username, password)
                    .locations("classpath:db/migration").load().info().current().getVersion().getVersion());
            assertEquals("UNRATED", confidence(jdbc, "Owner event"));
            assertEquals("HIGH", confidence(jdbc, "Owner confirmed"));
            assertEquals("LOW", confidence(jdbc, "Tentative event"));
            assertEquals("MEDIUM", confidence(jdbc, "Provider candidate"));
            assertEquals(29, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM flyway_schema_history WHERE success = 1 AND version <= 29", Integer.class));
        } finally {
            try (Connection connection = DriverManager.getConnection(serverUrl, username, password);
                    Statement statement = connection.createStatement()) {
                statement.execute("DROP DATABASE `" + schema + "`");
            }
        }
    }

    private static String confidence(JdbcTemplate jdbc, String name) {
        return jdbc.queryForObject("SELECT date_confidence FROM festival_events WHERE name = ?", String.class, name);
    }

    private static String requiredEnv(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) throw new IllegalStateException(name + " must be configured for this migration test.");
        return value;
    }
}
