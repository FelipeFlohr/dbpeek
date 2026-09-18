package dev.felipeflohr.dbpeek.api;

import org.junit.jupiter.api.Test;

import java.sql.Types;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class QueryResultTest {

    @Test
    void copiesColumnsAndRows() {
        List<Column> columnsInput = new ArrayList<>(List.of(
                new Column("id", "int4", Types.INTEGER)
        ));
        List<Row> rowsInput = new ArrayList<>(List.of(
                new Row(columnsInput, List.of(1))
        ));
        Duration elapsed = Duration.ofMillis(100);

        QueryResult result = new QueryResult(columnsInput, rowsInput, elapsed, false);

        columnsInput.clear();
        rowsInput.clear();

        assertThat(result.columns()).hasSize(1);
        assertThat(result.rows()).hasSize(1);
        assertThat(result.columns()).isUnmodifiable();
        assertThat(result.rows()).isUnmodifiable();
        assertThat(result.elapsed()).isEqualTo(elapsed);
        assertThat(result.truncated()).isFalse();
    }
}
