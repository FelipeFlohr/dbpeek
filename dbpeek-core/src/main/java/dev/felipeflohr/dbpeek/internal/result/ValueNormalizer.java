package dev.felipeflohr.dbpeek.internal.result;

import org.jspecify.annotations.Nullable;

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
import java.util.List;

final class ValueNormalizer {

    private static final List<Class<?>> SUPPORTED_TYPES = List.of(
            String.class, Number.class, Boolean.class,
            LocalDate.class, LocalTime.class, LocalDateTime.class, OffsetDateTime.class,
            byte[].class
    );

    @Nullable Object fromJdbc(@Nullable Object value, int readLength) throws SQLException {
        if (value instanceof Clob clob) {
            return BoundedReads.clob(clob, readLength);
        }
        if (value instanceof Blob blob) {
            return BoundedReads.blob(blob, readLength);
        }
        if (value instanceof SQLXML xml) {
            return BoundedReads.xml(xml, readLength);
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        if (value instanceof Date date) {
            return date.toLocalDate();
        }
        if (value instanceof Time time) {
            return time.toLocalTime();
        }
        return value;
    }

    @Nullable Object coerceToSupported(@Nullable Object value) {
        if (value == null || isSupported(value)) {
            return value;
        }
        return value.toString();
    }

    private static boolean isSupported(Object value) {
        return SUPPORTED_TYPES.stream().anyMatch(type -> type.isInstance(value));
    }
}
