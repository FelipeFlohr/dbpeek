package dev.felipeflohr.dbpeek.oracle;

class Oracle11VendorTypesTest extends OracleVendorTypesTest {

    @Override
    protected OracleServer server() {
        return OracleServer.ORACLE_11;
    }

    @Override
    protected String serializedXml() {
        return "<a>1</a>";
    }
}
