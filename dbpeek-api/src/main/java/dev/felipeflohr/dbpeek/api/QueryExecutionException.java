package dev.felipeflohr.dbpeek.api;

import lombok.Getter;
import org.jspecify.annotations.Nullable;

import java.sql.SQLException;

/** The database refused or failed the query. */
@Getter
public final class QueryExecutionException extends DbPeekException {

    /** SQLSTATE reported by the driver, if any. */
    private final @Nullable String sqlState;

    /** Vendor-specific error code, {@code 0} when the driver reports none. */
    private final int vendorCode;

    /** Coarse classification decided by the dialect. */
    private final ErrorKind kind;

    public QueryExecutionException(
            String message,
            @Nullable String sqlState,
            int vendorCode,
            ErrorKind kind,
            SQLException cause
    ) {
        super(message, cause);
        this.sqlState = sqlState;
        this.vendorCode = vendorCode;
        this.kind = kind;
    }
}
