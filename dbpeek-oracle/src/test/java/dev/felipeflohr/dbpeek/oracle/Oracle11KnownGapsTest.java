package dev.felipeflohr.dbpeek.oracle;

class Oracle11KnownGapsTest extends OracleKnownGapsTest {

    @Override
    protected OracleServer server() {
        return OracleServer.ORACLE_11;
    }
}
