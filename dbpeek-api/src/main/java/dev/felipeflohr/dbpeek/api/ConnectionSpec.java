package dev.felipeflohr.dbpeek.api;

import lombok.Builder;
import lombok.NonNull;

import java.time.Duration;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Collectors;

@Builder
public record ConnectionSpec(
        @NonNull String url,
        @NonNull String username,
        @NonNull String password,
        @NonNull Duration queryTimeout,
        int maxRows,
        @NonNull Map<String, String> properties
) {

    public static final Duration DEFAULT_QUERY_TIMEOUT = Duration.ofSeconds(30);

    public static final int DEFAULT_MAX_ROWS = 1_000;

    private static final String MASK = "****";

    public ConnectionSpec {
        if (url.isBlank()) {
            throw new IllegalArgumentException("url must not be blank");
        }
        if (queryTimeout.isZero() || queryTimeout.isNegative()) {
            throw new IllegalArgumentException("queryTimeout must be positive, got " + queryTimeout);
        }
        if (maxRows < 1) {
            throw new IllegalArgumentException("maxRows must be at least 1, got " + maxRows);
        }
        properties = Map.copyOf(properties);
    }

    public QueryLimits limits() {
        return new QueryLimits(queryTimeout, maxRows);
    }

    @Override
    public String toString() {
        return "ConnectionSpec[url=" + url
                + ", username=" + username
                + ", password=" + MASK
                + ", queryTimeout=" + queryTimeout
                + ", maxRows=" + maxRows
                + ", properties=" + maskedProperties() + "]";
    }

    private String maskedProperties() {
        return new TreeSet<>(properties.keySet()).stream()
                .map(key -> key + "=" + MASK)
                .collect(Collectors.joining(", ", "{", "}"));
    }

    public static class ConnectionSpecBuilder {
        private String password = "";
        private Duration queryTimeout = DEFAULT_QUERY_TIMEOUT;
        private int maxRows = DEFAULT_MAX_ROWS;
        private Map<String, String> properties = Map.of();
    }
}
