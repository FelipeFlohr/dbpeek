package dev.felipeflohr.dbpeek.api;

import lombok.Getter;

/** A guard layer refused the query. Nothing was sent to the database. */
@Getter
public final class QueryRejectedException extends DbPeekException {

    /** The layer that rejected the query. */
    private final GuardLayer layer;

    /** Human-readable explanation of the rejection. */
    private final String reason;

    public QueryRejectedException(GuardLayer layer, String reason) {
        super(layer + ": " + reason, null);
        this.layer = layer;
        this.reason = reason;
    }
}
