package dev.felipeflohr.dbpeek.postgres;

import dev.felipeflohr.dbpeek.testkit.DatabaseFixture;
import lombok.RequiredArgsConstructor;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.Optional;

@RequiredArgsConstructor
final class PostgresFixture implements DatabaseFixture {

    private final PostgreSQLContainer container;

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
        return Optional.of("SELECT pg_sleep(5)");
    }
}
