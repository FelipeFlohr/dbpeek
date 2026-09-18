package dev.felipeflohr.dbpeek.postgres;

import dev.felipeflohr.dbpeek.DbPeek;
import dev.felipeflohr.dbpeek.api.ConnectionSpec;
import dev.felipeflohr.dbpeek.api.ErrorKind;
import dev.felipeflohr.dbpeek.api.QueryExecutionException;
import dev.felipeflohr.dbpeek.api.QueryRejectedException;
import dev.felipeflohr.dbpeek.api.QueryResult;
import dev.felipeflohr.dbpeek.api.ReadOnlyConnection;
import dev.felipeflohr.dbpeek.api.Row;
import dev.felipeflohr.dbpeek.testkit.AdminDatabase;
import dev.felipeflohr.dbpeek.testkit.ContractSchema;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers
class PostgresDialectTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(DockerImageName.parse("postgres").withTag("latest"));

    private static AdminDatabase admin;

    @BeforeAll
    static void createSchema() {
        admin = new AdminDatabase(new PostgresFixture(POSTGRES));
        ContractSchema.create(admin);
        admin.execute("CREATE SEQUENCE dbpeek_seq");
    }

    @AfterAll
    static void dropSchema() {
        ContractSchema.drop(admin);
    }

    private static ReadOnlyConnection open() {
        PostgresFixture fixture = new PostgresFixture(POSTGRES);
        ConnectionSpec spec = ConnectionSpec.builder()
                .url(fixture.jdbcUrl()).username(fixture.username()).password(fixture.password()).build();
        return DbPeek.open(spec, PostgresDialect.INSTANCE);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "SELECT pg_terminate_backend(1)",
            "SELECT public.pg_terminate_backend(1)",
            "SELECT PG_TERMINATE_BACKEND(1)",
            "SELECT * FROM dblink('dbname=x', 'select 1') AS t(a int)",
            "SELECT pg_read_file('/etc/hostname')",
            "SELECT set_config('dbpeek.x', '1', true)",
            "SELECT (SELECT pg_reload_conf())",
            "SELECT 1 UNION ALL SELECT CASE WHEN pg_cancel_backend(1) THEN 1 ELSE 0 END",
            "SELECT \"pg_terminate_backend\"(1)",
            "SELECT pg_catalog.\"pg_read_file\"('/etc/hostname')",
    })
    void forbiddenFunctionsAreRejectedBeforeReachingTheDatabase(String sql) {
        try (ReadOnlyConnection conn = open()) {
            assertThatThrownBy(() -> conn.query(sql))
                    .isInstanceOf(QueryRejectedException.class)
                    .hasMessageContaining("function");
        }
    }

    @Test
    void explainWorks() {
        try (ReadOnlyConnection conn = open()) {
            QueryResult result = conn.query("EXPLAIN SELECT id FROM dbpeek_people");

            assertThat(result.columns()).extracting("name").containsExactly("QUERY PLAN");
            assertThat(result.rows()).isNotEmpty();
        }
    }

    @Test
    void explainAnalyzeOfAWriteIsRejected() {
        try (ReadOnlyConnection conn = open()) {
            assertThatThrownBy(() -> conn.query("EXPLAIN ANALYZE INSERT INTO dbpeek_people (id, name) VALUES (9, 'x')"))
                    .isInstanceOf(QueryRejectedException.class);
        }
        assertThat(admin.count("SELECT COUNT(*) FROM dbpeek_people")).isEqualTo(3);
    }

    @Test
    void sequencesCannotAdvanceInsideTheReadOnlyTransaction() {
        try (ReadOnlyConnection conn = open()) {
            assertThatThrownBy(() -> conn.query("SELECT nextval('dbpeek_seq')"))
                    .isInstanceOf(QueryExecutionException.class)
                    .extracting("sqlState").isEqualTo("25006");
        }
    }

    @Test
    void jsonUuidAndArraysBecomeStrings() {
        try (ReadOnlyConnection conn = open()) {
            Row row = conn.query("SELECT '{\"a\": 1}'::jsonb AS j, "
                    + "'123e4567-e89b-12d3-a456-426614174000'::uuid AS u, "
                    + "ARRAY[1, 2]::int[] AS arr"
            ).rows().get(0);

            assertThat(row.get("j")).isEqualTo("{\"a\": 1}");
            assertThat(row.get("u")).isEqualTo("123e4567-e89b-12d3-a456-426614174000");
            assertThat(row.get("arr")).isEqualTo("{1,2}");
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
