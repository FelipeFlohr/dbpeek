package dev.felipeflohr.dbpeek.firebird;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FirebirdDialectPropertiesTest {

    @Test
    void hasNoForcedProperties() {
        assertThat(FirebirdDialect.INSTANCE.connectionProperties()).isEmpty();
    }
}
