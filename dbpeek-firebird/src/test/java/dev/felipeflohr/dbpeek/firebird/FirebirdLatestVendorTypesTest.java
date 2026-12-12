package dev.felipeflohr.dbpeek.firebird;

import dev.felipeflohr.dbpeek.testkit.TypeCase;

import java.time.OffsetDateTime;
import java.util.List;

class FirebirdLatestVendorTypesTest extends FirebirdVendorTypesTest {

    @Override
    protected FirebirdServer server() {
        return FirebirdServer.FIREBIRD_LATEST;
    }

    @Override
    protected List<TypeCase> versionSpecificCases() {
        return List.of(
                new TypeCase("boolean", "SELECT TRUE FROM RDB$DATABASE", Boolean.TRUE),
                new TypeCase("timestamp with time zone", "SELECT CAST('2024-01-02 03:04:05 +02:00' AS TIMESTAMP WITH TIME ZONE) FROM RDB$DATABASE", OffsetDateTime.parse("2024-01-02T03:04:05+02:00"))
        );
    }
}
