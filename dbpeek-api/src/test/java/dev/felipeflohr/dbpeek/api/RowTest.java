package dev.felipeflohr.dbpeek.api;

import org.junit.jupiter.api.Test;

import java.sql.Types;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RowTest {

    private static final List<Column> COLUMNS = List.of(
            new Column("id", "int4", Types.INTEGER),
            new Column("NAME", "varchar", Types.VARCHAR)
    );

    @Test
    void getsValueByIndex() {
        Row row = new Row(COLUMNS, Arrays.asList(1, "Ada"));

        assertThat(row.get(0)).isEqualTo(1);
        assertThat(row.get(1)).isEqualTo("Ada");
    }

    @Test
    void getsValueByColumnNameIgnoringCase() {
        Row row = new Row(COLUMNS, Arrays.asList(1, "Ada"));

        assertThat(row.get("name")).isEqualTo("Ada");
        assertThat(row.get("ID")).isEqualTo(1);
    }

    @Test
    void holdsNullValues() {
        Row row = new Row(COLUMNS, Arrays.asList(1, null));

        assertThat(row.get("name")).isNull();
    }

    @Test
    void rejectsUnknownColumnName() {
        Row row = new Row(COLUMNS, Arrays.asList(1, "Ada"));

        assertThatThrownBy(() -> row.get("missing"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("missing");
    }

    @Test
    void rejectsMismatchedSizes() {
        assertThatThrownBy(() -> new Row(COLUMNS, List.of(1)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
