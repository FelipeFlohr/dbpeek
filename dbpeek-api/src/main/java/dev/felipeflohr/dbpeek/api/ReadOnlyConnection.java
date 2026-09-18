package dev.felipeflohr.dbpeek.api;

/**
 * An open connection that can only read.
 *
 * <p>Each {@link #query(String)} runs in its own transaction that is always rolled back. The same
 * connection can run any number of queries. Not thread-safe.
 */
public interface ReadOnlyConnection extends AutoCloseable {

    /**
     * Validates and runs one statement.
     *
     * @param sql exactly one statement, no trailing semicolon
     * @return the rows read, capped at {@link ConnectionSpec#maxRows()}
     * @throws QueryRejectedException  if a guard refused the statement
     * @throws QueryExecutionException if the database failed it
     * @throws ConnectionException     if the connection is unusable
     */
    QueryResult query(String sql);

    /**
     * Closes the underlying JDBC connection.
     *
     * @throws ConnectionException if closing fails
     */
    @Override
    void close();
}
