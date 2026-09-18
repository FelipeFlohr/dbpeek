package dev.felipeflohr.dbpeek.api;

/** Coarse classification of a database error, filled in by the {@link Dialect}. */
public enum ErrorKind {
    /** A table, view or column in the query does not exist. */
    UNKNOWN_IDENTIFIER,
    /** The query exceeded {@link ConnectionSpec#queryTimeout()} and was cancelled. */
    TIMEOUT,
    /** The database user lacks a privilege the query needs. */
    PERMISSION,
    /** Anything else. */
    OTHER
}
