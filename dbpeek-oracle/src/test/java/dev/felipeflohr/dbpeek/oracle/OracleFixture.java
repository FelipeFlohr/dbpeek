package dev.felipeflohr.dbpeek.oracle;

import dev.felipeflohr.dbpeek.testkit.DatabaseFixture;
import lombok.RequiredArgsConstructor;
import org.testcontainers.oracle.OracleContainer;

import java.time.Duration;
import java.util.Optional;

@RequiredArgsConstructor
final class OracleFixture implements DatabaseFixture {

    private final OracleContainer container;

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
    public Optional<String> slowQuery() {
        return Optional.of("SELECT COUNT(*) FROM all_objects a, all_objects b, all_objects c");
    }

    @Override
    public Duration settleAfterSchemaCreation() {
        return Duration.ofSeconds(5);
    }
}
