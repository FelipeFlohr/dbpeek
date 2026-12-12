package dev.felipeflohr.dbpeek.firebird;

class FirebirdLatestKnownGapsTest extends FirebirdKnownGapsTest {

    @Override
    protected FirebirdServer server() {
        return FirebirdServer.FIREBIRD_LATEST;
    }
}
