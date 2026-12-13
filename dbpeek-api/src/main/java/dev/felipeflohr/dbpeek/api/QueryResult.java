package dev.felipeflohr.dbpeek.api;

import java.time.Duration;
import java.util.List;

/**
 * Result of one read-only query.
 *
 * <p>Every value inside {@link #rows()} is one of: {@code String}, {@code Number}, {@code Boolean},
 * {@code LocalDate}, {@code LocalTime}, {@code LocalDateTime}, {@code OffsetDateTime}, {@code byte[]}
 * or {@code null}. Driver-specific types never leak.
 *
 * @param columns   columns in result order
 * @param rows      at most {@link ConnectionSpec#maxRows()} rows
 * @param elapsed   wall time from statement execution to the last row read
 * @param truncated {@code true} if the database had more rows than {@code maxRows}
 */
public record QueryResult(
        List<Column> columns,
        List<Row> rows,
        Duration elapsed,
        boolean truncated,
        int truncatedValues
) {

    public QueryResult {
        if (truncatedValues < 0) {
            throw new IllegalArgumentException("truncatedValues must not be negative, got " + truncatedValues);
        }
        columns = List.copyOf(columns);
        rows = List.copyOf(rows);
    }

    public QueryResult(List<Column> columns, List<Row> rows, Duration elapsed, boolean truncated) {
        this(columns, rows, elapsed, truncated, 0);
    }
}
