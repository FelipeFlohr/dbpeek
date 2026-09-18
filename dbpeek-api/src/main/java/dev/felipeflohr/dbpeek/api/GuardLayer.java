package dev.felipeflohr.dbpeek.api;

/** Which guard rejected a query before it reached the database. */
public enum GuardLayer {
    /** First-token allowlist and single-statement check. */
    LEXICAL,
    /** Full parse with JSqlParser and inspection of the statement tree. */
    SYNTAX
}
