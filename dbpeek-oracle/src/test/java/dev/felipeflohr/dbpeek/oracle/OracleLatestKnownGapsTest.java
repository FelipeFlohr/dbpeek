package dev.felipeflohr.dbpeek.oracle;

class OracleLatestKnownGapsTest extends OracleKnownGapsTest {

    @Override
    protected OracleServer server() {
        return OracleServer.ORACLE_LATEST;
    }
}
