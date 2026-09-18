package dev.felipeflohr.dbpeek.api;

import org.jspecify.annotations.Nullable;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Set;

/**
 * What one database vendor needs beyond plain JDBC.
 *
 * <p>Every method except {@link #driverClassName()} has a default. A dialect can only add restrictions
 * or vendor knowledge; it can never disable a guard layer, touch the statement, or execute the query.
 */
public interface Dialect {

    /** @return fully qualified name of the JDBC {@link java.sql.Driver} implementation */
    String driverClassName();

    /**
     * Sanity check that this dialect matches the URL. Used to fail fast on a mismatch.
     *
     * @param jdbcUrl the URL about to be opened
     * @return {@code true} if this dialect can handle it
     */
    default boolean accepts(String jdbcUrl) {
        return true;
    }

    /**
     * Runs right before every query, at the start of its transaction. The connection already has
     * {@code autoCommit=false} and {@code readOnly=true}. Use it for vendor statements that only last one
     * transaction, such as Oracle's {@code SET TRANSACTION READ ONLY}.
     *
     * @param connection the open connection
     * @throws SQLException if the vendor statement fails
     */
    default void beginReadOnlyTransaction(Connection connection) throws SQLException {
    }

    /**
     * Functions that must not appear anywhere in a query, by unqualified lower-case name.
     *
     * @return the set, empty by default
     */
    default Set<String> forbiddenFunctions() {
        return Set.of();
    }

    /**
     * Converts a vendor-specific value into one of the JVM types listed in {@link QueryResult}.
     * Standard {@code java.sql} types are already converted before this is called.
     *
     * @param value      the value as read from the result set, possibly {@code null}
     * @param column     the column it came from
     * @param connection the connection, for conversions that need session state
     * @return the converted value, or {@code value} unchanged
     * @throws SQLException if the conversion fails
     */
    default @Nullable Object normalizeValue(@Nullable Object value, Column column, Connection connection)
            throws SQLException {
        return value;
    }

    /**
     * Classifies a database error. Timeouts reported as {@link java.sql.SQLTimeoutException} are
     * classified before this is called.
     *
     * @param exception the error
     * @return the classification, {@link ErrorKind#OTHER} by default
     */
    default ErrorKind classify(SQLException exception) {
        return ErrorKind.OTHER;
    }
}
