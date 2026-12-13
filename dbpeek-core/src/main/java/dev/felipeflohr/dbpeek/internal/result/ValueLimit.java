package dev.felipeflohr.dbpeek.internal.result;

import org.jspecify.annotations.Nullable;

import java.util.Arrays;

final class ValueLimit {

    private final int maxLength;
    private int truncatedValues;

    ValueLimit(int maxLength) {
        this.maxLength = maxLength;
    }

    int readLength() {
        return maxLength == Integer.MAX_VALUE ? maxLength : maxLength + 1;
    }

    @Nullable Object apply(@Nullable Object value) {
        if (value instanceof String text && text.length() > maxLength) {
            truncatedValues++;
            return text.substring(0, cutPoint(text));
        }
        if (value instanceof byte[] bytes && bytes.length > maxLength) {
            truncatedValues++;
            return Arrays.copyOf(bytes, maxLength);
        }
        return value;
    }

    int truncatedValues() {
        return truncatedValues;
    }

    private int cutPoint(String text) {
        return Character.isHighSurrogate(text.charAt(maxLength - 1)) ? maxLength - 1 : maxLength;
    }
}
