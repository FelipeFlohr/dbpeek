package dev.felipeflohr.dbpeek.testkit;

import dev.felipeflohr.dbpeek.DbPeek;
import dev.felipeflohr.dbpeek.api.ConnectionSpec;
import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.api.ReadOnlyConnection;
import dev.felipeflohr.dbpeek.internal.connection.DriverLoader;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.TestInstance;

import java.util.List;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public abstract class DatabaseScenarioTest {

    private AdminDatabase admin;

    protected abstract Dialect dialect();

    protected abstract DatabaseFixture fixture();

    protected List<String> setupStatements() {
        return List.of();
    }

    protected List<String> teardownStatements() {
        return List.of();
    }

    @BeforeAll
    void setUpScenario() {
        admin = new AdminDatabase(fixture());
        setupStatements().forEach(admin::execute);
        if (!setupStatements().isEmpty()) {
            admin.settleAfterSchemaCreation();
        }
    }

    @AfterAll
    void tearDownScenario() {
        teardownStatements().forEach(admin::execute);
        admin.close();
    }

    protected AdminDatabase admin() {
        return admin;
    }

    protected ReadOnlyConnection open() {
        ConnectionSpec spec = ConnectionSpec.builder()
                .url(fixture().jdbcUrl())
                .username(fixture().username())
                .password(fixture().password())
                .properties(fixture().connectionProperties())
                .build();
        return DbPeek.open(spec, dialect(), DriverLoader.load(dialect().driverClassName()));
    }

    protected @Nullable Object firstValue(String sql) {
        try (ReadOnlyConnection connection = open()) {
            return connection.query(sql).rows().get(0).get(0);
        }
    }
}
