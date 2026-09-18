package dev.felipeflohr.dbpeek.api;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ConnectionSpecTest {

    @Test
    void appliesDefaultsForTimeoutAndMaxRows() {
        ConnectionSpec spec = ConnectionSpec.builder()
                .url("jdbc:postgresql://localhost/db")
                .username("reader")
                .password("secret")
                .build();

        assertThat(spec.queryTimeout()).isEqualTo(Duration.ofSeconds(30));
        assertThat(spec.maxRows()).isEqualTo(1_000);
    }

    @Test
    void keepsExplicitValues() {
        ConnectionSpec spec = ConnectionSpec.builder()
                .url("jdbc:postgresql://localhost/db")
                .username("reader")
                .password("secret")
                .queryTimeout(Duration.ofSeconds(5))
                .maxRows(10)
                .build();

        assertThat(spec.url()).isEqualTo("jdbc:postgresql://localhost/db");
        assertThat(spec.username()).isEqualTo("reader");
        assertThat(spec.password()).isEqualTo("secret");
        assertThat(spec.queryTimeout()).isEqualTo(Duration.ofSeconds(5));
        assertThat(spec.maxRows()).isEqualTo(10);
    }

    @Test
    void allowsEmptyPassword() {
        ConnectionSpec spec = ConnectionSpec.builder()
                .url("jdbc:postgresql://localhost/db")
                .username("reader")
                .build();

        assertThat(spec.password()).isEmpty();
    }

    @Test
    void rejectsBlankUrl() {
        assertThatThrownBy(() -> ConnectionSpec.builder().url("  ").username("u").build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("url");
    }

    @Test
    void rejectsMissingUrl() {
        assertThatThrownBy(() -> ConnectionSpec.builder().username("u").build())
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("url");
    }

    @Test
    void rejectsMissingUsername() {
        assertThatThrownBy(() -> ConnectionSpec.builder().url("jdbc:x").build())
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("username");
    }

    @Test
    void rejectsNonPositiveTimeout() {
        assertThatThrownBy(() -> minimal().queryTimeout(Duration.ZERO).build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("queryTimeout");
    }

    @Test
    void rejectsNegativeTimeout() {
        assertThatThrownBy(() -> minimal().queryTimeout(Duration.ofSeconds(-1)).build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("queryTimeout");
    }

    @Test
    void rejectsNonPositiveMaxRows() {
        assertThatThrownBy(() -> minimal().maxRows(0).build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("maxRows");
    }

    @Test
    void toStringDoesNotLeakPassword() {
        ConnectionSpec spec = minimal().password("hunter2").build();

        assertThat(spec.toString()).doesNotContain("hunter2");
    }

    private static ConnectionSpec.ConnectionSpecBuilder minimal() {
        return ConnectionSpec.builder().url("jdbc:x").username("u");
    }
}
