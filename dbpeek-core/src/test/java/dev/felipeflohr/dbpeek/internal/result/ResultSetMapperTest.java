package dev.felipeflohr.dbpeek.internal.result;

import dev.felipeflohr.dbpeek.api.Column;
import dev.felipeflohr.dbpeek.api.Dialect;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ResultSetMapperTest {

    private static final Dialect PLAIN_DIALECT = () -> "test.Driver";

    @Mock
    private ResultSet resultSet;
    @Mock
    private ResultSetMetaData metaData;
    @Mock
    private Connection connection;

    @BeforeEach
    void describeTwoColumns() throws SQLException {
        when(resultSet.getMetaData()).thenReturn(metaData);
        when(metaData.getColumnCount()).thenReturn(2);
        when(metaData.getColumnLabel(1)).thenReturn("id");
        when(metaData.getColumnTypeName(1)).thenReturn("int4");
        when(metaData.getColumnType(1)).thenReturn(Types.INTEGER);
        when(metaData.getColumnLabel(2)).thenReturn("name");
        when(metaData.getColumnTypeName(2)).thenReturn("varchar");
        when(metaData.getColumnType(2)).thenReturn(Types.VARCHAR);
    }

    @Test
    void mapsColumnsFromMetadata() throws SQLException {
        when(resultSet.next()).thenReturn(false);

        MappedRows mapped = new ResultSetMapper(PLAIN_DIALECT).map(resultSet, connection, 10);

        assertThat(mapped.columns()).containsExactly(
                new Column("id", "int4", Types.INTEGER),
                new Column("name", "varchar", Types.VARCHAR)
        );
        assertThat(mapped.rows()).isEmpty();
        assertThat(mapped.truncated()).isFalse();
    }

    @Test
    void mapsRowsKeepingNulls() throws SQLException {
        when(resultSet.next()).thenReturn(true, true, false);
        when(resultSet.getObject(1)).thenReturn(1, 2);
        when(resultSet.getObject(2)).thenReturn("Ada", (Object) null);

        MappedRows mapped = new ResultSetMapper(PLAIN_DIALECT).map(resultSet, connection, 10);

        assertThat(mapped.rows()).hasSize(2);
        assertThat(mapped.rows().get(0).get("name")).isEqualTo("Ada");
        assertThat(mapped.rows().get(1).get("name")).isNull();
        assertThat(mapped.truncated()).isFalse();
    }

    @Test
    void stopsAtMaxRowsAndFlagsTruncation() throws SQLException {
        when(resultSet.next()).thenReturn(true, true, true, false);
        when(resultSet.getObject(1)).thenReturn(1, 2, 3);
        when(resultSet.getObject(2)).thenReturn("a", "b", "c");

        MappedRows mapped = new ResultSetMapper(PLAIN_DIALECT).map(resultSet, connection, 2);

        assertThat(mapped.rows()).hasSize(2);
        assertThat(mapped.truncated()).isTrue();
    }

    @Test
    void exactlyMaxRowsIsNotTruncated() throws SQLException {
        when(resultSet.next()).thenReturn(true, true, false);
        when(resultSet.getObject(1)).thenReturn(1, 2);
        when(resultSet.getObject(2)).thenReturn("a", "b");

        MappedRows mapped = new ResultSetMapper(PLAIN_DIALECT).map(resultSet, connection, 2);

        assertThat(mapped.rows()).hasSize(2);
        assertThat(mapped.truncated()).isFalse();
    }

    @Test
    void appliesStandardThenDialectThenFallbackNormalization() throws SQLException {
        Dialect upperCasingDialect = new Dialect() {
            @Override
            public String driverClassName() {
                return "test.Driver";
            }

            @Override
            public @Nullable Object normalizeValue(@Nullable Object value, Column column, Connection c) {
                return value instanceof String text ? text.toUpperCase() : value;
            }
        };
        LocalDateTime dateTime = LocalDateTime.of(2024, 1, 2, 3, 4, 5);
        UUID uuid = UUID.randomUUID();
        when(resultSet.next()).thenReturn(true, false);
        when(resultSet.getObject(1)).thenReturn(Timestamp.valueOf(dateTime));
        when(resultSet.getObject(2)).thenReturn(uuid);

        MappedRows mapped = new ResultSetMapper(upperCasingDialect).map(resultSet, connection, 10);

        assertThat(mapped.rows().get(0).get("id")).isEqualTo(dateTime);
        assertThat(mapped.rows().get(0).get("name")).isEqualTo(uuid.toString());
    }
}
