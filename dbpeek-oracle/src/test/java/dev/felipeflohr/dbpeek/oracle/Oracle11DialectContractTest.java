package dev.felipeflohr.dbpeek.oracle;

class Oracle11DialectContractTest extends OracleDialectContractTest {

    @Override
    protected OracleServer server() {
        return OracleServer.ORACLE_11;
    }
}
