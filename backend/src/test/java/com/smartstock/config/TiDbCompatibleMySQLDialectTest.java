package com.smartstock.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

class TiDbCompatibleMySQLDialectTest {
    private final TiDbCompatibleMySQLDialect dialect = new TiDbCompatibleMySQLDialect();

    @Test
    void disablesAliasQualifiedForUpdateClausesForTiDbCompatibility() {
        assertFalse(dialect.supportsAliasLocks());
        assertEquals(" for update", dialect.getForUpdateString("so1_0"));
        assertFalse(dialect.getWriteLockString("so1_0", -1).toLowerCase().contains(" of "));
    }
}
