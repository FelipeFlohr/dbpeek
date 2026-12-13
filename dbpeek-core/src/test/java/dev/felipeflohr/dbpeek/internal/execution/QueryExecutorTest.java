package dev.felipeflohr.dbpeek.internal.execution;

import dev.felipeflohr.dbpeek.api.Column;
import dev.felipeflohr.dbpeek.api.ConnectionException;
import dev.felipeflohr.dbpeek.api.ConnectionSpec;
import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.api.ErrorKind;
import dev.felipeflohr.dbpeek.api.QueryExecutionException;
import dev.felipeflohr.dbpeek.api.QueryLimits;
import dev.felipeflohr.dbpeek.api.QueryResult;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.SQLTimeoutException;
import java.sql.Statement;
import java.sql.Types;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QueryExecutorTest {

    private static final String SQL = "select id from t";
    private static final Duration SLOW_CANCEL = Duration.ofMillis(300);

    static class StubDialect implements Dialect {
        @Override
        public String driverClassName() {
            return "test.Driver";
        }

        @Override
        public ErrorKind classify(SQLException exception) {
            return "42P01".equals(exception.getSQLState()) ? ErrorKind.UNKNOWN_IDENTIFIER : ErrorKind.OTHER;
        }
    }

    @Mock
    private Connection connection;
    @Mock
    private Statement statement;
    @Mock
    private ResultSet resultSet;
    @Mock
    private ResultSetMetaData metaData;

    private Dialect dialect;
    private ConnectionSpec spec;

    @BeforeEach
    void setUp() {
        dialect = spy(new StubDialect());
        spec = ConnectionSpec.builder().url("jdbc:test").username("u").maxRows(1_000).build();
    }

    private void givenStatement() throws SQLException {
        when(connection.createStatement()).thenReturn(statement);
    }

    private void givenOneRow() throws SQLException {
        givenStatement();
        when(statement.executeQuery(SQL)).thenReturn(resultSet);
        when(resultSet.getMetaData()).thenReturn(metaData);
        when(metaData.getColumnCount()).thenReturn(1);
        when(metaData.getColumnLabel(1)).thenReturn("id");
        when(metaData.getColumnTypeName(1)).thenReturn("int4");
        when(metaData.getColumnType(1)).thenReturn(Types.INTEGER);
        when(resultSet.next()).thenReturn(true, false);
        when(resultSet.getObject(1)).thenReturn(42);
    }

    @Test
    void returnsMappedResultWithElapsedTime() throws SQLException {
        givenOneRow();

        QueryResult result = new QueryExecutor(dialect).execute(connection, SQL, spec.limits());

        assertThat(result.columns()).containsExactly(new Column("id", "int4", Types.INTEGER));
        assertThat(result.rows()).hasSize(1);
        assertThat(result.rows().get(0).get("id")).isEqualTo(42);
        assertThat(result.truncated()).isFalse();
        assertThat(result.elapsed()).isGreaterThanOrEqualTo(Duration.ZERO);
        assertThat(result.truncatedValues()).isZero();
    }

    @Test
    void reportsValuesCutToTheValueLimit() throws SQLException {
        givenOneRow();
        when(resultSet.getObject(1)).thenReturn("abcdef");

        QueryResult result = new QueryExecutor(dialect).execute(connection, SQL, new QueryLimits(Duration.ofSeconds(2), 5, 3));

        assertThat(result.rows().get(0).get("id")).isEqualTo("abc");
        assertThat(result.truncatedValues()).isEqualTo(1);
    }

    @Test
    void configuresTimeoutMaxRowsAndFetchSize() throws SQLException {
        givenOneRow();

        new QueryExecutor(dialect).execute(connection, SQL, spec.limits());

        verify(statement).setQueryTimeout(30);
        verify(statement).setMaxRows(1_001);
        verify(statement).setFetchSize(500);
    }

    @Test
    void neverUsesAZeroTimeout() throws SQLException {
        givenOneRow();
        ConnectionSpec subSecond = ConnectionSpec.builder()
                .url("jdbc:test").username("u").queryTimeout(Duration.ofMillis(200)).maxRows(5).build();

        new QueryExecutor(dialect).execute(connection, SQL, subSecond.limits());

        verify(statement).setQueryTimeout(1);
        verify(statement).setMaxRows(6);
        verify(statement).setFetchSize(6);
    }

    @Test
    void perCallLimitsOverrideTheSpec() throws SQLException {
        givenOneRow();

        new QueryExecutor(dialect).execute(connection, SQL, new QueryLimits(Duration.ofSeconds(2), 5));

        verify(statement).setQueryTimeout(2);
        verify(statement).setMaxRows(6);
        verify(statement).setFetchSize(6);
    }

    @Test
    void beginsReadOnlyTransactionBeforeExecutingAndRollsBackAfter() throws SQLException {
        givenOneRow();

        new QueryExecutor(dialect).execute(connection, SQL, spec.limits());

        InOrder inOrder = inOrder(dialect, statement, resultSet, connection);
        inOrder.verify(dialect).beginReadOnlyTransaction(connection);
        inOrder.verify(statement).executeQuery(SQL);
        inOrder.verify(resultSet).close();
        inOrder.verify(statement).close();
        inOrder.verify(connection).rollback();
    }

    @Test
    void classifiesDatabaseFailuresAndStillRollsBack() throws SQLException {
        givenStatement();
        when(statement.executeQuery(SQL)).thenThrow(new SQLException("no such table", "42P01", 0));

        assertThatThrownBy(() -> new QueryExecutor(dialect).execute(connection, SQL, spec.limits()))
                .isInstanceOf(QueryExecutionException.class)
                .extracting("kind").isEqualTo(ErrorKind.UNKNOWN_IDENTIFIER);
        verify(connection).rollback();
    }

    @Test
    void classifiesTimeoutsAsTimeout() throws SQLException {
        givenStatement();
        when(statement.executeQuery(SQL)).thenThrow(new SQLTimeoutException("cancelled"));

        assertThatThrownBy(() -> new QueryExecutor(dialect).execute(connection, SQL, spec.limits()))
                .isInstanceOf(QueryExecutionException.class)
                .extracting("kind").isEqualTo(ErrorKind.TIMEOUT);
    }

    @Test
    void cancelsTheStatementWhenTheDriverIgnoresTheTimeout() throws SQLException {
        givenStatement();
        CountDownLatch cancelled = new CountDownLatch(1);
        doAnswer(invocation -> {
            cancelled.countDown();
            return null;
        }).when(statement).cancel();
        when(statement.executeQuery(SQL)).thenAnswer(invocation -> {
            cancelled.await(10, TimeUnit.SECONDS);
            throw new SQLException("operation was cancelled", "HY008", 0);
        });

        assertThatThrownBy(() -> new QueryExecutor(dialect).execute(connection, SQL, new QueryLimits(Duration.ofSeconds(1), 5)))
                .isInstanceOf(QueryExecutionException.class)
                .extracting("kind").isEqualTo(ErrorKind.TIMEOUT);
        verify(statement).cancel();
        verify(connection).rollback();
    }

    @Test
    void errorDeliveredWhileTheCancelIsStillRunningIsATimeoutAndRollbackWaitsForTheCancel() throws SQLException {
        givenStatement();
        CountDownLatch cancelStarted = new CountDownLatch(1);
        AtomicBoolean cancelReturned = new AtomicBoolean();
        AtomicBoolean rolledBackDuringCancel = new AtomicBoolean();
        doAnswer(invocation -> {
            cancelStarted.countDown();
            Thread.sleep(SLOW_CANCEL.toMillis());
            cancelReturned.set(true);
            return null;
        }).when(statement).cancel();
        when(statement.executeQuery(SQL)).thenAnswer(invocation -> {
            cancelStarted.await(10, TimeUnit.SECONDS);
            throw new SQLException("operation was cancelled", "HY008", 0);
        });
        doAnswer(invocation -> {
            rolledBackDuringCancel.set(!cancelReturned.get());
            return null;
        }).when(connection).rollback();

        assertThatThrownBy(() -> new QueryExecutor(dialect).execute(connection, SQL, new QueryLimits(Duration.ofSeconds(1), 5)))
                .isInstanceOf(QueryExecutionException.class)
                .extracting("kind").isEqualTo(ErrorKind.TIMEOUT);
        assertThat(rolledBackDuringCancel).isFalse();
    }

    @Test
    void failedCancellationLeavesTheErrorToTheDialect() throws SQLException {
        givenStatement();
        CountDownLatch cancelAttempted = new CountDownLatch(1);
        doAnswer(invocation -> {
            cancelAttempted.countDown();
            throw new SQLException("cancel not supported");
        }).when(statement).cancel();
        when(statement.executeQuery(SQL)).thenAnswer(invocation -> {
            cancelAttempted.await(10, TimeUnit.SECONDS);
            throw new SQLException("no such table", "42P01", 0);
        });

        assertThatThrownBy(() -> new QueryExecutor(dialect).execute(connection, SQL, new QueryLimits(Duration.ofSeconds(1), 5)))
                .isInstanceOf(QueryExecutionException.class)
                .extracting("kind").isEqualTo(ErrorKind.UNKNOWN_IDENTIFIER);
    }

    @Test
    void leavesQueriesThatFinishInTimeAlone() throws SQLException {
        givenOneRow();

        new QueryExecutor(dialect).execute(connection, SQL, spec.limits());

        verify(statement, never()).cancel();
    }

    @Test
    void rollsBackWhenTheReadOnlyHookFails() throws SQLException {
        doThrow(new SQLException("cannot begin", "25000", 0)).when(dialect).beginReadOnlyTransaction(connection);

        assertThatThrownBy(() -> new QueryExecutor(dialect).execute(connection, SQL, spec.limits()))
                .isInstanceOf(QueryExecutionException.class);
        verify(connection).rollback();
        verify(connection, never()).createStatement();
    }

    @Test
    void rollsBackWhenValueNormalizationFails() throws SQLException {
        givenOneRow();
        Dialect explodingDialect = new StubDialect() {
            @Override
            public @Nullable Object normalizeValue(@Nullable Object value, Column column, Connection c) {
                throw new IllegalStateException("boom");
            }
        };

        assertThatThrownBy(() -> new QueryExecutor(explodingDialect).execute(connection, SQL, spec.limits()))
                .isInstanceOf(ConnectionException.class)
                .hasRootCauseInstanceOf(IllegalStateException.class);
        verify(connection).rollback();
    }

    @Test
    void attachesRollbackFailureToTheOriginalError() throws SQLException {
        givenStatement();
        when(statement.executeQuery(anyString())).thenThrow(new SQLException("boom"));
        SQLException rollbackFailure = new SQLException("rollback failed");
        doThrow(rollbackFailure).when(connection).rollback();

        assertThatThrownBy(() -> new QueryExecutor(dialect).execute(connection, SQL, spec.limits()))
                .isInstanceOf(QueryExecutionException.class)
                .hasSuppressedException(rollbackFailure);
    }

    @Test
    void keepsTheOriginalErrorWhenRollbackThrowsUnchecked() throws SQLException {
        givenStatement();
        when(statement.executeQuery(anyString())).thenThrow(new SQLException("no such table", "42P01", 0));
        IllegalStateException rollbackFailure = new IllegalStateException("driver bug");
        doThrow(rollbackFailure).when(connection).rollback();

        assertThatThrownBy(() -> new QueryExecutor(dialect).execute(connection, SQL, spec.limits()))
                .isInstanceOf(QueryExecutionException.class)
                .hasSuppressedException(rollbackFailure);
    }

    @Test
    void runningOutOfMemoryWhileReadingRowsIsAFailedStatement() throws SQLException {
        givenOneRow();
        OutOfMemoryError outOfMemory = new OutOfMemoryError("Java heap space");
        when(resultSet.getObject(1)).thenThrow(outOfMemory);

        assertThatThrownBy(() -> new QueryExecutor(dialect).execute(connection, SQL, spec.limits()))
                .isInstanceOf(QueryExecutionException.class)
                .hasMessageContaining("memory")
                .hasRootCause(outOfMemory)
                .extracting("kind").isEqualTo(ErrorKind.OTHER);
        InOrder inOrder = inOrder(resultSet, statement, connection);
        inOrder.verify(resultSet).close();
        inOrder.verify(statement).close();
        inOrder.verify(connection).rollback();
    }

    @Test
    void otherErrorsStillCloseEverythingRollBackAndPropagate() throws SQLException {
        givenOneRow();
        StackOverflowError overflow = new StackOverflowError("deep");
        when(resultSet.getObject(1)).thenThrow(overflow);

        assertThatThrownBy(() -> new QueryExecutor(dialect).execute(connection, SQL, spec.limits())).isSameAs(overflow);
        InOrder inOrder = inOrder(resultSet, statement, connection);
        inOrder.verify(resultSet).close();
        inOrder.verify(statement).close();
        inOrder.verify(connection).rollback();
    }

    @Test
    void attachesRollbackFailureToAnError() throws SQLException {
        givenOneRow();
        StackOverflowError overflow = new StackOverflowError("deep");
        when(resultSet.getObject(1)).thenThrow(overflow);
        SQLException rollbackFailure = new SQLException("rollback failed");
        doThrow(rollbackFailure).when(connection).rollback();

        assertThatThrownBy(() -> new QueryExecutor(dialect).execute(connection, SQL, spec.limits()))
                .isSameAs(overflow)
                .hasSuppressedException(rollbackFailure);
    }

    @Test
    void cancelThatThrowsUncheckedDoesNotStallTheQuery() throws SQLException {
        givenStatement();
        CountDownLatch cancelAttempted = new CountDownLatch(1);
        doAnswer(invocation -> {
            cancelAttempted.countDown();
            throw new IllegalStateException("driver bug");
        }).when(statement).cancel();
        when(statement.executeQuery(SQL)).thenAnswer(invocation -> {
            cancelAttempted.await(10, TimeUnit.SECONDS);
            throw new SQLException("no such table", "42P01", 0);
        });
        long start = System.nanoTime();

        assertThatThrownBy(() -> new QueryExecutor(dialect).execute(connection, SQL, new QueryLimits(Duration.ofSeconds(1), 5)))
                .isInstanceOf(QueryExecutionException.class)
                .extracting("kind").isEqualTo(ErrorKind.UNKNOWN_IDENTIFIER);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(6));
    }

    @Test
    void reportsRollbackFailureAfterASuccessfulQuery() throws SQLException {
        givenOneRow();
        doThrow(new SQLException("rollback failed")).when(connection).rollback();

        assertThatThrownBy(() -> new QueryExecutor(dialect).execute(connection, SQL, spec.limits()))
                .isInstanceOf(ConnectionException.class)
                .hasMessageContaining("rollback");
    }
}
