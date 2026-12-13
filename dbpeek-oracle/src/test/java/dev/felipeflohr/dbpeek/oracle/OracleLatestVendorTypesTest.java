package dev.felipeflohr.dbpeek.oracle;

class OracleLatestVendorTypesTest extends OracleVendorTypesTest {

    @Override
    protected OracleServer server() {
        return OracleServer.ORACLE_LATEST;
    }

    @Override
    protected String serializedXml() {
        return "<a>1</a>\n";
    }
}
