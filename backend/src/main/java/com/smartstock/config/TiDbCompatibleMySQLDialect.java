package com.smartstock.config;

import org.hibernate.dialect.DatabaseVersion;
import org.hibernate.dialect.MySQLDialect;
import org.hibernate.dialect.MySQLServerConfiguration;
import org.hibernate.engine.jdbc.dialect.spi.DialectResolutionInfo;

/**
 * MySQL-compatible dialect that emits plain {@code FOR UPDATE} instead of
 * {@code FOR UPDATE OF <alias>}. TiDB reports a MySQL 8.x server version but
 * does not support alias-qualified {@code FOR UPDATE OF}, misparsing the
 * Hibernate alias (for example {@code so1_0}) as a table name.
 */
public class TiDbCompatibleMySQLDialect extends MySQLDialect {
    public TiDbCompatibleMySQLDialect() {
        super();
    }

    public TiDbCompatibleMySQLDialect(DatabaseVersion version) {
        super(version);
    }

    public TiDbCompatibleMySQLDialect(DatabaseVersion version, int bytesPerCharacter) {
        super(version, bytesPerCharacter);
    }

    public TiDbCompatibleMySQLDialect(DatabaseVersion version, MySQLServerConfiguration serverConfiguration) {
        super(version, serverConfiguration);
    }

    public TiDbCompatibleMySQLDialect(DatabaseVersion version, int bytesPerCharacter, boolean noBackslashEscapes) {
        super(version, bytesPerCharacter, noBackslashEscapes);
    }

    public TiDbCompatibleMySQLDialect(DialectResolutionInfo info) {
        super(info);
    }

    @Override
    protected boolean supportsAliasLocks() {
        return false;
    }
}
