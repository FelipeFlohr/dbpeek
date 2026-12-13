package dev.felipeflohr.dbpeek.internal.execution;

import dev.felipeflohr.dbpeek.api.ConnectionException;
import dev.felipeflohr.dbpeek.api.DbPeekException;
import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.api.QueryLimits;
import dev.felipeflohr.dbpeek.api.QueryResult;
import dev.felipeflohr.dbpeek.internal.result.MappedRows;
import dev.felipeflohr.dbpeek.internal.result.ResultSetMapper;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;

public final class QueryExecutor {

    private static final int FETCH_SIZE = 500;

    private final Dialect dialect;
    private final ResultSetMapper mapper;
    private final SqlExceptionClassifier classifier;
    private final StatementWatchdog watchdog;

    public QueryExecutor(Dialect dialect) {
        this.dialect = dialect;
        this.mapper = new ResultSetMapper(dialect);
        this.classifier = new SqlExceptionClassifier(dialect);
        this.watchdog = new StatementWatchdog();
    }

    public QueryResult execute(Connection connection, String sql, QueryLimits limits) {
        QueryResult result;
        try {
            result = run(connection, sql, limits);
        } catch (SQLException e) {
            throw rollbackAfter(connection, classifier.classify(e));
        } catch (DbPeekException e) {
            throw rollbackAfter(connection, e);
        } catch (RuntimeException e) {
            throw rollbackAfter(connection, new ConnectionException("query failed while processing results: " + e.getMessage(), e));
        } catch (OutOfMemoryError e) {
            throw rollbackAfter(connection, classifier.outOfMemory(e));
        } catch (Error e) {
            throw rollbackAfter(connection, e);
        }
        rollback(connection);
        return result;
    }

    private QueryResult run(Connection connection, String sql, QueryLimits limits) throws SQLException {
        Instant start = Instant.now();
        dialect.beginReadOnlyTransaction(connection);
        try (Statement statement = connection.createStatement()) {
            configure(statement, limits);
            return executeWatched(connection, statement, sql, limits, start);
        }
    }

    private QueryResult executeWatched(Connection connection, Statement statement, String sql, QueryLimits limits, Instant start)
            throws SQLException {
        try (StatementWatchdog.Watch watch = watchdog.watch(statement, limits.timeout())) {
            try {
                return read(connection, statement, sql, limits, start);
            } catch (SQLException e) {
                if (watch.timedOut()) {
                    throw classifier.timeout(e);
                }
                throw e;
            }
        }
    }

    private QueryResult read(Connection connection, Statement statement, String sql, QueryLimits limits, Instant start)
            throws SQLException {
        try (ResultSet resultSet = statement.executeQuery(sql)) {
            MappedRows mapped = mapper.map(resultSet, connection, limits);
            return new QueryResult(
                    mapped.columns(),
                    mapped.rows(),
                    Duration.between(start, Instant.now()),
                    mapped.truncated(),
                    mapped.truncatedValues()
            );
        }
    }

    private static void configure(Statement statement, QueryLimits limits) throws SQLException {
        int rowCap = limits.maxRows() + 1;
        statement.setQueryTimeout(timeoutSeconds(limits));
        statement.setMaxRows(rowCap);
        statement.setFetchSize(Math.min(FETCH_SIZE, rowCap));
    }

    private static int timeoutSeconds(QueryLimits limits) {
        return (int) Math.max(1, limits.timeout().toSeconds());
    }

    private static void rollback(Connection connection) {
        try {
            connection.rollback();
        } catch (SQLException e) {
            throw new ConnectionException("rollback after query failed", e);
        }
    }

    private static <T extends Throwable> T rollbackAfter(Connection connection, T failure) {
        try {
            connection.rollback();
        } catch (SQLException | RuntimeException e) {
            failure.addSuppressed(e);
        }
        return failure;
    }
}
