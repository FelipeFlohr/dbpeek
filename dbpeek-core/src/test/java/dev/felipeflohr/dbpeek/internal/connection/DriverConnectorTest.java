package dev.felipeflohr.dbpeek.internal.connection;

import dev.felipeflohr.dbpeek.api.ConnectionException;
import dev.felipeflohr.dbpeek.api.ConnectionSpec;
import dev.felipeflohr.dbpeek.api.Dialect;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Map;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class DriverConnectorTest {

    private static final ConnectionSpec SPEC = specWith(Map.of());
    private static final Dialect UNLOADABLE_DIALECT = () -> "no.such.Driver";

    private static final class RecordingDriver extends StubDriver {

        private final Connection connection = mock(Connection.class);
        private Properties received = new Properties();

        @Override
        public Connection connect(String url, Properties info) {
            received = info;
            return connection;
        }
    }

    private static final class FailingDriver extends StubDriver {

        @Override
        public Connection connect(String url, Properties info) throws SQLException {
            throw new SQLException("host unreachable");
        }
    }

    @Test
    void connectsWithTheGivenDriverWithoutLoadingItsClassByName() {
        RecordingDriver driver = new RecordingDriver();

        Connection connection = new DriverConnector().connect(SPEC, UNLOADABLE_DIALECT, driver);

        assertThat(connection).isSameAs(driver.connection);
        assertThat(driver.received).containsEntry("user", "reader").containsEntry("password", "pw");
    }

    @Test
    void failsWhenTheDriverDoesNotAcceptTheUrl() {
        assertThatThrownBy(() -> new DriverConnector().connect(SPEC, UNLOADABLE_DIALECT, new StubDriver()))
                .isInstanceOf(ConnectionException.class)
                .hasMessageContaining("does not accept");
    }

    @Test
    void wrapsConnectionFailures() {
        assertThatThrownBy(() -> new DriverConnector().connect(SPEC, UNLOADABLE_DIALECT, new FailingDriver()))
                .isInstanceOf(ConnectionException.class)
                .hasMessageContaining("host unreachable")
                .hasCauseInstanceOf(SQLException.class);
    }

    @Test
    void dialectPropertiesOverrideSpecProperties() {
        Properties properties = DriverConnector.connectionProperties(
                specWith(Map.of("readOnly", "false", "ssl", "true")),
                dialectForcing(Map.of("readOnly", "true"))
        );

        assertThat(properties).containsEntry("readOnly", "true").containsEntry("ssl", "true");
    }

    @Test
    void dialectSeesTheRequestedPropertiesWhenItForcesItsOwn() {
        Dialect appending = new Dialect() {
            @Override
            public String driverClassName() {
                return "no.such.Driver";
            }

            @Override
            public Map<String, String> connectionProperties(Map<String, String> requested) {
                return Map.of("options", requested.get("options") + " forced");
            }
        };

        Properties properties = DriverConnector.connectionProperties(specWith(Map.of("options", "requested")), appending);

        assertThat(properties).containsEntry("options", "requested forced");
    }

    @Test
    void credentialsAlwaysComeFromTheSpec() {
        Properties properties = DriverConnector.connectionProperties(
                specWith(Map.of("user", "evil", "password", "x")),
                dialectForcing(Map.of("user", "evil2", "password", "y"))
        );

        assertThat(properties).containsEntry("user", "reader").containsEntry("password", "pw");
    }

    private static ConnectionSpec specWith(Map<String, String> properties) {
        return ConnectionSpec.builder()
                .url("jdbc:fake://db")
                .username("reader")
                .password("pw")
                .properties(properties)
                .build();
    }

    private static Dialect dialectForcing(Map<String, String> properties) {
        return new Dialect() {
            @Override
            public String driverClassName() {
                return "no.such.Driver";
            }

            @Override
            public Map<String, String> connectionProperties() {
                return properties;
            }
        };
    }
}
