package dev.felipeflohr.dbpeek.oracle;

import dev.felipeflohr.dbpeek.api.Column;
import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.api.ErrorKind;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import oracle.sql.INTERVALDS;
import oracle.sql.INTERVALYM;
import oracle.sql.TIMESTAMP;
import oracle.sql.TIMESTAMPLTZ;
import oracle.sql.TIMESTAMPTZ;
import org.jspecify.annotations.Nullable;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Oracle dialect. Oracle's driver ignores {@code Connection.setReadOnly}, so this dialect issues
 * {@code SET TRANSACTION READ ONLY} at the start of every transaction, and converts the
 * {@code oracle.sql} temporal and interval types the driver returns from {@code getObject}.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class OracleDialect implements Dialect {

    /** The single instance; the dialect has no state. */
    public static final OracleDialect INSTANCE = new OracleDialect();

    private static final String URL_PREFIX = "jdbc:oracle:";

    private static final int TABLE_DOES_NOT_EXIST = 942;
    private static final int INVALID_IDENTIFIER = 904;
    private static final int INSUFFICIENT_PRIVILEGES = 1031;
    private static final int USER_REQUESTED_CANCEL = 1013;

    @Override
    public String driverClassName() {
        return "oracle.jdbc.OracleDriver";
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
    public @Nullable Object normalizeValue(@Nullable Object value, Column column, Connection connection)
            throws SQLException {
        if (value instanceof TIMESTAMPTZ timestampTz) {
            return timestampTz.offsetDateTimeValue();
        }
        if (value instanceof TIMESTAMPLTZ timestampLtz) {
            return timestampLtz.toLocalDateTime(connection);
        }
        if (value instanceof TIMESTAMP timestamp) {
            return timestamp.toLocalDateTime();
        }
        if (value instanceof INTERVALYM intervalYm) {
            return intervalYm.stringValue();
        }
        if (value instanceof INTERVALDS intervalDs) {
            return intervalDs.stringValue();
        }
        return value;
    }

    @Override
    public ErrorKind classify(SQLException exception) {
        switch (exception.getErrorCode()) {
            case TABLE_DOES_NOT_EXIST:
            case INVALID_IDENTIFIER:
                return ErrorKind.UNKNOWN_IDENTIFIER;
            case INSUFFICIENT_PRIVILEGES:
                return ErrorKind.PERMISSION;
            case USER_REQUESTED_CANCEL:
                return ErrorKind.TIMEOUT;
            default:
                return ErrorKind.OTHER;
        }
    }
}
