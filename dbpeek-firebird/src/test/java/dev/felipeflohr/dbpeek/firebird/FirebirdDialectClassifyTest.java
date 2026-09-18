package dev.felipeflohr.dbpeek.firebird;

import dev.felipeflohr.dbpeek.api.ErrorKind;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

class FirebirdDialectClassifyTest {

    @Test
    void tableUnknownIsUnknownIdentifier() {
        assertThat(FirebirdDialect.INSTANCE.classify(new SQLException("x", "42S02")))
                .isEqualTo(ErrorKind.UNKNOWN_IDENTIFIER);
    }

    @Test
    void columnUnknownIsUnknownIdentifier() {
        assertThat(FirebirdDialect.INSTANCE.classify(new SQLException("x", "42S22")))
                .isEqualTo(ErrorKind.UNKNOWN_IDENTIFIER);
    }

    @Test
    void permissionDeniedIsPermission() {
        assertThat(FirebirdDialect.INSTANCE.classify(new SQLException("x", "28000")))
                .isEqualTo(ErrorKind.PERMISSION);
    }

    @Test
    void statementTimeoutIsTimeout() {
        assertThat(FirebirdDialect.INSTANCE.classify(new SQLException("x", "HY008")))
                .isEqualTo(ErrorKind.TIMEOUT);
    }

    @Test
    void anythingElseIsOther() {
        assertThat(FirebirdDialect.INSTANCE.classify(new SQLException("x", "00000")))
                .isEqualTo(ErrorKind.OTHER);
    }

    @Test
    void nullSqlStateIsOther() {
        assertThat(FirebirdDialect.INSTANCE.classify(new SQLException("x", (String) null)))
                .isEqualTo(ErrorKind.OTHER);
    }
}
