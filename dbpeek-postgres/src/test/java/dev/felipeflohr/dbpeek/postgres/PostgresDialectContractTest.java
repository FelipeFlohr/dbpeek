package dev.felipeflohr.dbpeek.postgres;

import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.testkit.DatabaseFixture;
import dev.felipeflohr.dbpeek.testkit.DialectContractTest;

import java.util.List;

abstract class PostgresDialectContractTest extends DialectContractTest {

    protected abstract PostgresServer server();

    @Override
    protected Dialect dialect() {
        return PostgresDialect.INSTANCE;
    }

    @Override
    protected DatabaseFixture fixture() {
        return server().fixture();
    }

    @Override
    protected boolean connectionPropertiesForceReadOnly() {
        return true;
    }

    @Override
    protected List<String> vendorWriteAttempts() {
        return List.of(
                "SELECT nextval('" + PostgresFixture.SEQUENCE + "')",
                "SELECT setval('" + PostgresFixture.SEQUENCE + "', 100)",
                "EXPLAIN ANALYZE DELETE FROM dbpeek_people",
                "SELECT * FROM dbpeek_people FOR SHARE",
                "SELECT * FROM dbpeek_people FOR NO KEY UPDATE",
                "COPY dbpeek_people TO PROGRAM 'true'",
                "SET default_transaction_read_only = off",
                "SELECT pg_catalog.set_config('default_transaction_read_only', 'off', false)"
        );
    }

    @Override
    protected List<String> forbiddenFunctionCalls() {
        return List.of(
                "SELECT pg_terminate_backend(1)",
                "SELECT \"pg_terminate_backend\"(1)",
                "SELECT pg_catalog.pg_terminate_backend(1)",
                "SELECT pg_advisory_lock(1)",
                "SELECT pg_read_file('x')",
                "SELECT dblink('x', 'y')",
                "SELECT query_to_xml('delete from dbpeek_people', true, true, '')"
        );
    }

    @Override
    protected List<String> stateProbes() {
        return List.of("SELECT last_value FROM " + PostgresFixture.SEQUENCE);
    }
}
