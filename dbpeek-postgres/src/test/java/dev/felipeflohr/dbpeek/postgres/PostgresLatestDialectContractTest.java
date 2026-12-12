package dev.felipeflohr.dbpeek.postgres;

class PostgresLatestDialectContractTest extends PostgresDialectContractTest {

    @Override
    protected PostgresServer server() {
        return PostgresServer.POSTGRES_LATEST;
    }
}
