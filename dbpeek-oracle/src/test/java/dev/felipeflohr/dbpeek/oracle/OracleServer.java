package dev.felipeflohr.dbpeek.oracle;

import dev.felipeflohr.dbpeek.testkit.DatabaseFixture;
import org.jspecify.annotations.Nullable;
import org.testcontainers.containers.JdbcDatabaseContainer;

import java.util.function.Supplier;

enum OracleServer {
    ORACLE_11(OracleXeContainers::oracle11),
    ORACLE_LATEST(OracleFreeContainers::latest);

    private final Supplier<JdbcDatabaseContainer<?>> containerFactory;
    private @Nullable DatabaseFixture fixture;

    OracleServer(Supplier<JdbcDatabaseContainer<?>> containerFactory) {
        this.containerFactory = containerFactory;
    }

    synchronized DatabaseFixture fixture() {
        if (fixture == null) {
            JdbcDatabaseContainer<?> container = containerFactory.get();
            container.start();
            fixture = new OracleFixture(container);
        }
        return fixture;
    }
}
