package dev.felipeflohr.dbpeek.internal.connection;

import dev.felipeflohr.dbpeek.GenericDialect;
import dev.felipeflohr.dbpeek.api.ConnectionException;
import dev.felipeflohr.dbpeek.api.ConnectionSpec;
import dev.felipeflohr.dbpeek.api.GuardLayer;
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
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JdbcReadOnlyConnectionTest {

    @Mock
    private Connection connection;

    private QueryExecutor executor;
    private final List<String> guardCalls = new ArrayList<>();

    @BeforeEach
    void setUp() {
        ConnectionSpec spec = ConnectionSpec.builder().url("jdbc:test").username("u").build();
        executor = new QueryExecutor(new GenericDialect("test.Driver"), spec);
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
        var readOnly = new JdbcReadOnlyConnection(connection, List.of(recording("first"), recording("second"), rejecting()), executor);

        assertThatThrownBy(() -> readOnly.query("drop table t")).isInstanceOf(QueryRejectedException.class);

        assertThat(guardCalls).containsExactly("first", "second");
        verify(connection, never()).createStatement();
    }

    @Test
    void refusesToQueryAClosedConnection() throws SQLException {
        when(connection.isClosed()).thenReturn(true);
        var readOnly = new JdbcReadOnlyConnection(connection, List.of(), executor);

        assertThatThrownBy(() -> readOnly.query("select 1"))
                .isInstanceOf(ConnectionException.class)
                .hasMessageContaining("closed");
    }

    @Test
    void closeDelegatesToTheJdbcConnection() throws SQLException {
        new JdbcReadOnlyConnection(connection, List.of(), executor).close();

        verify(connection).close();
    }

    @Test
    void closeFailureIsWrapped() throws SQLException {
        doThrow(new SQLException("already gone")).when(connection).close();

        assertThatThrownBy(() -> new JdbcReadOnlyConnection(connection, List.of(), executor).close())
                .isInstanceOf(ConnectionException.class)
                .hasCauseInstanceOf(SQLException.class);
    }
}
