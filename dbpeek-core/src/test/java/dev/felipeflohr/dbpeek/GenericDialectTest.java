package dev.felipeflohr.dbpeek;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GenericDialectTest {

    @Test
    void exposesTheDriverAndAcceptsAnyUrl() {
        GenericDialect dialect = new GenericDialect("com.example.Driver");

        assertThat(dialect.driverClassName()).isEqualTo("com.example.Driver");
        assertThat(dialect.accepts("jdbc:anything://x")).isTrue();
        assertThat(dialect.forbiddenFunctions()).isEmpty();
    }

    @Test
    void rejectsBlankDriverClassName() {
        assertThatThrownBy(() -> new GenericDialect(" "))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
