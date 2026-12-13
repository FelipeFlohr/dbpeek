package dev.felipeflohr.dbpeek.api;

import lombok.NonNull;

import java.time.Duration;

public record QueryLimits(
        @NonNull Duration timeout,
        int maxRows,
        int maxValueLength
) {

    public static final int DEFAULT_MAX_VALUE_LENGTH = 65_536;

    public QueryLimits {
        if (timeout.isZero() || timeout.isNegative()) {
            throw new IllegalArgumentException("timeout must be positive, got " + timeout);
        }
        if (maxRows < 1) {
            throw new IllegalArgumentException("maxRows must be at least 1, got " + maxRows);
        }
        if (maxValueLength < 1) {
            throw new IllegalArgumentException("maxValueLength must be at least 1, got " + maxValueLength);
        }
    }

    public QueryLimits(Duration timeout, int maxRows) {
        this(timeout, maxRows, DEFAULT_MAX_VALUE_LENGTH);
    }
}
