package dev.felipeflohr.dbpeek.api;

import org.jspecify.annotations.Nullable;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Map;
import java.util.Set;

public interface Dialect {

    String driverClassName();

    default boolean accepts(String jdbcUrl) {
        return true;
    }

    default Map<String, String> connectionProperties() {
        return Map.of();
    }

    default Map<String, String> connectionProperties(Map<String, String> requested) {
        return connectionProperties();
    }

    default void beginReadOnlyTransaction(Connection connection) throws SQLException {
    }

    default Set<String> forbiddenFunctions() {
        return Set.of();
    }

    default @Nullable Object normalizeValue(@Nullable Object value, Column column, Connection connection)
            throws SQLException {
        return value;
    }

    default ErrorKind classify(SQLException exception) {
        return ErrorKind.OTHER;
    }
}
