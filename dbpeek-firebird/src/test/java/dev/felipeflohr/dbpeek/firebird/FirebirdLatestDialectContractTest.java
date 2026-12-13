package dev.felipeflohr.dbpeek.firebird;

class FirebirdLatestDialectContractTest extends FirebirdDialectContractTest {

    @Override
    protected FirebirdServer server() {
        return FirebirdServer.FIREBIRD_LATEST;
    }
}
