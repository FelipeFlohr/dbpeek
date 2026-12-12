package dev.felipeflohr.dbpeek.internal.connection;

import dev.felipeflohr.dbpeek.api.ConnectionException;
import dev.felipeflohr.dbpeek.api.ConnectionSpec;
import dev.felipeflohr.dbpeek.api.Dialect;

import java.sql.Connection;
import java.sql.Driver;
import java.sql.SQLException;
import java.util.Properties;

public final class DriverConnector {

    private static final String USER = "user";
    private static final String PASSWORD = "password";

    public Connection connect(ConnectionSpec spec, Dialect dialect, Driver driver) {
        try {
            Connection connection = driver.connect(spec.url(), connectionProperties(spec, dialect));
            if (connection == null) {
                throw new ConnectionException("driver " + driver.getClass().getName() + " does not accept URL " + spec.url());
            }
            return connection;
        } catch (SQLException e) {
            throw new ConnectionException("could not connect to " + spec.url() + ": " + e.getMessage(), e);
        }
    }

    public static Properties connectionProperties(ConnectionSpec spec, Dialect dialect) {
        Properties properties = new Properties();
        properties.putAll(spec.properties());
        properties.putAll(dialect.connectionProperties(spec.properties()));
        properties.setProperty(USER, spec.username());
        properties.setProperty(PASSWORD, spec.password());
        return properties;
    }
}
