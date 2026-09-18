package dev.felipeflohr.dbpeek.internal.connection;

import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;

import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;

class ReadOnlyModeApplierTest {

    @Test
    void disablesAutoCommitThenMarksReadOnly() throws SQLException {
        Connection connection = mock(Connection.class);

        new ReadOnlyModeApplier().apply(connection);

        var inOrder = inOrder(connection);
        inOrder.verify(connection).setAutoCommit(false);
        inOrder.verify(connection).setReadOnly(true);
    }
}
