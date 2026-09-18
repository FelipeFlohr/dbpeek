package dev.felipeflohr.dbpeek.oracle;

import dev.felipeflohr.dbpeek.api.ErrorKind;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

class OracleDialectClassifyTest {

    @Test
    void tableDoesNotExistIsUnknownIdentifier() {
        assertThat(OracleDialect.INSTANCE.classify(new SQLException("x", "42000", 942)))
                .isEqualTo(ErrorKind.UNKNOWN_IDENTIFIER);
    }

    @Test
    void invalidIdentifierIsUnknownIdentifier() {
        assertThat(OracleDialect.INSTANCE.classify(new SQLException("x", "42000", 904)))
                .isEqualTo(ErrorKind.UNKNOWN_IDENTIFIER);
    }

    @Test
    void insufficientPrivilegesIsPermission() {
        assertThat(OracleDialect.INSTANCE.classify(new SQLException("x", "42000", 1031)))
                .isEqualTo(ErrorKind.PERMISSION);
    }

    @Test
    void userRequestedCancelIsTimeout() {
        assertThat(OracleDialect.INSTANCE.classify(new SQLException("x", "42000", 1013)))
                .isEqualTo(ErrorKind.TIMEOUT);
    }

    @Test
    void anythingElseIsOther() {
        assertThat(OracleDialect.INSTANCE.classify(new SQLException("x", "42000", 1)))
                .isEqualTo(ErrorKind.OTHER);
    }
}
