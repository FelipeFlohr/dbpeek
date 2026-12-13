package dev.felipeflohr.dbpeek.internal.result;

import dev.felipeflohr.dbpeek.api.Column;
import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.api.Row;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

@RequiredArgsConstructor
public final class ResultSetMapper {

    private final Dialect dialect;
    private final ValueNormalizer normalizer = new ValueNormalizer();

    public MappedRows map(ResultSet resultSet, Connection connection, int maxRows) throws SQLException {
        List<Column> columns = readColumns(resultSet.getMetaData());
        List<Row> rows = new ArrayList<>();
        while (rows.size() < maxRows && resultSet.next()) {
            rows.add(readRow(resultSet, columns, connection));
        }
        boolean truncated = rows.size() == maxRows && resultSet.next();
        return new MappedRows(columns, List.copyOf(rows), truncated);
    }

    private static List<Column> readColumns(ResultSetMetaData metaData) throws SQLException {
        int count = metaData.getColumnCount();
        List<Column> columns = new ArrayList<>(count);
        for (int i = 1; i <= count; i++) {
            columns.add(new Column(metaData.getColumnLabel(i), metaData.getColumnTypeName(i), metaData.getColumnType(i)));
        }
        return List.copyOf(columns);
    }

    private Row readRow(ResultSet resultSet, List<Column> columns, Connection connection) throws SQLException {
        List<@Nullable Object> values = new ArrayList<>(columns.size());
        for (int i = 0; i < columns.size(); i++) {
            values.add(normalize(dialect.readValue(resultSet, i + 1, columns.get(i)), columns.get(i), connection));
        }
        return new Row(columns, values);
    }

    private @Nullable Object normalize(@Nullable Object raw, Column column, Connection connection) throws SQLException {
        Object standard = normalizer.fromJdbc(raw);
        Object vendorAware = dialect.normalizeValue(standard, column, connection);
        return normalizer.coerceToSupported(vendorAware);
    }
}
