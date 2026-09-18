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

    private final Dialect dialect;

    QueryExecutionException classify(SQLException exception) {
        ErrorKind kind = exception instanceof SQLTimeoutException ? ErrorKind.TIMEOUT : dialect.classify(exception);
        String message = Objects.requireNonNullElse(exception.getMessage(), exception.getClass().getSimpleName());
        return new QueryExecutionException(message, exception.getSQLState(), exception.getErrorCode(), kind, exception);
    }
}
