package db.migration;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Shared metadata-driven, non-destructive helpers for release migrations V24/V25/V27. */
final class MigrationSupport {
    private MigrationSupport() {}

    static boolean tableExists(Connection connection, String table) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = ?")) {
            statement.setString(1, table);
            try (ResultSet rows = statement.executeQuery()) { rows.next(); return rows.getInt(1) == 1; }
        }
    }

    static void requireColumns(Connection connection, String table, String... required) throws SQLException {
        Set<String> actual = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT column_name FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = ?")) {
            statement.setString(1, table);
            try (ResultSet rows = statement.executeQuery()) { while (rows.next()) actual.add(rows.getString(1)); }
        }
        if (!actual.containsAll(List.of(required))) {
            throw new SQLException("Refusing to modify existing table " + table + "; required columns "
                    + List.of(required) + " but found " + actual);
        }
    }

    static void createTableIfAbsent(Connection connection, String table, String ddl, String... requiredColumns)
            throws SQLException {
        if (!tableExists(connection, table)) {
            try (Statement statement = connection.createStatement()) { statement.execute(ddl); }
        }
        requireColumns(connection, table, requiredColumns);
    }

    static void ensureUniqueIndex(Connection connection, String table, String indexName, String... columns)
            throws SQLException {
        Map<String, IndexDef> indexes = new LinkedHashMap<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT index_name, non_unique, seq_in_index, column_name FROM information_schema.statistics "
                        + "WHERE table_schema = DATABASE() AND table_name = ? ORDER BY index_name, seq_in_index")) {
            statement.setString(1, table);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    String name = rows.getString(1);
                    boolean nonUnique = rows.getInt(2) != 0;
                    indexes.computeIfAbsent(name, ignored -> new IndexDef(nonUnique, new ArrayList<>()))
                            .columns.add(rows.getString(4));
                }
            }
        }
        for (IndexDef index : indexes.values()) {
            if (!index.nonUnique && index.columns.equals(List.of(columns))) return;
        }
        IndexDef named = indexes.get(indexName);
        if (named != null) {
            throw new SQLException("Refusing to replace existing index " + table + "." + indexName
                    + "; expected UNIQUE " + List.of(columns) + " but found " + named);
        }
        assertNoDuplicates(connection, table, columns);
        try (Statement statement = connection.createStatement()) {
            statement.execute("ALTER TABLE " + id(table) + " ADD UNIQUE KEY " + id(indexName)
                    + " (" + joinIds(columns) + ")");
        }
    }

    private static void assertNoDuplicates(Connection connection, String table, String... columns) throws SQLException {
        String sql = "SELECT COUNT(*) FROM (SELECT 1 FROM " + id(table) + " GROUP BY " + joinIds(columns)
                + " HAVING COUNT(*) > 1) duplicates_found";
        try (Statement statement = connection.createStatement(); ResultSet rows = statement.executeQuery(sql)) {
            rows.next();
            if (rows.getLong(1) != 0) throw new SQLException("Refusing unique key on " + table + " "
                    + List.of(columns) + ": duplicate parent tuples exist");
        }
    }

    static void ensureForeignKey(Connection connection, String childTable, String constraintName,
            String[] childColumns, String parentTable, String[] parentColumns, boolean rebuild) throws SQLException {
        ForeignKeyDef existing = findForeignKey(connection, childTable, constraintName);
        if (existing != null && (!existing.parentTable.equals(parentTable)
                || !existing.childColumns.equals(List.of(childColumns))
                || !existing.parentColumns.equals(List.of(parentColumns)))) {
            throw new SQLException("Refusing to replace unexpected foreign key " + childTable + "."
                    + constraintName + ": " + existing);
        }
        assertNoOrphans(connection, childTable, childColumns, parentTable, parentColumns);
        if (existing != null && !rebuild) return;
        if (existing != null) {
            try (Statement statement = connection.createStatement()) {
                statement.execute("ALTER TABLE " + id(childTable) + " DROP FOREIGN KEY " + id(constraintName));
            }
        }
        try (Statement statement = connection.createStatement()) {
            statement.execute("ALTER TABLE " + id(childTable) + " ADD CONSTRAINT " + id(constraintName)
                    + " FOREIGN KEY (" + joinIds(childColumns) + ") REFERENCES " + id(parentTable)
                    + " (" + joinIds(parentColumns) + ") ON DELETE RESTRICT ON UPDATE RESTRICT");
        }
    }

    private static ForeignKeyDef findForeignKey(Connection connection, String table, String constraint)
            throws SQLException {
        List<String> child = new ArrayList<>(), parent = new ArrayList<>();
        String parentTable = null;
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT column_name, referenced_table_name, referenced_column_name FROM information_schema.key_column_usage "
                        + "WHERE constraint_schema = DATABASE() AND table_name = ? AND constraint_name = ? "
                        + "ORDER BY ordinal_position")) {
            statement.setString(1, table); statement.setString(2, constraint);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    child.add(rows.getString(1)); parentTable = rows.getString(2); parent.add(rows.getString(3));
                }
            }
        }
        return child.isEmpty() ? null : new ForeignKeyDef(parentTable, child, parent);
    }

    private static void assertNoOrphans(Connection connection, String childTable, String[] childColumns,
            String parentTable, String[] parentColumns) throws SQLException {
        if (childColumns.length != parentColumns.length) throw new IllegalArgumentException("FK arity mismatch");
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM ").append(id(childTable)).append(" c LEFT JOIN ")
                .append(id(parentTable)).append(" p ON ");
        for (int i = 0; i < childColumns.length; i++) {
            if (i > 0) sql.append(" AND ");
            sql.append("c.").append(id(childColumns[i])).append(" = p.").append(id(parentColumns[i]));
        }
        sql.append(" WHERE ");
        for (int i = 0; i < childColumns.length; i++) {
            if (i > 0) sql.append(" AND ");
            sql.append("c.").append(id(childColumns[i])).append(" IS NOT NULL");
        }
        sql.append(" AND p.").append(id(parentColumns[parentColumns.length - 1])).append(" IS NULL");
        try (Statement statement = connection.createStatement(); ResultSet rows = statement.executeQuery(sql.toString())) {
            rows.next();
            if (rows.getLong(1) != 0) throw new SQLException("Refusing FK " + childTable + " -> " + parentTable
                    + ": orphan rows exist; preserve data and investigate before repair");
        }
    }

    private static String joinIds(String[] values) {
        return String.join(", ", java.util.Arrays.stream(values).map(MigrationSupport::id).toList());
    }
    private static String id(String value) {
        if (!value.matches("[A-Za-z0-9_]+")) throw new IllegalArgumentException("Unsafe SQL identifier: " + value);
        return "`" + value + "`";
    }

    static void ensureReturnForeignKeys(Connection connection, boolean rebuild) throws Exception {
        ensureForeignKey(connection, "sale_returns", "fk_sale_returns_sale",
                new String[]{"shop_id", "sale_id"}, "sales", new String[]{"shop_id", "id"}, rebuild);
        ensureForeignKey(connection, "sale_return_items", "fk_sale_return_items_return",
                new String[]{"shop_id", "sale_return_id"}, "sale_returns", new String[]{"shop_id", "id"}, rebuild);
        ensureForeignKey(connection, "sale_return_items", "fk_sale_return_items_sale_line",
                new String[]{"shop_id", "sale_item_id"}, "sale_items", new String[]{"shop_id", "id"}, rebuild);
        ensureForeignKey(connection, "sale_return_allocations", "fk_sale_return_allocations_item",
                new String[]{"shop_id", "sale_return_item_id"}, "sale_return_items", new String[]{"shop_id", "id"}, rebuild);
        ensureForeignKey(connection, "sale_return_allocations", "fk_sale_return_allocations_source",
                new String[]{"shop_id", "source_sale_batch_allocation_id"}, "sale_batch_allocations",
                new String[]{"shop_id", "id"}, rebuild);
        ensureForeignKey(connection, "sale_return_allocations", "fk_sale_return_allocations_batch",
                new String[]{"shop_id", "inventory_batch_id"}, "inventory_batches", new String[]{"shop_id", "id"}, rebuild);
        ensureForeignKey(connection, "refund_transactions", "fk_refund_transactions_return",
                new String[]{"shop_id", "sale_return_id"}, "sale_returns", new String[]{"shop_id", "id"}, rebuild);
    }
    private record IndexDef(boolean nonUnique, List<String> columns) {}
    private record ForeignKeyDef(String parentTable, List<String> childColumns, List<String> parentColumns) {}
}
