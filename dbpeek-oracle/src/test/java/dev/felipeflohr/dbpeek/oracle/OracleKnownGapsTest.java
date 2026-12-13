package dev.felipeflohr.dbpeek.oracle;

import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.testkit.DatabaseFixture;
import dev.felipeflohr.dbpeek.testkit.DatabaseScenarioTest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

abstract class OracleKnownGapsTest extends DatabaseScenarioTest {

    private static final String AUDIT_TABLE = "dbpeek_audit";
    private static final String AUTONOMOUS_FUNCTION = "dbpeek_autonomous";

    protected abstract OracleServer server();

    @Override
    protected Dialect dialect() {
        return OracleDialect.INSTANCE;
    }

    @Override
    protected DatabaseFixture fixture() {
        return server().fixture();
    }

    @Override
    protected List<String> setupStatements() {
        return List.of(
                "CREATE TABLE " + AUDIT_TABLE + " (id NUMBER)",
                "CREATE OR REPLACE FUNCTION " + AUTONOMOUS_FUNCTION + " RETURN NUMBER IS "
                        + "PRAGMA AUTONOMOUS_TRANSACTION; "
                        + "BEGIN INSERT INTO " + AUDIT_TABLE + " VALUES (1); COMMIT; RETURN 1; END;"
        );
    }

    @Override
    protected List<String> teardownStatements() {
        return List.of("DROP FUNCTION " + AUTONOMOUS_FUNCTION, "DROP TABLE " + AUDIT_TABLE);
    }

    @Test
    void autonomousTransactionFunctionEscapesTheReadOnlyTransaction() {
        Object result = firstValue("SELECT " + AUTONOMOUS_FUNCTION + "() FROM dual");

        assertThat(result).isEqualTo(BigDecimal.ONE);
        assertThat(admin().count("SELECT COUNT(*) FROM " + AUDIT_TABLE)).isEqualTo(1);
    }
}
