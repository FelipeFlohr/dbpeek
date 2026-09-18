package dev.felipeflohr.dbpeek.api;

/**
 * One column of a result set.
 *
 * @param name     column label as the driver reports it (alias when present)
 * @param typeName vendor type name, for example {@code int4} or {@code VARCHAR2}
 * @param jdbcType constant from {@link java.sql.Types}
 */
public record Column(String name, String typeName, int jdbcType) {
}
