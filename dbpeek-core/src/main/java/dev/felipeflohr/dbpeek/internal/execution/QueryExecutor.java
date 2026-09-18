package dev.felipeflohr.dbpeek.internal.execution;

import dev.felipeflohr.dbpeek.api.ConnectionException;
import dev.felipeflohr.dbpeek.api.ConnectionSpec;
import dev.felipeflohr.dbpeek.api.DbPeekException;
import dev.felipeflohr.dbpeek.api.Dialect;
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
    private final ConnectionSpec spec;
    private final ResultSetMapper mapper;
    private final SqlExceptionClassifier classifier;

    public QueryExecutor(Dialect dialect, ConnectionSpec spec) {
        this.dialect = dialect;
        this.spec = spec;
        this.mapper = new ResultSetMapper(dialect);
        this.classifier = new SqlExceptionClassifier(dialect);
    }

    public QueryResult execute(Connection connection, String sql) {
        QueryResult result;
        try {
            result = run(connection, sql);
        } catch (SQLException e) {
            throw rollbackAfter(connection, classifier.classify(e));
        } catch (DbPeekException e) {
            throw rollbackAfter(connection, e);
        } catch (RuntimeException e) {
            throw rollbackAfter(connection, new ConnectionException("query failed while processing results: " + e.getMessage(), e));
        }
        rollback(connection);
        return result;
    }

    private QueryResult run(Connection connection, String sql) throws SQLException {
        Instant start = Instant.now();
        dialect.beginReadOnlyTransaction(connection);
        try (Statement statement = connection.createStatement()) {
            configure(statement);
            try (ResultSet resultSet = statement.executeQuery(sql)) {
                MappedRows mapped = mapper.map(resultSet, connection, spec.maxRows());
                return new QueryResult(mapped.columns(), mapped.rows(), Duration.between(start, Instant.now()), mapped.truncated());
            }
        }
    }

    private void configure(Statement statement) throws SQLException {
        int rowCap = spec.maxRows() + 1;
        statement.setQueryTimeout(timeoutSeconds());
        statement.setMaxRows(rowCap);
        statement.setFetchSize(Math.min(FETCH_SIZE, rowCap));
    }

    private int timeoutSeconds() {
        return (int) Math.max(1, spec.queryTimeout().toSeconds());
    }

    private static void rollback(Connection connection) {
        try {
            connection.rollback();
        } catch (SQLException e) {
            throw new ConnectionException("rollback after query failed", e);
        }
    }

    private static <T extends RuntimeException> T rollbackAfter(Connection connection, T failure) {
        try {
            connection.rollback();
        } catch (SQLException e) {
            failure.addSuppressed(e);
        }
        return failure;
    }
}
