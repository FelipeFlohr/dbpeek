package dev.felipeflohr.dbpeek.firebird;

class Firebird25VendorTypesTest extends FirebirdVendorTypesTest {

    @Override
    protected FirebirdServer server() {
        return FirebirdServer.FIREBIRD_25;
    }
}
