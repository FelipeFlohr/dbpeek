package dev.felipeflohr.dbpeek.api;

import org.junit.jupiter.api.Test;

import java.sql.Types;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class QueryResultTest {

    @Test
    void copiesColumnsAndRows() {
        List<Column> columns = List.of(
                new Column("id", "int4", Types.INTEGER)
        );
        List<Row> rows = List.of(
                new Row(columns, List.of(1))
        );
        Duration elapsed = Duration.ofMillis(100);

        QueryResult result = new QueryResult(columns, rows, elapsed, false);

        assertThat(result.columns()).isEqualTo(columns);
        assertThat(result.rows()).isEqualTo(rows);
        assertThat(result.columns()).isUnmodifiable();
        assertThat(result.rows()).isUnmodifiable();
        assertThat(result.elapsed()).isEqualTo(elapsed);
        assertThat(result.truncated()).isFalse();
    }
}
