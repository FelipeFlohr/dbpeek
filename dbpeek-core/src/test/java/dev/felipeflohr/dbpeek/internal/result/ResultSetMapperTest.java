package dev.felipeflohr.dbpeek.internal.result;

import dev.felipeflohr.dbpeek.api.Column;
import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.api.QueryLimits;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.io.StringReader;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ResultSetMapperTest {

    private static final Dialect PLAIN_DIALECT = () -> "test.Driver";
    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    @Mock
    private ResultSet resultSet;
    @Mock
    private ResultSetMetaData metaData;
    @Mock
    private Connection connection;

    private void givenIdAndName(int nameType, String nameTypeName) throws SQLException {
        when(resultSet.getMetaData()).thenReturn(metaData);
        when(metaData.getColumnCount()).thenReturn(2);
        when(metaData.getColumnLabel(1)).thenReturn("id");
        when(metaData.getColumnTypeName(1)).thenReturn("int4");
        when(metaData.getColumnType(1)).thenReturn(Types.INTEGER);
        when(metaData.getColumnLabel(2)).thenReturn("name");
        when(metaData.getColumnTypeName(2)).thenReturn(nameTypeName);
        when(metaData.getColumnType(2)).thenReturn(nameType);
    }

    private void givenIdAndName() throws SQLException {
        givenIdAndName(Types.VARCHAR, "varchar");
    }

    private static QueryLimits rows(int maxRows) {
        return new QueryLimits(TIMEOUT, maxRows);
    }

    private static QueryLimits valueLength(int maxValueLength) {
        return new QueryLimits(TIMEOUT, 10, maxValueLength);
    }

    @Test
    void mapsColumnsFromMetadata() throws SQLException {
        givenIdAndName();
        when(resultSet.next()).thenReturn(false);

        MappedRows mapped = new ResultSetMapper(PLAIN_DIALECT).map(resultSet, connection, rows(10));

        assertThat(mapped.columns()).containsExactly(
                new Column("id", "int4", Types.INTEGER),
                new Column("name", "varchar", Types.VARCHAR)
        );
        assertThat(mapped.rows()).isEmpty();
        assertThat(mapped.truncated()).isFalse();
        assertThat(mapped.truncatedValues()).isZero();
    }

    @Test
    void mapsRowsKeepingNulls() throws SQLException {
        givenIdAndName();
        when(resultSet.next()).thenReturn(true, true, false);
        when(resultSet.getObject(1)).thenReturn(1, 2);
        when(resultSet.getObject(2)).thenReturn("Ada", (Object) null);

        MappedRows mapped = new ResultSetMapper(PLAIN_DIALECT).map(resultSet, connection, rows(10));

        assertThat(mapped.rows()).hasSize(2);
        assertThat(mapped.rows().get(0).get("name")).isEqualTo("Ada");
        assertThat(mapped.rows().get(1).get("name")).isNull();
        assertThat(mapped.truncated()).isFalse();
    }

    @Test
    void stopsAtMaxRowsAndFlagsTruncation() throws SQLException {
        givenIdAndName();
        when(resultSet.next()).thenReturn(true, true, true, false);
        when(resultSet.getObject(1)).thenReturn(1, 2, 3);
        when(resultSet.getObject(2)).thenReturn("a", "b", "c");

        MappedRows mapped = new ResultSetMapper(PLAIN_DIALECT).map(resultSet, connection, rows(2));

        assertThat(mapped.rows()).hasSize(2);
        assertThat(mapped.truncated()).isTrue();
    }

    @Test
    void exactlyMaxRowsIsNotTruncated() throws SQLException {
        givenIdAndName();
        when(resultSet.next()).thenReturn(true, true, false);
        when(resultSet.getObject(1)).thenReturn(1, 2);
        when(resultSet.getObject(2)).thenReturn("a", "b");

        MappedRows mapped = new ResultSetMapper(PLAIN_DIALECT).map(resultSet, connection, rows(2));

        assertThat(mapped.rows()).hasSize(2);
        assertThat(mapped.truncated()).isFalse();
    }

    @Test
    void appliesStandardThenDialectThenFallbackNormalization() throws SQLException {
        givenIdAndName();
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

        MappedRows mapped = new ResultSetMapper(upperCasingDialect).map(resultSet, connection, rows(10));

        assertThat(mapped.rows().get(0).get("id")).isEqualTo(dateTime);
        assertThat(mapped.rows().get(0).get("name")).isEqualTo(uuid.toString());
    }

    @Test
    void cutsValuesLongerThanTheValueLimitAndCountsThem() throws SQLException {
        givenIdAndName();
        when(resultSet.next()).thenReturn(true, true, false);
        when(resultSet.getObject(1)).thenReturn(1, 2);
        when(resultSet.getObject(2)).thenReturn("Linus", "Ada");

        MappedRows mapped = new ResultSetMapper(PLAIN_DIALECT).map(resultSet, connection, valueLength(3));

        assertThat(mapped.rows()).extracting(row -> row.get("name")).containsExactly("Lin", "Ada");
        assertThat(mapped.truncatedValues()).isEqualTo(1);
    }

    @Test
    void cutsValuesTheDialectMadeTooLong() throws SQLException {
        givenIdAndName();
        Dialect expandingDialect = new Dialect() {
            @Override
            public String driverClassName() {
                return "test.Driver";
            }

            @Override
            public @Nullable Object normalizeValue(@Nullable Object value, Column column, Connection c) {
                return value instanceof String text ? text.repeat(10) : value;
            }
        };
        when(resultSet.next()).thenReturn(true, false);
        when(resultSet.getObject(1)).thenReturn(1);
        when(resultSet.getObject(2)).thenReturn("ab");

        MappedRows mapped = new ResultSetMapper(expandingDialect).map(resultSet, connection, valueLength(5));

        assertThat(mapped.rows().get(0).get("name")).isEqualTo("ababa");
        assertThat(mapped.truncatedValues()).isEqualTo(1);
    }

    @Test
    void readsLongCharacterColumnsThroughABoundedStream() throws SQLException {
        givenIdAndName(Types.LONGVARCHAR, "BLOB SUB_TYPE TEXT");
        when(resultSet.next()).thenReturn(true, false);
        when(resultSet.getObject(1)).thenReturn(1);
        when(resultSet.getCharacterStream(2)).thenReturn(new StringReader("x".repeat(1_000)));

        MappedRows mapped = new ResultSetMapper(PLAIN_DIALECT).map(resultSet, connection, valueLength(10));

        assertThat(mapped.rows().get(0).get("name")).isEqualTo("x".repeat(10));
        assertThat(mapped.truncatedValues()).isEqualTo(1);
        verify(resultSet, never()).getObject(2);
    }

    @Test
    void readsLongNationalCharacterColumnsThroughABoundedStream() throws SQLException {
        givenIdAndName(Types.LONGNVARCHAR, "LONG NVARCHAR");
        when(resultSet.next()).thenReturn(true, false);
        when(resultSet.getObject(1)).thenReturn(1);
        when(resultSet.getCharacterStream(2)).thenReturn(new StringReader("abc"));

        MappedRows mapped = new ResultSetMapper(PLAIN_DIALECT).map(resultSet, connection, valueLength(10));

        assertThat(mapped.rows().get(0).get("name")).isEqualTo("abc");
        assertThat(mapped.truncatedValues()).isZero();
    }

    @Test
    void readsLongBinaryColumnsThroughABoundedStream() throws SQLException {
        givenIdAndName(Types.LONGVARBINARY, "LONG RAW");
        when(resultSet.next()).thenReturn(true, false);
        when(resultSet.getObject(1)).thenReturn(1);
        when(resultSet.getBinaryStream(2)).thenReturn(new ByteArrayInputStream(new byte[1_000]));

        MappedRows mapped = new ResultSetMapper(PLAIN_DIALECT).map(resultSet, connection, valueLength(10));

        assertThat(mapped.rows().get(0).get("name")).isEqualTo(new byte[10]);
        assertThat(mapped.truncatedValues()).isEqualTo(1);
        verify(resultSet, never()).getObject(2);
    }

    @Test
    void nullLongColumnsStayNull() throws SQLException {
        givenIdAndName(Types.LONGVARCHAR, "LONG");
        when(resultSet.next()).thenReturn(true, false);
        when(resultSet.getObject(1)).thenReturn(1);
        when(resultSet.getCharacterStream(2)).thenReturn(null);

        MappedRows mapped = new ResultSetMapper(PLAIN_DIALECT).map(resultSet, connection, valueLength(10));

        assertThat(mapped.rows().get(0).get("name")).isNull();
    }
}
