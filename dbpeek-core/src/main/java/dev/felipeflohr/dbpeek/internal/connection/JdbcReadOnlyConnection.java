package dev.felipeflohr.dbpeek.internal.connection;

import dev.felipeflohr.dbpeek.api.ConnectionException;
import dev.felipeflohr.dbpeek.api.QueryLimits;
import dev.felipeflohr.dbpeek.api.QueryResult;
import dev.felipeflohr.dbpeek.api.ReadOnlyConnection;
import dev.felipeflohr.dbpeek.internal.execution.QueryExecutor;
import dev.felipeflohr.dbpeek.internal.guard.QueryGuard;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

public final class JdbcReadOnlyConnection implements ReadOnlyConnection {

    private final Connection connection;
    private final List<QueryGuard> guards;
    private final QueryExecutor executor;
    private final QueryLimits defaultLimits;

    public JdbcReadOnlyConnection(
            Connection connection,
            List<QueryGuard> guards,
            QueryExecutor executor,
            QueryLimits defaultLimits
    ) {
        this.connection = connection;
        this.guards = List.copyOf(guards);
        this.executor = executor;
        this.defaultLimits = defaultLimits;
    }

    @Override
    public QueryResult query(String sql) {
        return query(sql, defaultLimits);
    }

    @Override
    public QueryResult query(String sql, QueryLimits limits) {
        ensureOpen();
        guards.forEach(guard -> guard.check(sql));
        return executor.execute(connection, sql, limits);
    }

    @Override
    public void close() {
        try {
            connection.close();
        } catch (SQLException e) {
            throw new ConnectionException("could not close connection", e);
        }
    }

    private void ensureOpen() {
        try {
            if (connection.isClosed()) {
                throw new ConnectionException("connection is closed");
            }
        } catch (SQLException e) {
            throw new ConnectionException("could not check connection state", e);
        }
    }
}
