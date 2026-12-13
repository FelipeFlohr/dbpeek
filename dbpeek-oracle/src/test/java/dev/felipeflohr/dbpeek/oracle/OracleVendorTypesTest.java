package dev.felipeflohr.dbpeek.oracle;

import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.testkit.DatabaseFixture;
import dev.felipeflohr.dbpeek.testkit.TypeCase;
import dev.felipeflohr.dbpeek.testkit.VendorTypesTest;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;

abstract class OracleVendorTypesTest extends VendorTypesTest {

    private static final String TABLE = "dbpeek_types";
    private static final String LONG_TABLE = "dbpeek_long_types";
    private static final String LONG_RAW_TABLE = "dbpeek_long_raw_types";

    protected abstract OracleServer server();

    protected abstract String serializedXml();

    @Override
    protected Dialect dialect() {
        return OracleDialect.INSTANCE;
    }

    @Override
    protected DatabaseFixture fixture() {
        return server().fixture();
    }

    @Override
    protected List<String> setupStatements() {
        return List.of(
                "CREATE TABLE " + TABLE + " (text_value CLOB, binary_value BLOB, raw_value RAW(2), xml_value XMLTYPE)",
                "INSERT INTO " + TABLE + " VALUES ('clob text', HEXTORAW('DEAD'), HEXTORAW('BEEF'), XMLTYPE('<a>1</a>'))",
                "CREATE TABLE " + LONG_TABLE + " (long_value LONG)",
                "INSERT INTO " + LONG_TABLE + " VALUES ('long text')",
                "CREATE TABLE " + LONG_RAW_TABLE + " (long_raw_value LONG RAW)",
                "INSERT INTO " + LONG_RAW_TABLE + " VALUES (HEXTORAW('CAFE'))"
        );
    }

    @Override
    protected List<String> teardownStatements() {
        return List.of("DROP TABLE " + TABLE, "DROP TABLE " + LONG_TABLE, "DROP TABLE " + LONG_RAW_TABLE);
    }

    @Override
    protected List<TypeCase> typeCases() {
        return List.of(
                new TypeCase("timestamp with time zone", "SELECT TIMESTAMP '2024-01-02 03:04:05 +02:00' FROM dual", OffsetDateTime.parse("2024-01-02T03:04:05+02:00")),
                new TypeCase("timestamp with local time zone", "SELECT CAST(TIMESTAMP '2024-07-02 03:04:05' AS TIMESTAMP WITH LOCAL TIME ZONE) FROM dual", LocalDateTime.parse("2024-07-02T03:04:05")),
                new TypeCase("interval year to month", "SELECT INTERVAL '1-2' YEAR TO MONTH FROM dual", "1-2"),
                new TypeCase("interval day to second", "SELECT INTERVAL '1 02:03:04' DAY TO SECOND FROM dual", "1 2:3:4.0"),
                new TypeCase("clob", "SELECT text_value FROM " + TABLE, "clob text"),
                new TypeCase("blob", "SELECT binary_value FROM " + TABLE, new byte[] {(byte) 0xde, (byte) 0xad}),
                new TypeCase("raw", "SELECT raw_value FROM " + TABLE, new byte[] {(byte) 0xbe, (byte) 0xef}),
                new TypeCase("long", "SELECT long_value FROM " + LONG_TABLE, "long text"),
                new TypeCase("long raw", "SELECT long_raw_value FROM " + LONG_RAW_TABLE, new byte[] {(byte) 0xca, (byte) 0xfe}),
                new TypeCase("date", "SELECT DATE '2024-01-02' FROM dual", LocalDateTime.parse("2024-01-02T00:00:00")),
                new TypeCase("number", "SELECT CAST(1.5 AS NUMBER(10, 2)) FROM dual", new BigDecimal("1.5")),
                new TypeCase("xmltype", "SELECT xml_value FROM " + TABLE, serializedXml())
        );
    }
}
