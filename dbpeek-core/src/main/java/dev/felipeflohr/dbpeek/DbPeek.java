package dev.felipeflohr.dbpeek;

import dev.felipeflohr.dbpeek.api.ConnectionException;
import dev.felipeflohr.dbpeek.api.ConnectionSpec;
import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.api.ReadOnlyConnection;
import dev.felipeflohr.dbpeek.internal.connection.DriverConnector;
import dev.felipeflohr.dbpeek.internal.connection.JdbcReadOnlyConnection;
import dev.felipeflohr.dbpeek.internal.connection.ReadOnlyModeApplier;
import dev.felipeflohr.dbpeek.internal.execution.QueryExecutor;
import dev.felipeflohr.dbpeek.internal.guard.LexicalGuard;
import dev.felipeflohr.dbpeek.internal.guard.QueryGuard;
import dev.felipeflohr.dbpeek.internal.guard.SyntaxGuard;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

/**
 * Entry point. Opens a {@link ReadOnlyConnection} for a spec and an explicitly chosen dialect.
 *
 * <pre>{@code
 * try (ReadOnlyConnection conn = DbPeek.open(spec, PostgresDialect.INSTANCE)) {
 *     QueryResult result = conn.query("select id, name from users");
 * }
 * }</pre>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DbPeek {

    /**
     * Loads the dialect's driver, connects, and puts the connection in read-only mode.
     *
     * @param spec    where and how to connect
     * @param dialect vendor rules; must accept {@code spec.url()}
     * @return an open read-only connection
     * @throws ConnectionException if the dialect rejects the URL, the driver is missing, or the connection fails
     */
    public static ReadOnlyConnection open(ConnectionSpec spec, Dialect dialect) {
        if (!dialect.accepts(spec.url())) {
            throw new ConnectionException(dialect.getClass().getSimpleName() + " does not accept URL " + spec.url());
        }
        Connection connection = new DriverConnector().connect(spec, dialect);
        applyReadOnlyMode(connection);
        return new JdbcReadOnlyConnection(connection, guardsFor(dialect), new QueryExecutor(dialect, spec));
    }

    private static void applyReadOnlyMode(Connection connection) {
        try {
            new ReadOnlyModeApplier().apply(connection);
        } catch (SQLException e) {
            ConnectionException failure = new ConnectionException("could not put connection in read-only mode", e);
            closeAttaching(connection, failure);
            throw failure;
        }
    }

    private static void closeAttaching(Connection connection, ConnectionException failure) {
        try {
            connection.close();
        } catch (SQLException e) {
            failure.addSuppressed(e);
        }
    }

    private static List<QueryGuard> guardsFor(Dialect dialect) {
        return List.of(new LexicalGuard(), new SyntaxGuard(dialect.forbiddenFunctions()));
    }
}
