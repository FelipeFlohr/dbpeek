package dev.felipeflohr.dbpeek.testkit;

import org.jspecify.annotations.Nullable;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

public final class AdminDatabase implements AutoCloseable {

    private final DatabaseFixture fixture;
    private @Nullable Connection shared;

    public AdminDatabase(DatabaseFixture fixture) {
        this.fixture = fixture;
    }

    public Connection open() throws SQLException {
        Properties properties = new Properties();
        properties.putAll(fixture.connectionProperties());
        properties.setProperty("user", fixture.username());
        properties.setProperty("password", fixture.password());
        return DriverManager.getConnection(fixture.jdbcUrl(), properties);
    }

    public void execute(String sql) {
        try (Statement statement = sharedConnection().createStatement()) {
            statement.execute(sql);
        } catch (SQLException e) {
            throw new IllegalStateException("admin statement failed: " + sql, e);
        }
    }

    public void executeWithTimeout(String sql, int timeoutSeconds) {
        try (Statement statement = sharedConnection().createStatement()) {
            statement.setQueryTimeout(timeoutSeconds);
            statement.execute(sql);
        } catch (SQLException e) {
            throw new IllegalStateException("timed-out or failed admin statement (possible lingering lock): " + sql, e);
        }
    }

    public long count(String sql) {
        try (Statement statement = sharedConnection().createStatement();
             ResultSet resultSet = statement.executeQuery(sql)
        ) {
            resultSet.next();
            return resultSet.getLong(1);
        } catch (SQLException e) {
            throw new IllegalStateException("admin count failed: " + sql, e);
        }
    }

    public List<String> strings(String sql) {
        try (Statement statement = sharedConnection().createStatement();
             ResultSet resultSet = statement.executeQuery(sql)
        ) {
            List<String> values = new ArrayList<>();
            while (resultSet.next()) {
                values.add(resultSet.getString(1));
            }
            return values;
        } catch (SQLException e) {
            throw new IllegalStateException("admin query failed: " + sql, e);
        }
    }

    public boolean tableExists(String table) {
        try (Statement statement = sharedConnection().createStatement();
             ResultSet ignored = statement.executeQuery("SELECT COUNT(*) FROM " + table)
        ) {
            return true;
        } catch (SQLException e) {
            return false;
        }
    }

    public void settleAfterSchemaCreation() {
        try {
            Thread.sleep(fixture.settleAfterSchemaCreation().toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted while waiting for the schema to settle", e);
        }
    }

    @Override
    public void close() {
        if (shared == null) {
            return;
        }
        try {
            shared.close();
        } catch (SQLException e) {
            throw new IllegalStateException("could not close the admin connection", e);
        } finally {
            shared = null;
        }
    }

    private Connection sharedConnection() throws SQLException {
        if (shared == null || shared.isClosed()) {
            shared = open();
            shared.setAutoCommit(true);
        }
        return shared;
    }
}
