package dev.felipeflohr.dbpeek.internal.result;

import dev.felipeflohr.dbpeek.api.Column;
import dev.felipeflohr.dbpeek.api.Row;

import java.util.List;

public record MappedRows(
        List<Column> columns,
        List<Row> rows,
        boolean truncated,
        int truncatedValues
) {}
