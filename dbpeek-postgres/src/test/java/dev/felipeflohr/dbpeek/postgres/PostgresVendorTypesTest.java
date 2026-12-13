package dev.felipeflohr.dbpeek.postgres;

import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.testkit.DatabaseFixture;
import dev.felipeflohr.dbpeek.testkit.TypeCase;
import dev.felipeflohr.dbpeek.testkit.VendorTypesTest;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

abstract class PostgresVendorTypesTest extends VendorTypesTest {

    protected abstract PostgresServer server();

    @Override
    protected Dialect dialect() {
        return PostgresDialect.INSTANCE;
    }

    @Override
    protected DatabaseFixture fixture() {
        return server().fixture();
    }

    @Override
    protected List<TypeCase> typeCases() {
        return List.of(
                new TypeCase("json", "SELECT CAST('{\"a\":1}' AS json)", "{\"a\":1}"),
                new TypeCase("jsonb", "SELECT CAST('{\"a\":1}' AS jsonb)", "{\"a\": 1}"),
                new TypeCase("uuid", "SELECT CAST('a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a11' AS uuid)", "a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a11"),
                new TypeCase("int array", "SELECT ARRAY[1, 2]", "{1,2}"),
                new TypeCase("interval", "SELECT CAST('1 day 02:03:04' AS interval)", "1 days 2 hours 3 mins 4 secs"),
                new TypeCase("bytea", "SELECT decode('dead', 'hex')", new byte[] {(byte) 0xde, (byte) 0xad}),
                new TypeCase("timestamptz", "SELECT CAST('2024-01-02 03:04:05+00' AS timestamptz)", OffsetDateTime.parse("2024-01-02T03:04:05Z")),
                new TypeCase("boolean", "SELECT true", Boolean.TRUE),
                new TypeCase("numeric", "SELECT CAST(1.5 AS numeric(38, 10))", new BigDecimal("1.5000000000"))
        );
    }
}
