package dev.felipeflohr.dbpeek.api;

import org.junit.jupiter.api.Test;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

class ExceptionsTest {

    @Test
    void rejectionMessageNamesLayerAndReason() {
        QueryRejectedException ex = new QueryRejectedException(GuardLayer.LEXICAL, "found ';' outside literals");

        assertThat(ex.layer()).isEqualTo(GuardLayer.LEXICAL);
        assertThat(ex.reason()).isEqualTo("found ';' outside literals");
        assertThat(ex).hasMessage("LEXICAL: found ';' outside literals");
    }

    @Test
    void executionFailureCarriesDatabaseDetails() {
        SQLException cause = new SQLException("relation does not exist", "42P01", 0);
        QueryExecutionException ex = new QueryExecutionException(
                "relation does not exist", "42P01", 0, ErrorKind.UNKNOWN_IDENTIFIER, cause
        );

        assertThat(ex.sqlState()).isEqualTo("42P01");
        assertThat(ex.vendorCode()).isZero();
        assertThat(ex.kind()).isEqualTo(ErrorKind.UNKNOWN_IDENTIFIER);
        assertThat(ex).hasCause(cause);
    }

    @Test
    void allExceptionsShareOneUncheckedRoot() {
        assertThat(new ConnectionException("x")).isInstanceOf(DbPeekException.class);
        assertThat(new QueryRejectedException(GuardLayer.SYNTAX, "x")).isInstanceOf(DbPeekException.class);
        assertThat(DbPeekException.class.getSuperclass()).isEqualTo(RuntimeException.class);
    }
}
