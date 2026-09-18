package dev.felipeflohr.dbpeek.testkit;

import lombok.RequiredArgsConstructor;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

@RequiredArgsConstructor
public final class AdminDatabase {

    private final DatabaseFixture fixture;

    public Connection open() throws SQLException {
        return DriverManager.getConnection(fixture.jdbcUrl(), fixture.username(), fixture.password());
    }

    public void execute(String sql) {
        try (Connection connection = open(); Statement statement = connection.createStatement()) {
            statement.execute(sql);
        } catch (SQLException e) {
            throw new IllegalStateException("admin statement failed: " + sql, e);
        }
    }

    public void executeWithTimeout(String sql, int timeoutSeconds) {
        try (Connection connection = open(); Statement statement = connection.createStatement()) {
            statement.setQueryTimeout(timeoutSeconds);
            statement.execute(sql);
        } catch (SQLException e) {
            throw new IllegalStateException("timed-out or failed admin statement (possible lingering lock): " + sql, e);
        }
    }

    public long count(String sql) {
        try (Connection connection = open();
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery(sql)
        ) {
            resultSet.next();
            return resultSet.getLong(1);
        } catch (SQLException e) {
            throw new IllegalStateException("admin count failed: " + sql, e);
        }
    }

    public List<String> strings(String sql) {
        try (Connection connection = open();
             Statement statement = connection.createStatement();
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
        try (Connection connection = open();
             Statement statement = connection.createStatement();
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
}
