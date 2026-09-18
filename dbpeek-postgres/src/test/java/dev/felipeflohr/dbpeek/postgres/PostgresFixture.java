package dev.felipeflohr.dbpeek.postgres;

import dev.felipeflohr.dbpeek.testkit.ContractSchema;
import dev.felipeflohr.dbpeek.testkit.DatabaseFixture;
import lombok.RequiredArgsConstructor;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.List;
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

    @Override
    public List<String> lockProbeStatements() {
        return List.of(
                "ALTER TABLE " + ContractSchema.PEOPLE + " ADD COLUMN dbpeek_probe INTEGER",
                "ALTER TABLE " + ContractSchema.PEOPLE + " DROP COLUMN dbpeek_probe"
        );
    }
}
