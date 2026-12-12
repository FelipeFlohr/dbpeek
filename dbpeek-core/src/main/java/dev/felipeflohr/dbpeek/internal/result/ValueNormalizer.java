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

    @Nullable Object fromJdbc(@Nullable Object value) throws SQLException {
        if (value instanceof Clob clob) {
            return clob.getSubString(1, Math.toIntExact(clob.length()));
        }
        if (value instanceof Blob blob) {
            return blob.getBytes(1, Math.toIntExact(blob.length()));
        }
        if (value instanceof SQLXML xml) {
            return xml.getString();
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
