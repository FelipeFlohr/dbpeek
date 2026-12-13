package dev.felipeflohr.dbpeek.oracle;

import dev.felipeflohr.dbpeek.testkit.DatabaseFixture;
import lombok.RequiredArgsConstructor;
import org.testcontainers.containers.JdbcDatabaseContainer;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RequiredArgsConstructor
final class OracleFixture implements DatabaseFixture {

    static final String SEQUENCE = "dbpeek_contract_seq";

    private final JdbcDatabaseContainer<?> container;

    @Override
    public String jdbcUrl() {
        return container.getJdbcUrl();
    }

    @Override
    public String username() {
        return container.getUsername();
    }

    @Override
    public String password() {
        return container.getPassword();
    }

    @Override
    public Map<String, String> connectionProperties() {
        return Map.of("oracle.jdbc.timezoneAsRegion", "false");
    }

    @Override
    public Optional<String> slowQuery() {
        return Optional.of("SELECT COUNT(*) FROM all_objects a, all_objects b, all_objects c");
    }

    @Override
    public List<String> setupStatements() {
        return List.of("CREATE SEQUENCE " + SEQUENCE + " NOCACHE");
    }

    @Override
    public List<String> teardownStatements() {
        return List.of("DROP SEQUENCE " + SEQUENCE);
    }

    @Override
    public Duration settleAfterSchemaCreation() {
        return Duration.ofSeconds(5);
    }
}
