package dev.felipeflohr.dbpeek.oracle;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class OracleDialectPropertiesTest {

    @Test
    void forcesInBandBreaksSoCancellationWorksThroughForwardedPorts() {
        assertThat(OracleDialect.INSTANCE.connectionProperties())
                .isEqualTo(Map.of("oracle.net.disableOob", "true"));
    }
}
