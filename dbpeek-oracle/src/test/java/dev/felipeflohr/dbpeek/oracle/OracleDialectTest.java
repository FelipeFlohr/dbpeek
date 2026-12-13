package dev.felipeflohr.dbpeek.oracle;

import dev.felipeflohr.dbpeek.DbPeek;
import dev.felipeflohr.dbpeek.api.ConnectionSpec;
import dev.felipeflohr.dbpeek.api.DbPeekException;
import dev.felipeflohr.dbpeek.api.ErrorKind;
import dev.felipeflohr.dbpeek.api.QueryExecutionException;
import dev.felipeflohr.dbpeek.api.QueryRejectedException;
import dev.felipeflohr.dbpeek.api.ReadOnlyConnection;
import dev.felipeflohr.dbpeek.api.Row;
import dev.felipeflohr.dbpeek.testkit.AdminDatabase;
import dev.felipeflohr.dbpeek.testkit.ContractSchema;
import dev.felipeflohr.dbpeek.testkit.DatabaseFixture;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OracleDialectTest {

    private static AdminDatabase admin;

    @BeforeAll
    static void createSchema() {
        admin = new AdminDatabase(OracleServer.ORACLE_LATEST.fixture());
        ContractSchema.create(admin);
    }

    @AfterAll
    static void dropSchema() {
        ContractSchema.drop(admin);
        admin.close();
    }

    private static ReadOnlyConnection open() {
        DatabaseFixture fixture = OracleServer.ORACLE_LATEST.fixture();
        ConnectionSpec spec = ConnectionSpec.builder()
                .url(fixture.jdbcUrl()).username(fixture.username()).password(fixture.password()).build();
        return DbPeek.open(spec, OracleDialect.INSTANCE);
    }

    @Test
    void vendorTypesAreNormalized() {
        try (ReadOnlyConnection conn = open()) {
            Row row = conn.query("SELECT "
                    + "TIMESTAMP '2024-01-02 03:04:05 +02:00' AS tz, "
                    + "CAST(TIMESTAMP '2024-01-02 03:04:05' AS TIMESTAMP WITH LOCAL TIME ZONE) AS ltz, "
                    + "INTERVAL '1-2' YEAR TO MONTH AS ym, "
                    + "INTERVAL '3 04:05:06' DAY TO SECOND AS ds, "
                    + "TO_CLOB('big text') AS c, "
                    + "UTL_RAW.CAST_TO_RAW('ab') AS r, "
                    + "SYSDATE AS d "
                    + "FROM DUAL"
            ).rows().get(0);

            assertThat(row.get("tz")).isEqualTo(OffsetDateTime.of(2024, 1, 2, 3, 4, 5, 0, ZoneOffset.ofHours(2)));
            assertThat(row.get("ltz")).isInstanceOf(LocalDateTime.class);
            assertThat(row.get("ym")).isEqualTo("1-2");
            assertThat(row.get("ds")).asString().startsWith("3 4:5:6");
            assertThat(row.get("c")).isEqualTo("big text");
            assertThat(row.get("r")).isEqualTo(new byte[]{'a', 'b'});
            assertThat(row.get("d")).isInstanceOf(LocalDateTime.class);
        }
    }

    @Test
    void numbersArriveAsBigDecimal() {
        try (ReadOnlyConnection conn = open()) {
            Row row = conn.query("SELECT id FROM dbpeek_people WHERE id = 1").rows().get(0);

            assertThat(row.get("id")).isInstanceOf(BigDecimal.class);
        }
    }

    @Test
    void invalidIdentifierIsClassified() {
        try (ReadOnlyConnection conn = open()) {
            assertThatThrownBy(() -> conn.query("SELECT nope FROM dbpeek_people"))
                    .isInstanceOf(QueryExecutionException.class)
                    .extracting("kind", "vendorCode").containsExactly(ErrorKind.UNKNOWN_IDENTIFIER, 904);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "SELECT UTL_HTTP.REQUEST('http://127.0.0.1:1/') FROM DUAL",
            "SELECT SYS.UTL_HTTP.REQUEST('http://127.0.0.1:1/') FROM DUAL",
            "SELECT \"UTL_HTTP\".\"REQUEST\"('http://127.0.0.1:1/') FROM DUAL",
            "SELECT UTL_INADDR.GET_HOST_ADDRESS('localhost') FROM DUAL",
            "SELECT DBMS_LOCK.REQUEST(424242) FROM DUAL",
            "SELECT DBMS_XMLGEN.GETXML('SELECT name FROM dbpeek_people') FROM DUAL",
            "SELECT DBMS_PIPE.RECEIVE_MESSAGE('dbpeek', 10) FROM DUAL",
            "SELECT HTTPURITYPE('http://127.0.0.1:1/').GETCLOB() FROM DUAL",
            "SELECT HTTPURITYPE.CREATEURI('http://127.0.0.1:1/').GETCLOB() FROM DUAL",
            "SELECT SYS.HTTPURITYPE.CREATEURI('http://127.0.0.1:1/').GETBLOB() FROM DUAL",
            "SELECT \"HTTPURITYPE\".\"CREATEURI\"('http://127.0.0.1:1/').GETXML() FROM DUAL",
            "SELECT XDBURITYPE.CREATEURI('/public/dbpeek.xml').GETCLOB() FROM DUAL",
            "SELECT DBURITYPE.CREATEURI('/DBPEEK_PEOPLE/ROW/NAME').GETCLOB() FROM DUAL",
            "SELECT URIFACTORY.GETURI('http://127.0.0.1:1/').GETCLOB() FROM DUAL",
            "SELECT id FROM dbpeek_people WHERE UTL_INADDR.GET_HOST_NAME('127.0.0.1') IS NOT NULL",
            "SELECT UTL_INADDR.GET_HOST_NAME FROM DUAL",
            "SELECT DBMS_SQL.OPEN_CURSOR FROM DUAL",
            "SELECT TO_CLOB(BFILENAME('DATA_PUMP_DIR', 'x.log')) FROM DUAL",
            "SELECT APEX_WEB_SERVICE.MAKE_REST_REQUEST('http://127.0.0.1:1/', 'GET') FROM DUAL",
            "SELECT DBMS_CLOUD.SEND_REQUEST('c', 'http://127.0.0.1:1/', 'GET') FROM DUAL",
    })
    void forbiddenFunctionsAreRejectedBeforeReachingTheDatabase(String sql) {
        try (ReadOnlyConnection conn = open()) {
            assertThatThrownBy(() -> conn.query(sql))
                    .isInstanceOf(QueryRejectedException.class)
                    .hasMessageContaining("function");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "SELECT /* /* */ UTL_INADDR.GET_HOST_NAME('127.0.0.1') AS x, -- */\n1 AS y FROM DUAL",
            "SELECT /* /* */ DBMS_LOCK.REQUEST(424242) AS x, -- */\n1 AS y FROM DUAL",
            "SELECT id FROM dbpeek_people /* /* */ FOR UPDATE -- */",
            "SELECT 1 FROM DUAL WHERE 'a' LIKE 'a' ESCAPE SUBSTR(UTL_INADDR.GET_HOST_NAME('127.0.0.1'), 1, 1)",
            "SELECT * FROM XMLTABLE('/a' PASSING XMLTYPE('<a>' || UTL_INADDR.GET_HOST_NAME('127.0.0.1') || '</a>') COLUMNS a VARCHAR2(100) PATH '.')",
            "SELECT MAX(id) KEEP (DENSE_RANK FIRST ORDER BY UTL_INADDR.GET_HOST_NAME('127.0.0.1')) FROM dbpeek_people",
            "SELECT 2 //* x */ LENGTH(UTL_INADDR.GET_HOST_NAME('127.0.0.1')) AS x FROM DUAL",
    })
    void forbiddenCallsSmuggledPastTheParserAreRejectedBeforeReachingTheDatabase(String sql) {
        try (ReadOnlyConnection conn = open()) {
            assertThatThrownBy(() -> conn.query(sql)).isInstanceOf(QueryRejectedException.class);
        }
    }

    @Test
    void userDefinedFunctionsSharingASystemPackageMemberNameStayAllowed() {
        try (ReadOnlyConnection conn = open()) {
            assertThatThrownBy(() -> conn.query("SELECT REQUEST('x') FROM DUAL"))
                    .isInstanceOf(QueryExecutionException.class)
                    .extracting("kind").isEqualTo(ErrorKind.UNKNOWN_IDENTIFIER);
        }
    }

    @Test
    void explainPlanNeverWritesThePlanTable() {
        try (ReadOnlyConnection conn = open()) {
            assertThatThrownBy(() -> conn.query("EXPLAIN PLAN FOR SELECT id FROM dbpeek_people"))
                    .isInstanceOf(DbPeekException.class);
        }
        if (admin.tableExists("plan_table")) {
            assertThat(admin.count("SELECT COUNT(*) FROM plan_table")).isZero();
        }
    }
}
