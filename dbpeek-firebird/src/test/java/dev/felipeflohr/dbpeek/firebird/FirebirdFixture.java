package dev.felipeflohr.dbpeek.firebird;

import dev.felipeflohr.dbpeek.testkit.DatabaseFixture;
import lombok.RequiredArgsConstructor;
import org.firebirdsql.testcontainers.FirebirdContainer;

import java.util.List;
import java.util.Optional;

@RequiredArgsConstructor
final class FirebirdFixture implements DatabaseFixture {

    static final String GENERATOR = "dbpeek_contract_gen";
    private static final String LARGE_VALUES = "dbpeek_large_values";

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
        return List.of(
                "CREATE SEQUENCE " + GENERATOR,
                "CREATE TABLE " + LARGE_VALUES + " (text_value BLOB SUB_TYPE TEXT, binary_value BLOB SUB_TYPE BINARY)",
                "INSERT INTO " + LARGE_VALUES + " VALUES (rpad('x', 5000, 'x'), rpad('x', 5000, 'x'))"
        );
    }

    @Override
    public List<String> teardownStatements() {
        return List.of("DROP SEQUENCE " + GENERATOR, "DROP TABLE " + LARGE_VALUES);
    }

    @Override
    public Optional<String> slowQuery() {
        return Optional.of("SELECT COUNT(*) FROM RDB$FIELDS a, RDB$FIELDS b, RDB$FIELDS c, RDB$FIELDS d");
    }

    @Override
    public Optional<String> largeTextQuery() {
        return Optional.of("SELECT text_value FROM " + LARGE_VALUES);
    }

    @Override
    public Optional<String> largeBinaryQuery() {
        return Optional.of("SELECT binary_value FROM " + LARGE_VALUES);
    }
}
