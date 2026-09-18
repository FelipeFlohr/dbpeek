package dev.felipeflohr.dbpeek.api;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One row of a result set. Values are already normalized to the JVM types listed in {@link QueryResult}.
 *
 * @param columns the columns this row belongs to, in order
 * @param values  one value per column, may contain {@code null}
 */
public record Row(List<Column> columns, List<@Nullable Object> values) {

    public Row {
        if (columns.size() != values.size()) {
            throw new IllegalArgumentException(
                    "row has " + values.size() + " values for " + columns.size() + " columns"
            );
        }
        columns = List.copyOf(columns);
        values = Collections.unmodifiableList(new ArrayList<>(values));
    }

    /**
     * Returns the value at the given zero-based position.
     *
     * @param index zero-based column position
     * @return the value, possibly {@code null}
     */
    public @Nullable Object get(int index) {
        return values.get(index);
    }

    /**
     * Returns the value of the first column whose name matches, ignoring case.
     *
     * @param columnName column label
     * @return the value, possibly {@code null}
     * @throws IllegalArgumentException if no column has that name
     */
    public @Nullable Object get(String columnName) {
        for (int i = 0; i < columns.size(); i++) {
            if (columns.get(i).name().equalsIgnoreCase(columnName)) {
                return values.get(i);
            }
        }
        throw new IllegalArgumentException("no column named '" + columnName + "'");
    }
}
