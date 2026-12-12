package dev.felipeflohr.dbpeek.api;

import lombok.NonNull;

import java.time.Duration;

public record QueryLimits(
        @NonNull Duration timeout,
        int maxRows
) {

    public QueryLimits {
        if (timeout.isZero() || timeout.isNegative()) {
            throw new IllegalArgumentException("timeout must be positive, got " + timeout);
        }
        if (maxRows < 1) {
            throw new IllegalArgumentException("maxRows must be at least 1, got " + maxRows);
        }
    }
}
