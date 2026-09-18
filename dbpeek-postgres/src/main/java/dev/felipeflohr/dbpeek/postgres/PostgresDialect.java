package dev.felipeflohr.dbpeek.postgres;

import dev.felipeflohr.dbpeek.api.Column;
import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.api.ErrorKind;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.postgresql.util.PGobject;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Objects;
import java.util.Set;

/**
 * PostgreSQL dialect. Adds a per-transaction {@code SET TRANSACTION READ ONLY}, forbids the
 * administrative and remote-access functions a read-only transaction does not block, and turns
 * {@link PGobject} values (json, jsonb, inet, interval...) into strings.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PostgresDialect implements Dialect {

    /** The single instance; the dialect has no state. */
    public static final PostgresDialect INSTANCE = new PostgresDialect();

    private static final String URL_PREFIX = "jdbc:postgresql:";

    private static final Set<String> FORBIDDEN_FUNCTIONS = Set.of(
            "pg_terminate_backend", "pg_cancel_backend", "pg_reload_conf", "pg_rotate_logfile",
            "dblink", "dblink_exec", "dblink_connect",
            "pg_read_file", "pg_read_binary_file", "pg_ls_dir", "pg_stat_file",
            "lo_import", "lo_export",
            "set_config"
    );

    @Override
    public String driverClassName() {
        return "org.postgresql.Driver";
    }

    @Override
    public boolean accepts(String jdbcUrl) {
        return jdbcUrl.startsWith(URL_PREFIX);
    }

    @Override
    public void beginReadOnlyTransaction(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("SET TRANSACTION READ ONLY");
        }
    }

    @Override
    public Set<String> forbiddenFunctions() {
        return FORBIDDEN_FUNCTIONS;
    }

    @Override
    public @Nullable Object normalizeValue(@Nullable Object value, Column column, Connection connection) {
        return value instanceof PGobject pgObject ? pgObject.getValue() : value;
    }

    @Override
    public ErrorKind classify(SQLException exception) {
        switch (Objects.requireNonNullElse(exception.getSQLState(), "")) {
            case "42P01":
            case "42703":
                return ErrorKind.UNKNOWN_IDENTIFIER;
            case "42501":
                return ErrorKind.PERMISSION;
            case "57014":
                return ErrorKind.TIMEOUT;
            default:
                return ErrorKind.OTHER;
        }
    }
}
