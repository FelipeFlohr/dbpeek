package dev.felipeflohr.dbpeek.firebird;

import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.testkit.DatabaseFixture;
import dev.felipeflohr.dbpeek.testkit.TypeCase;
import dev.felipeflohr.dbpeek.testkit.VendorTypesTest;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Stream;

abstract class FirebirdVendorTypesTest extends VendorTypesTest {

    private static final String TABLE = "dbpeek_types";

    protected abstract FirebirdServer server();

    protected List<TypeCase> versionSpecificCases() {
        return List.of();
    }

    @Override
    protected Dialect dialect() {
        return FirebirdDialect.INSTANCE;
    }

    @Override
    protected DatabaseFixture fixture() {
        return server().fixture();
    }

    @Override
    protected List<String> setupStatements() {
        return List.of(
                "CREATE TABLE " + TABLE + " (text_value BLOB SUB_TYPE TEXT, binary_value BLOB SUB_TYPE BINARY)",
                "INSERT INTO " + TABLE + " VALUES ('blob text', x'DEAD')"
        );
    }

    @Override
    protected List<String> teardownStatements() {
        return List.of("DROP TABLE " + TABLE);
    }

    @Override
    protected List<TypeCase> typeCases() {
        List<TypeCase> common = List.of(
                new TypeCase("text blob", "SELECT text_value FROM " + TABLE, "blob text"),
                new TypeCase("binary blob", "SELECT binary_value FROM " + TABLE, new byte[] {(byte) 0xde, (byte) 0xad}),
                new TypeCase("timestamp", "SELECT CAST('2024-01-02 03:04:05' AS TIMESTAMP) FROM RDB$DATABASE", LocalDateTime.parse("2024-01-02T03:04:05")),
                new TypeCase("numeric", "SELECT CAST(1.5 AS NUMERIC(18, 4)) FROM RDB$DATABASE", new BigDecimal("1.5000"))
        );
        return Stream.concat(common.stream(), versionSpecificCases().stream()).toList();
    }
}
