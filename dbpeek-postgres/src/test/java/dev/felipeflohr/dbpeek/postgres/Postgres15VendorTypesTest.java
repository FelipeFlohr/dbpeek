package dev.felipeflohr.dbpeek.postgres;

class Postgres15VendorTypesTest extends PostgresVendorTypesTest {

    @Override
    protected PostgresServer server() {
        return PostgresServer.POSTGRES_15;
    }
}
