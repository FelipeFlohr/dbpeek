package dev.felipeflohr.dbpeek.api;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class QueryLimitsTest {

    @Test
    void keepsTimeoutAndMaxRows() {
        QueryLimits limits = new QueryLimits(Duration.ofSeconds(2), 5);

        assertThat(limits.timeout()).isEqualTo(Duration.ofSeconds(2));
        assertThat(limits.maxRows()).isEqualTo(5);
    }

    @Test
    void twoArgumentLimitsUseTheDefaultValueLength() {
        QueryLimits limits = new QueryLimits(Duration.ofSeconds(2), 5);

        assertThat(limits.maxValueLength()).isEqualTo(QueryLimits.DEFAULT_MAX_VALUE_LENGTH).isEqualTo(65_536);
    }

    @Test
    void keepsAnExplicitValueLength() {
        QueryLimits limits = new QueryLimits(Duration.ofSeconds(2), 5, 100);

        assertThat(limits.maxValueLength()).isEqualTo(100);
    }

    @Test
    void rejectsValueLengthBelowOne() {
        assertThatThrownBy(() -> new QueryLimits(Duration.ofSeconds(1), 5, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("maxValueLength");
    }

    @Test
    void rejectsZeroTimeout() {
        assertThatThrownBy(() -> new QueryLimits(Duration.ZERO, 5))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("timeout");
    }

    @Test
    void rejectsNegativeTimeout() {
        assertThatThrownBy(() -> new QueryLimits(Duration.ofSeconds(-1), 5))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("timeout");
    }

    @Test
    void rejectsMaxRowsBelowOne() {
        assertThatThrownBy(() -> new QueryLimits(Duration.ofSeconds(1), 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("maxRows");
    }

    @Test
    void connectionSpecExposesItsLimits() {
        ConnectionSpec spec = ConnectionSpec.builder()
                .url("jdbc:x")
                .username("u")
                .queryTimeout(Duration.ofSeconds(7))
                .maxRows(9)
                .build();

        assertThat(spec.limits()).isEqualTo(new QueryLimits(Duration.ofSeconds(7), 9));
    }
}
