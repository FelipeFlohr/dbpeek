package dev.felipeflohr.dbpeek.firebird;

import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.api.ErrorKind;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.sql.SQLException;
import java.util.Objects;

/**
 * Firebird dialect for the Jaybird driver. Jaybird maps {@code setReadOnly(true)} to a read-only
 * transaction parameter block that applies to every transaction, so no per-transaction statement is
 * needed. Firebird's {@code FIRST n SKIP m} and {@code ROWS n TO m} are not understood by the parser
 * and are rejected; use {@code OFFSET n ROWS FETCH FIRST m ROWS ONLY}.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class FirebirdDialect implements Dialect {

    /** The single instance; the dialect has no state. */
    public static final FirebirdDialect INSTANCE = new FirebirdDialect();

    @Override
    public String driverClassName() {
        return "org.firebirdsql.jdbc.FBDriver";
    }

    @Override
    public boolean accepts(String jdbcUrl) {
        return jdbcUrl.startsWith("jdbc:firebirdsql:") || jdbcUrl.startsWith("jdbc:firebird:");
    }

    @Override
    public ErrorKind classify(SQLException exception) {
        switch (Objects.requireNonNullElse(exception.getSQLState(), "")) {
            case "42S02":
            case "42S22":
                return ErrorKind.UNKNOWN_IDENTIFIER;
            case "28000":
                return ErrorKind.PERMISSION;
            case "HY008":
                return ErrorKind.TIMEOUT;
            default:
                return ErrorKind.OTHER;
        }
    }
}
