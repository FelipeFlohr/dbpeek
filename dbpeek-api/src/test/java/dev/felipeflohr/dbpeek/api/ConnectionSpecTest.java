package dev.felipeflohr.dbpeek.api;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;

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

    @Test
    void propertiesDefaultToEmpty() {
        assertThat(minimal().build().properties()).isEmpty();
    }

    @Test
    void propertiesAreCopiedAndImmutable() {
        Map<String, String> source = new HashMap<>(Map.of("ssl", "true"));
        ConnectionSpec spec = minimal().properties(source).build();

        source.put("other", "x");

        assertThat(spec.properties()).containsExactly(entry("ssl", "true"));
        assertThatThrownBy(() -> spec.properties().put("a", "b")).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void toStringMasksPropertyValues() {
        ConnectionSpec spec = minimal().password("secret").properties(Map.of("sslpassword", "hunter2")).build();

        assertThat(spec.toString()).contains("sslpassword=****").doesNotContain("hunter2").doesNotContain("secret");
    }

    @Test
    void rejectsNullPassword() {
        assertThatThrownBy(() -> minimal().password(null).build())
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("password");
    }

    @Test
    void rejectsNullProperties() {
        assertThatThrownBy(() -> minimal().properties(null).build())
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("properties");
    }

    private static ConnectionSpec.ConnectionSpecBuilder minimal() {
        return ConnectionSpec.builder().url("jdbc:x").username("u");
    }
}
