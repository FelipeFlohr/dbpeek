package dev.felipeflohr.dbpeek.firebird;

import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.testkit.DatabaseFixture;
import dev.felipeflohr.dbpeek.testkit.DatabaseScenarioTest;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

abstract class FirebirdKnownGapsTest extends DatabaseScenarioTest {

    private static final String GENERATOR = "dbpeek_gen2";
    private static final String PROCEDURE = "dbpeek_next_value";

    protected abstract FirebirdServer server();

    @Override
    protected Dialect dialect() {
        return FirebirdDialect.INSTANCE;
    }

    @Override
    protected DatabaseFixture fixture() {
        return server().fixture();
    }

    @Override
    protected List<String> setupStatements() {
        return List.of(
                "CREATE GENERATOR " + GENERATOR,
                "CREATE PROCEDURE " + PROCEDURE + " RETURNS (next_value BIGINT) AS "
                        + "BEGIN next_value = GEN_ID(" + GENERATOR + ", 1); SUSPEND; END"
        );
    }

    @Override
    protected List<String> teardownStatements() {
        return List.of("DROP PROCEDURE " + PROCEDURE, "DROP GENERATOR " + GENERATOR);
    }

    @Test
    void generatorAdvancedInsideAProcedureEscapesTheGuards() {
        Object result = firstValue("SELECT next_value FROM " + PROCEDURE);

        assertThat(result).isEqualTo(1L);
        assertThat(admin().count("SELECT GEN_ID(" + GENERATOR + ", 0) FROM RDB$DATABASE")).isEqualTo(1);
    }
}
