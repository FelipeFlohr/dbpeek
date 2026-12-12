package dev.felipeflohr.dbpeek.postgres;

class Postgres15DialectContractTest extends PostgresDialectContractTest {

    @Override
    protected PostgresServer server() {
        return PostgresServer.POSTGRES_15;
    }
}
