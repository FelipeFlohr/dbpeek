package dev.felipeflohr.dbpeek.firebird;

import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.api.ErrorKind;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.sql.SQLException;
import java.util.Objects;
import java.util.Set;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class FirebirdDialect implements Dialect {

    public static final FirebirdDialect INSTANCE = new FirebirdDialect();

    private static final Set<String> FORBIDDEN_FUNCTIONS = Set.of(
            "start_session", "finish_session", "pause_session", "resume_session", "cancel_session",
            "discard", "flush", "set_flush_interval",
            "gen_id",
            "rdb$set_context",
            "new_blob"
    );

    @Override
    public String driverClassName() {
        return "org.firebirdsql.jdbc.FBDriver";
    }

    @Override
    public boolean accepts(String jdbcUrl) {
        return jdbcUrl.startsWith("jdbc:firebirdsql:") || jdbcUrl.startsWith("jdbc:firebird:");
    }

    @Override
    public Set<String> forbiddenFunctions() {
        return FORBIDDEN_FUNCTIONS;
    }

    @Override
    public ErrorKind classify(SQLException exception) {
        return switch (Objects.requireNonNullElse(exception.getSQLState(), "")) {
            case "42S02", "42S22" -> ErrorKind.UNKNOWN_IDENTIFIER;
            case "28000" -> ErrorKind.PERMISSION;
            case "HY008" -> ErrorKind.TIMEOUT;
            default -> ErrorKind.OTHER;
        };
    }
}
