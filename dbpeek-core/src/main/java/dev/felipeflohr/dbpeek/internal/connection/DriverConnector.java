package dev.felipeflohr.dbpeek.internal.connection;

import dev.felipeflohr.dbpeek.api.ConnectionException;
import dev.felipeflohr.dbpeek.api.ConnectionSpec;
import dev.felipeflohr.dbpeek.api.Dialect;

import java.sql.Connection;
import java.sql.Driver;
import java.sql.SQLException;
import java.util.Properties;

public final class DriverConnector {

    public Connection connect(ConnectionSpec spec, Dialect dialect) {
        Driver driver = instantiate(dialect.driverClassName());
        try {
            Connection connection = driver.connect(spec.url(), credentials(spec));
            if (connection == null) {
                throw new ConnectionException("driver " + dialect.driverClassName() + " does not accept URL " + spec.url());
            }
            return connection;
        } catch (SQLException e) {
            throw new ConnectionException("could not connect to " + spec.url() + ": " + e.getMessage(), e);
        }
    }

    private static Properties credentials(ConnectionSpec spec) {
        Properties properties = new Properties();
        properties.setProperty("user", spec.username());
        properties.setProperty("password", spec.password());
        return properties;
    }

    private static Driver instantiate(String className) {
        try {
            return Class.forName(className).asSubclass(Driver.class).getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException | ClassCastException e) {
            throw new ConnectionException("JDBC driver class not found or not instantiable: " + className, e);
        }
    }
}
