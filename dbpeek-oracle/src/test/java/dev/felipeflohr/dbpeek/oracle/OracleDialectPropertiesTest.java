package dev.felipeflohr.dbpeek.oracle;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OracleDialectPropertiesTest {

    @Test
    void forcesInBandBreaksSoCancellationWorksThroughForwardedPorts() {
        assertThat(OracleDialect.INSTANCE.connectionProperties())
                .containsEntry("oracle.net.disableOob", "true");
    }

    @Test
    void sendsTheSessionTimeZoneAsAnOffsetSoOldServersAcceptAnyJvmZone() {
        assertThat(OracleDialect.INSTANCE.connectionProperties())
                .containsEntry("oracle.jdbc.timezoneAsRegion", "false");
    }
}
