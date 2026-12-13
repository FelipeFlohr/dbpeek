package dev.felipeflohr.dbpeek.firebird;

import dev.felipeflohr.dbpeek.DbPeek;
import dev.felipeflohr.dbpeek.api.ConnectionSpec;
import dev.felipeflohr.dbpeek.api.ErrorKind;
import dev.felipeflohr.dbpeek.api.GuardLayer;
import dev.felipeflohr.dbpeek.api.QueryExecutionException;
import dev.felipeflohr.dbpeek.api.QueryRejectedException;
import dev.felipeflohr.dbpeek.api.QueryResult;
import dev.felipeflohr.dbpeek.api.ReadOnlyConnection;
import dev.felipeflohr.dbpeek.testkit.AdminDatabase;
import dev.felipeflohr.dbpeek.testkit.ContractSchema;
import dev.felipeflohr.dbpeek.testkit.DatabaseFixture;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

class FirebirdDialectTest {

    private static AdminDatabase admin;

    private static final String PROFILER_TABLE_COUNT =
            "SELECT COUNT(*) FROM RDB$RELATIONS WHERE RDB$RELATION_NAME LIKE 'PLG$PROF%'";

    private static final String GENERATOR_VALUE = "SELECT GEN_ID(dbpeek_gen, 0) FROM RDB$DATABASE";

    @BeforeAll
    static void createSchema() {
        admin = new AdminDatabase(FirebirdServer.FIREBIRD_LATEST.fixture());
        ContractSchema.create(admin);
        admin.execute("CREATE SEQUENCE dbpeek_gen");
    }

    @AfterAll
    static void dropSchema() {
        ContractSchema.drop(admin);
        admin.execute("DROP SEQUENCE dbpeek_gen");
        admin.close();
    }

    private static ReadOnlyConnection open() {
        DatabaseFixture fixture = FirebirdServer.FIREBIRD_LATEST.fixture();
        ConnectionSpec spec = ConnectionSpec.builder()
                .url(fixture.jdbcUrl()).username(fixture.username()).password(fixture.password()).build();
        return DbPeek.open(spec, FirebirdDialect.INSTANCE);
    }

