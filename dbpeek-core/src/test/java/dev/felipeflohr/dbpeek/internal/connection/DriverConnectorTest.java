package dev.felipeflohr.dbpeek.internal.connection;

import dev.felipeflohr.dbpeek.GenericDialect;
import dev.felipeflohr.dbpeek.api.ConnectionException;
import dev.felipeflohr.dbpeek.api.ConnectionSpec;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.Driver;
import java.sql.DriverPropertyInfo;
import java.sql.SQLException;
import java.util.Properties;
import java.util.logging.Logger;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DriverConnectorTest {

    private static final ConnectionSpec SPEC = ConnectionSpec.builder().url("jdbc:fake://db").username("u").build();

    public static class RefusingDriver implements Driver {
        @Override
        public @Nullable Connection connect(String url, Properties info) throws SQLException {
            return null;
        }

        @Override
        public boolean acceptsURL(String url) {
            return false;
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

    public static final class FailingDriver extends RefusingDriver {
        @Override
        public Connection connect(String url, Properties info) throws SQLException {
            throw new SQLException("host unreachable");
        }
    }

    @Test
    void failsWhenDriverClassIsMissing() {
        assertThatThrownBy(() -> new DriverConnector().connect(SPEC, new GenericDialect("no.such.Driver")))
                .isInstanceOf(ConnectionException.class)
                .hasMessageContaining("no.such.Driver");
    }

    @Test
    void failsWhenDriverDoesNotAcceptTheUrl() {
        assertThatThrownBy(() -> new DriverConnector().connect(SPEC, new GenericDialect(RefusingDriver.class.getName())))
                .isInstanceOf(ConnectionException.class)
                .hasMessageContaining("does not accept");
    }

    @Test
    void wrapsConnectionFailures() {
        assertThatThrownBy(() -> new DriverConnector().connect(SPEC, new GenericDialect(FailingDriver.class.getName())))
                .isInstanceOf(ConnectionException.class)
                .hasMessageContaining("host unreachable")
                .hasCauseInstanceOf(SQLException.class);
    }
}
