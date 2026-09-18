package dev.felipeflohr.dbpeek.oracle;

import dev.felipeflohr.dbpeek.testkit.DatabaseFixture;
import lombok.RequiredArgsConstructor;
import org.testcontainers.oracle.OracleContainer;

import java.util.List;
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
    public List<String> setupStatements() {
        return List.of("CREATE OR REPLACE FUNCTION dbpeek_sleep(seconds IN NUMBER) RETURN NUMBER AS "
                + "BEGIN DBMS_SESSION.SLEEP(seconds); RETURN 1; END;"
        );
    }

    @Override
    public Optional<String> slowQuery() {
        return Optional.of("SELECT dbpeek_sleep(5) FROM DUAL");
    }
}