    @Test
    void acceptsBothUrlPrefixes() {
        assertThat(FirebirdDialect.INSTANCE.accepts("jdbc:firebirdsql://h/db")).isTrue();
        assertThat(FirebirdDialect.INSTANCE.accepts("jdbc:firebird://h/db")).isTrue();
        assertThat(FirebirdDialect.INSTANCE.accepts("jdbc:postgresql://h/db")).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "SELECT FIRST 2 SKIP 1 id FROM dbpeek_people",
            "SELECT id FROM dbpeek_people ROWS 1 TO 2",
    })
    void firebirdSpecificRowLimitsAreRejectedByTheParser(String sql) {
        try (ReadOnlyConnection conn = open()) {
            assertThatThrownBy(() -> conn.query(sql))
                    .isInstanceOf(QueryRejectedException.class)
                    .extracting("layer").isEqualTo(GuardLayer.SYNTAX);
        }
    }

    @Test
    void standardOffsetFetchWorks() {
        try (ReadOnlyConnection conn = open()) {
            QueryResult result = conn.query("SELECT id FROM dbpeek_people ORDER BY id OFFSET 1 ROWS FETCH FIRST 2 ROWS ONLY");

            assertThat(result.rows()).extracting(row -> ((Number) row.get("id")).intValue()).containsExactly(2, 3);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "SELECT RDB$PROFILER.START_SESSION('x', 1) FROM RDB$DATABASE",
            "SELECT \"RDB$PROFILER\".\"START_SESSION\"('x', 1) FROM RDB$DATABASE",
            "SELECT rdb$profiler.start_session('x', 1, 123) FROM RDB$DATABASE",
            "SELECT * FROM RDB$PROFILER.FINISH_SESSION(TRUE)",
            "SELECT * FROM RDB$PROFILER.PAUSE_SESSION(TRUE)",
            "SELECT * FROM RDB$PROFILER.RESUME_SESSION()",
            "SELECT * FROM RDB$PROFILER.CANCEL_SESSION()",
            "SELECT * FROM RDB$PROFILER.DISCARD()",
            "SELECT * FROM RDB$PROFILER.FLUSH()",
            "SELECT * FROM RDB$PROFILER.SET_FLUSH_INTERVAL(1)",
            "SELECT GEN_ID(dbpeek_gen, 1) FROM RDB$DATABASE",
            "SELECT GEN_ID(dbpeek_gen, -5) FROM RDB$DATABASE",
            "SELECT id FROM dbpeek_people WHERE id > GEN_ID(dbpeek_gen, 1)",
            "SELECT CASE WHEN GEN_ID(dbpeek_gen, 1) > 0 THEN 1 ELSE 0 END FROM RDB$DATABASE",
            "SELECT id FROM dbpeek_people ORDER BY GEN_ID(dbpeek_gen, 1)",
            "SELECT (SELECT GEN_ID(dbpeek_gen, 1) FROM RDB$DATABASE) AS v FROM RDB$DATABASE",
            "SELECT RDB$SET_CONTEXT('USER_SESSION', 'k', 'v') FROM RDB$DATABASE",
            "SELECT RDB$BLOB_UTIL.NEW_BLOB(TRUE, TRUE) FROM RDB$DATABASE",
    })
    void forbiddenFunctionsAreRejectedBeforeReachingTheDatabase(String sql) {
        try (ReadOnlyConnection conn = open()) {
            assertThatThrownBy(() -> conn.query(sql))
                    .isInstanceOf(QueryRejectedException.class)
                    .hasMessageContaining("function");
        }
    }

    @Test
    void profilerSessionIsRejectedAndNoProfilerTableIsCreated() {
        assertThat(admin.count(PROFILER_TABLE_COUNT)).isZero();

        try (ReadOnlyConnection conn = open()) {
            assertThatThrownBy(() -> conn.query("SELECT RDB$PROFILER.START_SESSION('x', 1) FROM RDB$DATABASE"))
                    .isInstanceOf(QueryRejectedException.class)
                    .extracting("layer").isEqualTo(GuardLayer.SYNTAX);
        }

        assertThat(admin.count(PROFILER_TABLE_COUNT)).isZero();
    }

    @Test
    void genIdIsRejectedAndTheGeneratorNeverAdvances() {
        long before = admin.count(GENERATOR_VALUE);

        try (ReadOnlyConnection conn = open()) {
            assertThatThrownBy(() -> conn.query("SELECT GEN_ID(dbpeek_gen, 1) FROM RDB$DATABASE"))
                    .isInstanceOf(QueryRejectedException.class)
                    .extracting("layer").isEqualTo(GuardLayer.SYNTAX);
            assertThatThrownBy(() -> conn.query("SELECT GEN_ID(dbpeek_gen, -5) FROM RDB$DATABASE"))
                    .isInstanceOf(QueryRejectedException.class)
                    .extracting("layer").isEqualTo(GuardLayer.SYNTAX);
        }

        assertThat(admin.count(GENERATOR_VALUE)).isEqualTo(before);
    }

    @Test
    void sessionContextIsRejectedAndDoesNotLeakIntoLaterQueries() {
        try (ReadOnlyConnection conn = open()) {
            assertThatThrownBy(() -> conn.query("SELECT RDB$SET_CONTEXT('USER_SESSION', 'dbpeek', 'tampered') FROM RDB$DATABASE"))
                    .isInstanceOf(QueryRejectedException.class)
                    .extracting("layer").isEqualTo(GuardLayer.SYNTAX);

            QueryResult result = conn.query("SELECT RDB$GET_CONTEXT('USER_SESSION', 'dbpeek') AS v FROM RDB$DATABASE");

            assertThat(result.rows().get(0).get("v")).isNull();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "SELECT /* /* */ GEN_ID(dbpeek_gen, 1) AS x, -- */\n1 AS y FROM RDB$DATABASE",
            "SELECT 1 FROM RDB$DATABASE WHERE 'a' LIKE 'a' ESCAPE SUBSTRING(CAST(GEN_ID(dbpeek_gen, 1) AS VARCHAR(20)) FROM 1 FOR 1)",
            "SELECT 2 //* x */ GEN_ID(dbpeek_gen, 1) AS x FROM RDB$DATABASE",
    })
    void generatorSmuggledPastTheGuardsIsRejectedAndNeverAdvances(String sql) {
        long before = admin.count(GENERATOR_VALUE);

        try (ReadOnlyConnection conn = open()) {
            Throwable thrown = catchThrowable(() -> conn.query(sql));

            assertThat(admin.count(GENERATOR_VALUE)).isEqualTo(before);
            assertThat(thrown).isInstanceOf(QueryRejectedException.class);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "SELECT /* /* */ RDB$SET_CONTEXT('USER_SESSION', 'dbpeek', 'tampered') AS x, -- */\n1 AS y FROM RDB$DATABASE",
            "SELECT 2 //* x */ RDB$SET_CONTEXT('USER_SESSION', 'dbpeek', 'tampered') AS x FROM RDB$DATABASE",
            "SELECT 1 FROM RDB$DATABASE WHERE 'a' LIKE 'a' ESCAPE CAST(RDB$SET_CONTEXT('USER_SESSION', 'dbpeek', 'tampered') AS CHAR(1))",
            "SELECT 1 FROM RDB$DATABASE WHERE 'a' SIMILAR TO 'a' ESCAPE CAST(RDB$SET_CONTEXT('USER_SESSION', 'dbpeek', 'tampered') AS CHAR(1))",
    })
    void sessionContextSmuggledPastTheGuardsIsRejectedAndDoesNotLeak(String sql) {
        try (ReadOnlyConnection conn = open()) {
            Throwable thrown = catchThrowable(() -> conn.query(sql));
            QueryResult result = conn.query("SELECT RDB$GET_CONTEXT('USER_SESSION', 'dbpeek') AS v FROM RDB$DATABASE");

            assertThat(result.rows().get(0).get("v")).isNull();
            assertThat(thrown).isInstanceOf(QueryRejectedException.class);
        }
    }

    @Test
    void unknownColumnIsClassified() {
        try (ReadOnlyConnection conn = open()) {
            assertThatThrownBy(() -> conn.query("SELECT nope FROM dbpeek_people"))
                    .isInstanceOf(QueryExecutionException.class)
                    .extracting("kind").isEqualTo(ErrorKind.UNKNOWN_IDENTIFIER);
        }
    }
}
