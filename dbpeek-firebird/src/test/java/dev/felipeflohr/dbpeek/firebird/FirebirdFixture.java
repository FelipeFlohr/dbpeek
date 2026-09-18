package dev.felipeflohr.dbpeek.firebird;

import dev.felipeflohr.dbpeek.testkit.DatabaseFixture;
import lombok.RequiredArgsConstructor;
import org.firebirdsql.testcontainers.FirebirdContainer;

import java.util.List;
import java.util.Optional;

@RequiredArgsConstructor
final class FirebirdFixture implements DatabaseFixture {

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
        return List.of("CREATE FUNCTION dbpeek_slow RETURNS INTEGER AS "
                + "DECLARE i BIGINT = 0; "
                + "BEGIN "
                + "  WHILE (i < 300000000) DO i = i + 1; "
                + "  RETURN 1; "
                + "END"
        );
    }

    @Override
    public Optional<String> slowQuery() {
        return Optional.of("SELECT dbpeek_slow() FROM RDB$DATABASE");
    }
}
