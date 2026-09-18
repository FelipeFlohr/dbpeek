package dev.felipeflohr.dbpeek.internal.connection;

import java.sql.Connection;
import java.sql.SQLException;

public final class ReadOnlyModeApplier {

    public void apply(Connection connection) throws SQLException {
        connection.setAutoCommit(false);
        connection.setReadOnly(true);
    }
}
