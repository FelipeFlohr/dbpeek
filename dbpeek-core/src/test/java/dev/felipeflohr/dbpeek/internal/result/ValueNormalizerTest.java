package dev.felipeflohr.dbpeek.internal.result;

import org.junit.jupiter.api.Test;

import java.io.StringReader;
import java.math.BigDecimal;
import java.sql.Blob;
import java.sql.Clob;
import java.sql.Date;
import java.sql.SQLException;
import java.sql.SQLXML;
import java.sql.Time;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ValueNormalizerTest {

    private static final int READ_LENGTH = 100;
    private static final long BEYOND_INT_RANGE = 3_000_000_000L;

    private final ValueNormalizer normalizer = new ValueNormalizer();

    @Test
    void convertsClobToStringAndFreesIt() throws SQLException {
        Clob clob = mock(Clob.class);
        when(clob.length()).thenReturn(5L);
        when(clob.getSubString(1, 5)).thenReturn("hello");

        assertThat(normalizer.fromJdbc(clob, READ_LENGTH)).isEqualTo("hello");
        verify(clob).free();
    }

    @Test
    void readsOnlyTheReadLengthOfAHugeClob() throws SQLException {
        Clob clob = mock(Clob.class);
        when(clob.length()).thenReturn(BEYOND_INT_RANGE);
        when(clob.getSubString(1, READ_LENGTH)).thenReturn("x".repeat(READ_LENGTH));

        assertThat(normalizer.fromJdbc(clob, READ_LENGTH)).asString().hasSize(READ_LENGTH);
        verify(clob).free();
    }

    @Test
    void freesTheClobWhenReadingFails() throws SQLException {
        Clob clob = mock(Clob.class);
        SQLException failure = new SQLException("read failed");
        when(clob.length()).thenReturn(5L);
        when(clob.getSubString(1, 5)).thenThrow(failure);

        assertThatThrownBy(() -> normalizer.fromJdbc(clob, READ_LENGTH)).isSameAs(failure);
        verify(clob).free();
    }

    @Test
    void keepsTheReadFailureWhenFreeingAlsoFails() throws SQLException {
        Clob clob = mock(Clob.class);
        SQLException failure = new SQLException("read failed");
        SQLException freeFailure = new SQLException("free failed");
        when(clob.length()).thenReturn(5L);
        when(clob.getSubString(1, 5)).thenThrow(failure);
        doThrow(freeFailure).when(clob).free();

        assertThatThrownBy(() -> normalizer.fromJdbc(clob, READ_LENGTH))
                .isSameAs(failure)
                .hasSuppressedException(freeFailure);
    }

    @Test
    void convertsBlobToBytesAndFreesIt() throws SQLException {
        Blob blob = mock(Blob.class);
        when(blob.length()).thenReturn(2L);
        when(blob.getBytes(1, 2)).thenReturn(new byte[]{1, 2});

        assertThat(normalizer.fromJdbc(blob, READ_LENGTH)).isEqualTo(new byte[]{1, 2});
        verify(blob).free();
    }

    @Test
    void readsOnlyTheReadLengthOfAHugeBlob() throws SQLException {
        Blob blob = mock(Blob.class);
        when(blob.length()).thenReturn(BEYOND_INT_RANGE);
        when(blob.getBytes(1, READ_LENGTH)).thenReturn(new byte[READ_LENGTH]);

        assertThat(normalizer.fromJdbc(blob, READ_LENGTH)).isEqualTo(new byte[READ_LENGTH]);
        verify(blob).free();
    }

    @Test
    void convertsSqlXmlToStringReadingOnlyTheReadLength() throws SQLException {
        SQLXML xml = mock(SQLXML.class);
        when(xml.getCharacterStream()).thenReturn(new StringReader("<a>1</a>"));

        assertThat(normalizer.fromJdbc(xml, 4)).isEqualTo("<a>1");
        verify(xml).free();
    }

    @Test
    void convertsSqlTemporalTypesToJavaTime() throws SQLException {
        LocalDateTime dateTime = LocalDateTime.of(2024, 1, 2, 3, 4, 5);

        assertThat(normalizer.fromJdbc(Timestamp.valueOf(dateTime), READ_LENGTH)).isEqualTo(dateTime);
        assertThat(normalizer.fromJdbc(Date.valueOf(LocalDate.of(2024, 1, 2)), READ_LENGTH)).isEqualTo(LocalDate.of(2024, 1, 2));
        assertThat(normalizer.fromJdbc(Time.valueOf(LocalTime.of(3, 4, 5)), READ_LENGTH)).isEqualTo(LocalTime.of(3, 4, 5));
    }

    @Test
    void leavesEverythingElseUntouched() throws SQLException {
        assertThat(normalizer.fromJdbc(null, READ_LENGTH)).isNull();
        assertThat(normalizer.fromJdbc(42, READ_LENGTH)).isEqualTo(42);
        assertThat(normalizer.fromJdbc("text", READ_LENGTH)).isEqualTo("text");
    }

    @Test
    void keepsSupportedTypes() {
        OffsetDateTime offset = OffsetDateTime.of(2024, 1, 2, 3, 4, 5, 0, ZoneOffset.UTC);
        byte[] bytes = {1};

        assertThat(normalizer.coerceToSupported(null)).isNull();
        assertThat(normalizer.coerceToSupported("s")).isEqualTo("s");
        assertThat(normalizer.coerceToSupported(1)).isEqualTo(1);
        assertThat(normalizer.coerceToSupported(new BigDecimal("1.5"))).isEqualTo(new BigDecimal("1.5"));
        assertThat(normalizer.coerceToSupported(true)).isEqualTo(true);
        assertThat(normalizer.coerceToSupported(LocalDate.of(2024, 1, 2))).isEqualTo(LocalDate.of(2024, 1, 2));
        assertThat(normalizer.coerceToSupported(offset)).isEqualTo(offset);
        assertThat(normalizer.coerceToSupported(bytes)).isSameAs(bytes);
    }

    @Test
    void turnsUnsupportedTypesIntoStrings() {
        UUID uuid = UUID.fromString("123e4567-e89b-12d3-a456-426614174000");

        assertThat(normalizer.coerceToSupported(uuid)).isEqualTo("123e4567-e89b-12d3-a456-426614174000");
        assertThat(normalizer.coerceToSupported(new Object() {
            @Override
            public String toString() {
                return "custom";
            }
        })).isEqualTo("custom");
    }
}
