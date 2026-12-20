package com.smartstock.resilience;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.sql.DriverManager;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Explicit opt-in proof that a disposable database outage can recover after container restart. */
@Testcontainers
@EnabledIfEnvironmentVariable(named = "SMARTSTOCK_RESILIENCE_CONTAINERS", matches = "true")
class DatabaseOutageRecoveryTest {
    @Container
    static final MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0.46")
            .withDatabaseName("resilience")
            .withUsername("resilience")
            .withPassword("resilience");

    @Test
    void databaseConnectionFailsDuringStopAndRecoversAfterRestart() throws Exception {
        var connection = DriverManager.getConnection(mysql.getJdbcUrl(), mysql.getUsername(), mysql.getPassword());
        try (var statement = connection.createStatement(); var result = statement.executeQuery("SELECT 1")) {
            result.next();
            assertEquals(1, result.getInt(1));
        }

        mysql.stop();
        assertThrows(SQLException.class, () -> connection.createStatement().executeQuery("SELECT 1"));
        connection.close();

        mysql.start();
        try (var recovered = DriverManager.getConnection(mysql.getJdbcUrl(), mysql.getUsername(), mysql.getPassword());
                var statement = recovered.createStatement();
                var result = statement.executeQuery("SELECT 1")) {
            result.next();
            assertEquals(1, result.getInt(1));
        }
    }
}
