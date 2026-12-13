package dev.felipeflohr.dbpeek;

import dev.felipeflohr.dbpeek.api.ConnectionException;
import dev.felipeflohr.dbpeek.api.ConnectionSpec;
import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.api.QueryRejectedException;
import dev.felipeflohr.dbpeek.api.ReadOnlyConnection;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.Driver;
import java.sql.DriverPropertyInfo;
import java.sql.SQLException;
import java.util.Properties;
import java.util.Set;
import java.util.logging.Logger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DbPeekTest {

    private static final ConnectionSpec SPEC = ConnectionSpec.builder().url("jdbc:postgresql://h/db").username("u").build();

    public static class ReadOnlyFailingDriver implements Driver {

        static Connection lastConnection;

        @Override
        public Connection connect(String url, Properties info) throws SQLException {
            Connection connection = mock(Connection.class);
            doThrow(new SQLException("cannot")).when(connection).setAutoCommit(false);
            lastConnection = connection;
            return connection;
        }

        @Override
        public boolean acceptsURL(String url) {
            return true;
        }

        @Override
        public DriverPropertyInfo[] getPropertyInfo(String url, Properties info) {
            return new DriverPropertyInfo[0];
        }

        @Override
        public int getMajorVersion() {
            return 1;
        }

        @Override
        public int getMinorVersion() {
            return 0;
        }

        @Override
        public boolean jdbcCompliant() {
            return false;
        }

        @Override
        public Logger getParentLogger() {
            return Logger.getGlobal();
        }
    }

    public static class AcceptingDriver implements Driver {

        static Connection lastConnection;

        @Override
        public Connection connect(String url, Properties info) {
            lastConnection = mock(Connection.class);
            return lastConnection;
        }

        @Override
        public boolean acceptsURL(String url) {
            return true;
        }

        @Override
        public DriverPropertyInfo[] getPropertyInfo(String url, Properties info) {
            return new DriverPropertyInfo[0];
        }

        @Override
        public int getMajorVersion() {
            return 1;
        }

        @Override
        public int getMinorVersion() {
            return 0;
        }

        @Override
        public boolean jdbcCompliant() {
            return false;
        }

        @Override
        public Logger getParentLogger() {
            return Logger.getGlobal();
        }
    }

    @Test
    void failsFastWhenDialectDoesNotAcceptTheUrl() {
        Dialect oracleOnly = new Dialect() {
            @Override
            public String driverClassName() {
                return "no.such.Driver";
            }

            @Override
            public boolean accepts(String jdbcUrl) {
                return jdbcUrl.startsWith("jdbc:oracle:");
            }
        };

        assertThatThrownBy(() -> DbPeek.open(SPEC, oracleOnly))
                .isInstanceOf(ConnectionException.class)
                .hasMessageContaining("does not accept")
                .hasMessageContaining("jdbc:postgresql://h/db");
    }

    @Test
    void failsWhenDriverIsMissing() {
        assertThatThrownBy(() -> DbPeek.open(SPEC, new GenericDialect("no.such.Driver")))
                .isInstanceOf(ConnectionException.class)
                .hasMessageContaining("no.such.Driver");
    }

    @Test
    void closesTheConnectionWhenReadOnlyModeCannotBeApplied() throws SQLException {
        assertThatThrownBy(() -> DbPeek.open(SPEC, new GenericDialect(ReadOnlyFailingDriver.class.getName())))
                .isInstanceOf(ConnectionException.class)
                .hasMessageContaining("read-only mode");

        assertThat(ReadOnlyFailingDriver.lastConnection).isNotNull();
        verify(ReadOnlyFailingDriver.lastConnection).close();
    }

    @Test
    void opensWithAGivenDriverAndAppliesReadOnlyMode() throws SQLException {
        AcceptingDriver driver = new AcceptingDriver();

        ReadOnlyConnection connection = DbPeek.open(SPEC, new GenericDialect("no.such.Driver"), driver);

        verify(AcceptingDriver.lastConnection).setAutoCommit(false);
        verify(AcceptingDriver.lastConnection).setReadOnly(true);
        assertThatThrownBy(() -> connection.query("INSERT INTO t VALUES (1)")).isInstanceOf(QueryRejectedException.class);
        connection.close();
    }

    @Test
    void openWithAGivenDriverStillChecksTheUrl() {
        Driver driver = mock(Driver.class);
        Dialect oracleOnly = new Dialect() {
            @Override
            public String driverClassName() {
                return "no.such.Driver";
            }

            @Override
            public boolean accepts(String jdbcUrl) {
                return jdbcUrl.startsWith("jdbc:oracle:");
            }
        };

        assertThatThrownBy(() -> DbPeek.open(SPEC, oracleOnly, driver))
                .isInstanceOf(ConnectionException.class)
                .hasMessageContaining("does not accept");
        verifyNoInteractions(driver);
    }

    @Test
    void doesNotConnectWhenTheDialectCannotBuildItsGuards() {
        Driver driver = mock(Driver.class);
        IllegalStateException failure = new IllegalStateException("broken dialect");
        Dialect broken = new Dialect() {
            @Override
            public String driverClassName() {
                return "no.such.Driver";
            }

            @Override
            public Set<String> forbiddenFunctions() {
                throw failure;
            }
        };

        assertThatThrownBy(() -> DbPeek.open(SPEC, broken, driver)).isSameAs(failure);
        verifyNoInteractions(driver);
    }

    @Test
    void closesTheConnectionWhenReadOnlyModeFailsUnchecked() throws SQLException {
        Driver driver = mock(Driver.class);
        Connection connection = mock(Connection.class);
        when(driver.connect(anyString(), any(Properties.class))).thenReturn(connection);
        doThrow(new IllegalStateException("driver bug")).when(connection).setReadOnly(true);

        assertThatThrownBy(() -> DbPeek.open(SPEC, new GenericDialect("no.such.Driver"), driver))
                .isInstanceOf(ConnectionException.class)
                .hasMessageContaining("read-only mode")
                .hasRootCauseMessage("driver bug");
        verify(connection).close();
    }

    @Test
    void opensAndClosesAReadOnlyConnection() throws SQLException {
        ReadOnlyConnection connection = DbPeek.open(SPEC, new GenericDialect(AcceptingDriver.class.getName()));

        connection.close();

        verify(AcceptingDriver.lastConnection).close();
    }
}
