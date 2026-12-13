package dev.felipeflohr.dbpeek.postgres;

import dev.felipeflohr.dbpeek.testkit.ContractSchema;
import dev.felipeflohr.dbpeek.testkit.DatabaseFixture;
import lombok.RequiredArgsConstructor;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.List;
import java.util.Optional;

@RequiredArgsConstructor
final class PostgresFixture implements DatabaseFixture {

    static final String SEQUENCE = "dbpeek_contract_seq";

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
    public Optional<String> largeTextQuery() {
        return Optional.of("SELECT repeat('x', 100000) AS v");
    }

    @Override
    public Optional<String> largeBinaryQuery() {
        return Optional.of("SELECT decode(repeat('ab', 5000), 'hex') AS v");
    }

    @Override
    public List<String> setupStatements() {
        return List.of("CREATE SEQUENCE " + SEQUENCE);
    }

    @Override
    public List<String> teardownStatements() {
        return List.of("DROP SEQUENCE " + SEQUENCE);
    }

    @Override
    public List<String> lockProbeStatements() {
        return List.of(
                "ALTER TABLE " + ContractSchema.PEOPLE + " ADD COLUMN dbpeek_probe INTEGER",
                "ALTER TABLE " + ContractSchema.PEOPLE + " DROP COLUMN dbpeek_probe"
        );
    }
}
