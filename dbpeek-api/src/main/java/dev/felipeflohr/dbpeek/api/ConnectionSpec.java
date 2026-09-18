package dev.felipeflohr.dbpeek.api;

import lombok.Builder;
import lombok.NonNull;

import java.time.Duration;

/**
 * Everything needed to open a connection: where, as whom, and the two limits every query runs under.
 *
 * <p>Build one with {@link #builder()}. {@code url} and {@code username} are required. {@code password}
 * defaults to empty. {@code queryTimeout} and {@code maxRows} have defaults but are always applied and
 * cannot be disabled.
 *
 * @param url          JDBC URL, for example {@code jdbc:postgresql://host:5432/db}
 * @param username     database user
 * @param password     database password, may be empty
 * @param queryTimeout maximum time a single query may run before being cancelled
 * @param maxRows      maximum number of rows returned by a single query
 */
@Builder
public record ConnectionSpec(
        @NonNull String url,
        @NonNull String username,
        String password,
        Duration queryTimeout,
        int maxRows
) {

    /** Default for {@link #queryTimeout()}: 30 seconds. */
    public static final Duration DEFAULT_QUERY_TIMEOUT = Duration.ofSeconds(30);

    /** Default for {@link #maxRows()}: 1000 rows. */
    public static final int DEFAULT_MAX_ROWS = 1_000;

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
    }

    @Override
    public String toString() {
        return "ConnectionSpec[url=" + url
                + ", username=" + username
                + ", password=****"
                + ", queryTimeout=" + queryTimeout
                + ", maxRows=" + maxRows + "]";
    }

    /** Hand-written part of the Lombok builder: only the defaults. Lombok generates the rest. */
    public static class ConnectionSpecBuilder {
        private String password = "";
        private Duration queryTimeout = DEFAULT_QUERY_TIMEOUT;
        private int maxRows = DEFAULT_MAX_ROWS;
    }
}
