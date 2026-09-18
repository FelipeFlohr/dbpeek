package dev.felipeflohr.dbpeek.internal.execution;

import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.api.ErrorKind;
import dev.felipeflohr.dbpeek.api.QueryExecutionException;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.sql.SQLTimeoutException;

import static org.assertj.core.api.Assertions.assertThat;

class SqlExceptionClassifierTest {

    private static final Dialect PERMISSION_DIALECT = new Dialect() {
        @Override
        public String driverClassName() {
            return "test.Driver";
        }

        @Override
        public ErrorKind classify(SQLException exception) {
            return ErrorKind.PERMISSION;
        }
    };

    private final SqlExceptionClassifier classifier = new SqlExceptionClassifier(PERMISSION_DIALECT);

    @Test
    void delegatesToTheDialectAndCopiesDatabaseDetails() {
        SQLException cause = new SQLException("denied", "42501", 7);

        QueryExecutionException ex = classifier.classify(cause);

        assertThat(ex.kind()).isEqualTo(ErrorKind.PERMISSION);
        assertThat(ex.sqlState()).isEqualTo("42501");
        assertThat(ex.vendorCode()).isEqualTo(7);
        assertThat(ex).hasMessage("denied").hasCause(cause);
    }

    @Test
    void classifiesTimeoutsBeforeAskingTheDialect() {
        QueryExecutionException ex = classifier.classify(new SQLTimeoutException("slow"));

        assertThat(ex.kind()).isEqualTo(ErrorKind.TIMEOUT);
    }

    @Test
    void fallsBackToExceptionTypeWhenMessageIsMissing() {
        QueryExecutionException ex = classifier.classify(new SQLException((String) null));

        assertThat(ex).hasMessage("SQLException");
    }
}
