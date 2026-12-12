package dev.felipeflohr.dbpeek.postgres;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class PostgresDialectPropertiesTest {

    @Test
    void forcesDriverAndSessionLevelReadOnly() {
        assertThat(PostgresDialect.INSTANCE.connectionProperties()).isEqualTo(Map.of(
                "readOnly", "true",
                "options", "-c default_transaction_read_only=on"
        ));
    }

    @Test
    void keepsTheCallersOptionsAndAppendsTheReadOnlySession() {
        Map<String, String> forced = PostgresDialect.INSTANCE.connectionProperties(Map.of("options", "-c search_path=sales"));

        assertThat(forced).containsEntry("options", "-c search_path=sales -c default_transaction_read_only=on");
        assertThat(forced).containsEntry("readOnly", "true");
    }

    @Test
    void readOnlySessionComesAfterACallerTurningItOff() {
        Map<String, String> forced = PostgresDialect.INSTANCE.connectionProperties(Map.of("options", "-c default_transaction_read_only=off"));

        assertThat(forced.get("options")).endsWith("-c default_transaction_read_only=on");
    }

    @Test
    void neverAsksTheDriverToSwitchTheSessionCharacteristics() {
        assertThat(PostgresDialect.INSTANCE.connectionProperties()).doesNotContainKey("readOnlyMode");
    }
}
