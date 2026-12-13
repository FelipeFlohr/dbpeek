package dev.felipeflohr.dbpeek.oracle;

class OracleLatestDialectContractTest extends OracleDialectContractTest {

    @Override
    protected OracleServer server() {
        return OracleServer.ORACLE_LATEST;
    }
}
