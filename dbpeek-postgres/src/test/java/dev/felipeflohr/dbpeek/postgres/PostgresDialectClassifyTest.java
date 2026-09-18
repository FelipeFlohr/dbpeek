package dev.felipeflohr.dbpeek.postgres;

import dev.felipeflohr.dbpeek.api.ErrorKind;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

class PostgresDialectClassifyTest {

    @Test
    void undefinedTableIsUnknownIdentifier() {
        assertThat(PostgresDialect.INSTANCE.classify(new SQLException("x", "42P01", 0)))
                .isEqualTo(ErrorKind.UNKNOWN_IDENTIFIER);
    }

    @Test
    void undefinedColumnIsUnknownIdentifier() {
        assertThat(PostgresDialect.INSTANCE.classify(new SQLException("x", "42703", 0)))
                .isEqualTo(ErrorKind.UNKNOWN_IDENTIFIER);
    }

    @Test
    void insufficientPrivilegeIsPermission() {
        assertThat(PostgresDialect.INSTANCE.classify(new SQLException("x", "42501", 0)))
                .isEqualTo(ErrorKind.PERMISSION);
    }

    @Test
    void queryCanceledIsTimeout() {
        assertThat(PostgresDialect.INSTANCE.classify(new SQLException("x", "57014", 0)))
                .isEqualTo(ErrorKind.TIMEOUT);
    }

    @Test
    void anythingElseIsOther() {
        assertThat(PostgresDialect.INSTANCE.classify(new SQLException("x", "23505", 0)))
                .isEqualTo(ErrorKind.OTHER);
    }

    @Test
    void nullSqlStateIsOther() {
        assertThat(PostgresDialect.INSTANCE.classify(new SQLException("x", null, 0)))
                .isEqualTo(ErrorKind.OTHER);
    }
}
