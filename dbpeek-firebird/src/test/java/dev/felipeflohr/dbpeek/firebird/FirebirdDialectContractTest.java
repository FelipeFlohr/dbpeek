package dev.felipeflohr.dbpeek.firebird;

import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.testkit.DatabaseFixture;
import dev.felipeflohr.dbpeek.testkit.DialectContractTest;

import java.util.List;

abstract class FirebirdDialectContractTest extends DialectContractTest {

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
    protected List<String> vendorWriteAttempts() {
        return List.of(
                "SELECT GEN_ID(" + FirebirdFixture.GENERATOR + ", 1) FROM RDB$DATABASE",
                "SELECT NEXT VALUE FOR " + FirebirdFixture.GENERATOR + " FROM RDB$DATABASE",
                "EXECUTE BLOCK AS BEGIN DELETE FROM dbpeek_people; END",
                "UPDATE OR INSERT INTO dbpeek_people (id, name) VALUES (9, 'x')",
                "SET GENERATOR " + FirebirdFixture.GENERATOR + " TO 100"
        );
    }

    @Override
    protected List<String> forbiddenFunctionCalls() {
        return List.of(
                "SELECT rdb$set_context('USER_SESSION', 'a', 'b') FROM RDB$DATABASE",
                "SELECT \"RDB$SET_CONTEXT\"('USER_SESSION', 'a', 'b') FROM RDB$DATABASE",
                "SELECT gen_id(" + FirebirdFixture.GENERATOR + ", 1) FROM RDB$DATABASE"
        );
    }

    @Override
    protected List<String> stateProbes() {
        return List.of("SELECT GEN_ID(" + FirebirdFixture.GENERATOR + ", 0) FROM RDB$DATABASE");
    }
}
