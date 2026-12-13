package dev.felipeflohr.dbpeek;

import dev.felipeflohr.dbpeek.api.ConnectionException;
import dev.felipeflohr.dbpeek.api.ConnectionSpec;
import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.api.ReadOnlyConnection;
import dev.felipeflohr.dbpeek.internal.connection.DriverConnector;
import dev.felipeflohr.dbpeek.internal.connection.DriverLoader;
import dev.felipeflohr.dbpeek.internal.connection.JdbcReadOnlyConnection;
import dev.felipeflohr.dbpeek.internal.connection.ReadOnlyModeApplier;
import dev.felipeflohr.dbpeek.internal.execution.QueryExecutor;
import dev.felipeflohr.dbpeek.internal.guard.LexicalGuard;
import dev.felipeflohr.dbpeek.internal.guard.QueryGuard;
import dev.felipeflohr.dbpeek.internal.guard.SyntaxGuard;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.sql.Connection;
import java.sql.Driver;
import java.sql.SQLException;
import java.util.List;
import java.util.function.Supplier;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DbPeek {

    public static ReadOnlyConnection open(ConnectionSpec spec, Dialect dialect) {
        return openWith(spec, dialect, () -> DriverLoader.load(dialect.driverClassName()));
    }

    public static ReadOnlyConnection open(ConnectionSpec spec, Dialect dialect, Driver driver) {
        return openWith(spec, dialect, () -> driver);
    }

    private static ReadOnlyConnection openWith(ConnectionSpec spec, Dialect dialect, Supplier<Driver> driver) {
        ensureAccepted(spec, dialect);
        List<QueryGuard> guards = guardsFor(dialect);
        QueryExecutor executor = new QueryExecutor(dialect);
        Connection connection = new DriverConnector().connect(spec, dialect, driver.get());
        applyReadOnlyMode(connection);
        return new JdbcReadOnlyConnection(connection, guards, executor, spec.limits());
    }

    private static void ensureAccepted(ConnectionSpec spec, Dialect dialect) {
        if (!dialect.accepts(spec.url())) {
            throw new ConnectionException(dialect.getClass().getSimpleName() + " does not accept URL " + spec.url());
        }
    }

    private static void applyReadOnlyMode(Connection connection) {
        try {
            new ReadOnlyModeApplier().apply(connection);
        } catch (SQLException | RuntimeException e) {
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
