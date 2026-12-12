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
    void neverAsksTheDriverToSwitchTheSessionCharacteristics() {
        assertThat(PostgresDialect.INSTANCE.connectionProperties()).doesNotContainKey("readOnlyMode");
    }
}
