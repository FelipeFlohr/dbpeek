package dev.felipeflohr.dbpeek.internal.result;

import dev.felipeflohr.dbpeek.api.Column;
import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.api.QueryLimits;
import dev.felipeflohr.dbpeek.api.Row;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

@RequiredArgsConstructor
public final class ResultSetMapper {

    private final Dialect dialect;
    private final ValueNormalizer normalizer = new ValueNormalizer();

    public MappedRows map(ResultSet resultSet, Connection connection, QueryLimits limits) throws SQLException {
        List<Column> columns = readColumns(resultSet.getMetaData());
        ValueLimit valueLimit = new ValueLimit(limits.maxValueLength());
        List<Row> rows = new ArrayList<>();
        while (rows.size() < limits.maxRows() && resultSet.next()) {
            rows.add(readRow(resultSet, columns, connection, valueLimit));
        }
        boolean truncated = rows.size() == limits.maxRows() && resultSet.next();
        return new MappedRows(columns, List.copyOf(rows), truncated, valueLimit.truncatedValues());
    }

    private static List<Column> readColumns(ResultSetMetaData metaData) throws SQLException {
        int count = metaData.getColumnCount();
        List<Column> columns = new ArrayList<>(count);
        for (int i = 1; i <= count; i++) {
            columns.add(new Column(metaData.getColumnLabel(i), metaData.getColumnTypeName(i), metaData.getColumnType(i)));
        }
        return List.copyOf(columns);
    }

    private Row readRow(ResultSet resultSet, List<Column> columns, Connection connection, ValueLimit valueLimit)
            throws SQLException {
        List<@Nullable Object> values = new ArrayList<>(columns.size());
        for (int i = 0; i < columns.size(); i++) {
            Column column = columns.get(i);
            Object raw = readRaw(resultSet, i + 1, column, valueLimit.readLength());
            values.add(valueLimit.apply(normalize(raw, column, connection, valueLimit.readLength())));
        }
        return new Row(columns, values);
    }

    private @Nullable Object readRaw(ResultSet resultSet, int index, Column column, int readLength)
            throws SQLException {
        return switch (column.jdbcType()) {
            case Types.LONGVARCHAR, Types.LONGNVARCHAR -> BoundedReads.characters(resultSet.getCharacterStream(index), readLength);
            case Types.LONGVARBINARY -> BoundedReads.bytes(resultSet.getBinaryStream(index), readLength);
            default -> dialect.readValue(resultSet, index, column);
        };
    }

    private @Nullable Object normalize(@Nullable Object raw, Column column, Connection connection, int readLength)
            throws SQLException {
        Object standard = normalizer.fromJdbc(raw, readLength);
        Object vendorAware = dialect.normalizeValue(standard, column, connection);
        return normalizer.coerceToSupported(vendorAware);
    }
}
