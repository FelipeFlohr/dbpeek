package dev.felipeflohr.dbpeek.internal.connection;

import dev.felipeflohr.dbpeek.api.ConnectionException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DriverLoaderTest {

    @Test
    void instantiatesTheDriverClass() {
        assertThat(DriverLoader.load(StubDriver.class.getName())).isInstanceOf(StubDriver.class);
    }

    @Test
    void failsWhenTheClassIsMissing() {
        assertThatThrownBy(() -> DriverLoader.load("no.such.Driver"))
                .isInstanceOf(ConnectionException.class)
                .hasMessageContaining("no.such.Driver");
    }

    @Test
    void failsWhenTheClassIsNotADriver() {
        assertThatThrownBy(() -> DriverLoader.load(String.class.getName()))
                .isInstanceOf(ConnectionException.class)
                .hasMessageContaining(String.class.getName());
    }
}
