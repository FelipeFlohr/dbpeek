package dev.felipeflohr.dbpeek.firebird;

class Firebird25KnownGapsTest extends FirebirdKnownGapsTest {

    @Override
    protected FirebirdServer server() {
        return FirebirdServer.FIREBIRD_25;
    }
}
