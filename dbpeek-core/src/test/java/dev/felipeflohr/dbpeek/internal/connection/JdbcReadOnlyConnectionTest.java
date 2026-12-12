package dev.felipeflohr.dbpeek.internal.connection;

import dev.felipeflohr.dbpeek.GenericDialect;
import dev.felipeflohr.dbpeek.api.ConnectionException;
import dev.felipeflohr.dbpeek.api.GuardLayer;
import dev.felipeflohr.dbpeek.api.QueryLimits;
import dev.felipeflohr.dbpeek.api.QueryRejectedException;
import dev.felipeflohr.dbpeek.internal.execution.QueryExecutor;
import dev.felipeflohr.dbpeek.internal.guard.QueryGuard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JdbcReadOnlyConnectionTest {

    private static final QueryLimits DEFAULT_LIMITS = new QueryLimits(Duration.ofSeconds(30), 100);
    private static final QueryLimits CALL_LIMITS = new QueryLimits(Duration.ofSeconds(2), 5);

    @Mock
    private Connection connection;

    private QueryExecutor executor;
    private final List<String> guardCalls = new ArrayList<>();

    @BeforeEach
    void setUp() {
        executor = new QueryExecutor(new GenericDialect("test.Driver"));
    }

    private QueryGuard recording(String name) {
        return sql -> guardCalls.add(name);
    }

    private QueryGuard rejecting() {
        return sql -> {
            throw new QueryRejectedException(GuardLayer.LEXICAL, "nope");
        };
    }

    @Test
    void runsGuardsInOrderBeforeTouchingTheDatabase() throws SQLException {
        when(connection.isClosed()).thenReturn(false);
        var readOnly = new JdbcReadOnlyConnection(connection, List.of(recording("first"), recording("second"), rejecting()), executor, DEFAULT_LIMITS);

        assertThatThrownBy(() -> readOnly.query("drop table t")).isInstanceOf(QueryRejectedException.class);

        assertThat(guardCalls).containsExactly("first", "second");
        verify(connection, never()).createStatement();
    }

    @Test
    void queryWithoutLimitsUsesTheDefaultLimits() throws SQLException {
        QueryExecutor recordingExecutor = mock(QueryExecutor.class);
        when(connection.isClosed()).thenReturn(false);

        new JdbcReadOnlyConnection(connection, List.of(), recordingExecutor, DEFAULT_LIMITS).query("select 1");

        verify(recordingExecutor).execute(connection, "select 1", DEFAULT_LIMITS);
    }

    @Test
    void queryWithLimitsPassesThemToTheExecutor() throws SQLException {
        QueryExecutor recordingExecutor = mock(QueryExecutor.class);
        when(connection.isClosed()).thenReturn(false);

        new JdbcReadOnlyConnection(connection, List.of(), recordingExecutor, DEFAULT_LIMITS).query("select 1", CALL_LIMITS);

        verify(recordingExecutor).execute(connection, "select 1", CALL_LIMITS);
    }

    @Test
    void queryWithLimitsStillRunsTheGuards() throws SQLException {
        when(connection.isClosed()).thenReturn(false);
        var readOnly = new JdbcReadOnlyConnection(connection, List.of(rejecting()), executor, DEFAULT_LIMITS);

        assertThatThrownBy(() -> readOnly.query("drop table t", CALL_LIMITS)).isInstanceOf(QueryRejectedException.class);

        verify(connection, never()).createStatement();
    }

    @Test
    void refusesToQueryAClosedConnection() throws SQLException {
        when(connection.isClosed()).thenReturn(true);
        var readOnly = new JdbcReadOnlyConnection(connection, List.of(), executor, DEFAULT_LIMITS);

        assertThatThrownBy(() -> readOnly.query("select 1"))
                .isInstanceOf(ConnectionException.class)
                .hasMessageContaining("closed");
    }

    @Test
    void closeDelegatesToTheJdbcConnection() throws SQLException {
        new JdbcReadOnlyConnection(connection, List.of(), executor, DEFAULT_LIMITS).close();

        verify(connection).close();
    }

    @Test
    void closeFailureIsWrapped() throws SQLException {
        doThrow(new SQLException("already gone")).when(connection).close();

        assertThatThrownBy(() -> new JdbcReadOnlyConnection(connection, List.of(), executor, DEFAULT_LIMITS).close())
                .isInstanceOf(ConnectionException.class)
                .hasCauseInstanceOf(SQLException.class);
    }
}
