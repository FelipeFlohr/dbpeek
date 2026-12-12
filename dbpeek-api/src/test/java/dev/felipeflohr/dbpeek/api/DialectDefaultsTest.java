package dev.felipeflohr.dbpeek.api;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;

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
