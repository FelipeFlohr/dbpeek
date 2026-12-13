package dev.felipeflohr.dbpeek.firebird;

class Firebird25DialectContractTest extends FirebirdDialectContractTest {

    @Override
    protected FirebirdServer server() {
        return FirebirdServer.FIREBIRD_25;
    }
}
