package dev.felipeflohr.dbpeek.api;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class DialectDefaultsTest {

    @Test
    void acceptsAnyUrlByDefault() {
        Dialect dialect = () -> "test.driver";

        assertThat(dialect.accepts("jdbc:postgresql://localhost/db")).isTrue();
        assertThat(dialect.accepts("jdbc:mysql://localhost/db")).isTrue();
        assertThat(dialect.accepts("jdbc:h2:mem:test")).isTrue();
    }

    @Test
    void connectionPropertiesEmptyByDefault() {
        Dialect dialect = () -> "test.driver";

        assertThat(dialect.connectionProperties()).isEmpty();
    }

    @Test
    void requestAwareConnectionPropertiesFallBackToTheForcedOnes() {
        Dialect dialect = new Dialect() {
            @Override
            public String driverClassName() {
                return "test.driver";
            }

            @Override
            public Map<String, String> connectionProperties() {
                return Map.of("forced", "yes");
            }
        };

        assertThat(dialect.connectionProperties(Map.of("requested", "1"))).isEqualTo(Map.of("forced", "yes"));
    }

    @Test
    void forbiddenFunctionsEmptyByDefault() {
        Dialect dialect = () -> "test.driver";

        assertThat(dialect.forbiddenFunctions()).isEmpty();
    }

    @Test
    void normalizeValueReturnsValueUnchangedByDefault() throws SQLException {
        Dialect dialect = () -> "test.driver";
        Column column = new Column("test_col", "VARCHAR", 0);
        Connection connection = stubConnection();

        Object value = new Object();
        assertThat(dialect.normalizeValue(value, column, connection)).isSameAs(value);

        assertThat(dialect.normalizeValue(null, column, connection)).isNull();
    }

    @Test
    void readValueReadsThePlainColumnObjectByDefault() throws SQLException {
        Dialect dialect = () -> "test.driver";
        Column column = new Column("test_col", "VARCHAR", 0);
        Object value = new Object();
        ResultSet resultSet = (ResultSet) Proxy.newProxyInstance(
                ResultSet.class.getClassLoader(),
                new Class<?>[] {ResultSet.class},
                (proxy, method, args) -> method.getName().equals("getObject") && args.length == 1 && args[0].equals(3) ? value : null
        );

        assertThat(dialect.readValue(resultSet, 3, column)).isSameAs(value);
    }

    @Test
    void classifyReturnsOtherByDefault() {
        Dialect dialect = () -> "test.driver";
        SQLException cause = new SQLException("test error");

        assertThat(dialect.classify(cause)).isEqualTo(ErrorKind.OTHER);
    }

    @Test
    void beginReadOnlyTransactionCompletesByDefault() throws SQLException {
        Dialect dialect = () -> "test.driver";
        Connection connection = stubConnection();

        dialect.beginReadOnlyTransaction(connection);
    }

    private static Connection stubConnection() {
        return (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(),
                new Class<?>[] {Connection.class},
                (proxy, method, args) -> null
        );
    }
}
