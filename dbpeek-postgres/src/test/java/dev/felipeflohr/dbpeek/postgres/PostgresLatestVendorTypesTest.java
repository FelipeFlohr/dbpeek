package dev.felipeflohr.dbpeek.postgres;

class PostgresLatestVendorTypesTest extends PostgresVendorTypesTest {

    @Override
    protected PostgresServer server() {
        return PostgresServer.POSTGRES_LATEST;
    }
}
