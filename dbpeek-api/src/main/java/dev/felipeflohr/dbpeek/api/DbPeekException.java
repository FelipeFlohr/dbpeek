package dev.felipeflohr.dbpeek.api;

import org.jspecify.annotations.Nullable;

/** Root of every exception thrown by dbpeek. Unchecked, sealed. */
public sealed abstract class DbPeekException extends RuntimeException
        permits ConnectionException, QueryRejectedException, QueryExecutionException {

    protected DbPeekException(String message, @Nullable Throwable cause) {
        super(message, cause);
    }
}
