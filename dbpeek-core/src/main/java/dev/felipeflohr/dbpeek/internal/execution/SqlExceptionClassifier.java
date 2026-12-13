package dev.felipeflohr.dbpeek.internal.execution;

import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.api.ErrorKind;
import dev.felipeflohr.dbpeek.api.QueryExecutionException;
import lombok.RequiredArgsConstructor;

import java.sql.SQLException;
import java.sql.SQLTimeoutException;
import java.util.Objects;

@RequiredArgsConstructor
final class SqlExceptionClassifier {

    private static final String INSUFFICIENT_RESOURCES = "53200";
    private static final String OUT_OF_MEMORY_MESSAGE =
            "query result does not fit in memory; select fewer rows or columns, or lower the value limit";

    private final Dialect dialect;

    QueryExecutionException outOfMemory(OutOfMemoryError error) {
        SQLException cause = new SQLException(OUT_OF_MEMORY_MESSAGE, INSUFFICIENT_RESOURCES, error);
        return toException(cause, ErrorKind.OTHER);
    }

    QueryExecutionException classify(SQLException exception) {
        ErrorKind kind = exception instanceof SQLTimeoutException ? ErrorKind.TIMEOUT : dialect.classify(exception);
        return toException(exception, kind);
    }

    QueryExecutionException timeout(SQLException exception) {
        return toException(exception, ErrorKind.TIMEOUT);
    }

    private static QueryExecutionException toException(SQLException exception, ErrorKind kind) {
        String message = Objects.requireNonNullElse(exception.getMessage(), exception.getClass().getSimpleName());
        return new QueryExecutionException(message, exception.getSQLState(), exception.getErrorCode(), kind, exception);
    }
}
