package dev.felipeflohr.dbpeek.firebird;

import dev.felipeflohr.dbpeek.testkit.DatabaseFixture;
import lombok.RequiredArgsConstructor;
import org.firebirdsql.testcontainers.FirebirdContainer;

import java.util.List;
import java.util.Optional;

@RequiredArgsConstructor
final class FirebirdFixture implements DatabaseFixture {

    static final String GENERATOR = "dbpeek_contract_gen";

    private final FirebirdContainer<?> container;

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
    public List<String> setupStatements() {
        return List.of("CREATE SEQUENCE " + GENERATOR);
    }

    @Override
    public List<String> teardownStatements() {
        return List.of("DROP SEQUENCE " + GENERATOR);
    }

    @Override
    public Optional<String> slowQuery() {
        return Optional.of("SELECT COUNT(*) FROM RDB$FIELDS a, RDB$FIELDS b, RDB$FIELDS c, RDB$FIELDS d");
    }
}
