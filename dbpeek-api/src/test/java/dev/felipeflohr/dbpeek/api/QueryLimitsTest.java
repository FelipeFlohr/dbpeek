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
