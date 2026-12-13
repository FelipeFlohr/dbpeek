package dev.felipeflohr.dbpeek.internal.result;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class ValueLimitTest {

    @Test
    void readsOneUnitMoreThanTheLimitSoCutsCanBeDetected() {
        assertThat(new ValueLimit(10).readLength()).isEqualTo(11);
    }

    @Test
    void readLengthNeverOverflows() {
        assertThat(new ValueLimit(Integer.MAX_VALUE).readLength()).isEqualTo(Integer.MAX_VALUE);
    }

    @Test
    void keepsValuesWithinTheLimit() {
        ValueLimit limit = new ValueLimit(3);

        assertThat(limit.apply("abc")).isEqualTo("abc");
        assertThat(limit.apply(new byte[]{1, 2, 3})).isEqualTo(new byte[]{1, 2, 3});
        assertThat(limit.apply(null)).isNull();
        assertThat(limit.apply(new BigDecimal("12345.678"))).isEqualTo(new BigDecimal("12345.678"));
        assertThat(limit.truncatedValues()).isZero();
    }

    @Test
    void cutsLongTextAndCountsIt() {
        ValueLimit limit = new ValueLimit(3);

        assertThat(limit.apply("abcdef")).isEqualTo("abc");
        assertThat(limit.truncatedValues()).isEqualTo(1);
    }

    @Test
    void cutsLongBinaryAndCountsIt() {
        ValueLimit limit = new ValueLimit(2);

        assertThat(limit.apply(new byte[]{1, 2, 3})).isEqualTo(new byte[]{1, 2});
        assertThat(limit.truncatedValues()).isEqualTo(1);
    }

    @Test
    void countsEveryCutValue() {
        ValueLimit limit = new ValueLimit(1);

        limit.apply("ab");
        limit.apply("cd");
        limit.apply("e");

        assertThat(limit.truncatedValues()).isEqualTo(2);
    }

    @Test
    void neverSplitsASurrogatePair() {
        ValueLimit limit = new ValueLimit(2);

        assertThat(limit.apply("a😀b")).isEqualTo("a");
        assertThat(limit.truncatedValues()).isEqualTo(1);
    }
}
