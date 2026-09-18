package dev.felipeflohr.dbpeek.api;

/** Failed to open, use or close the underlying JDBC connection. */
public final class ConnectionException extends DbPeekException {

    public ConnectionException(String message) {
        super(message, null);
    }

    public ConnectionException(String message, Throwable cause) {
        super(message, cause);
    }
}
