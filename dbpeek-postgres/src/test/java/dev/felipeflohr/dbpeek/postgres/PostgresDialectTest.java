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
import dev.felipeflohr.dbpeek.testkit.DatabaseFixture;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.OffsetDateTime;
import java.util.TimeZone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

class PostgresDialectTest {

    private static final String SMUGGLED_TABLE = "dbpeek_smuggled";
    private static final String SMUGGLED_LOCK_COUNT =
            "SELECT COUNT(*) FROM pg_locks WHERE locktype = 'advisory' AND objid = 424243";

    private static AdminDatabase admin;

    @BeforeAll
    static void createSchema() {
        admin = new AdminDatabase(PostgresServer.POSTGRES_LATEST.fixture());
        ContractSchema.create(admin);
        admin.execute("CREATE SEQUENCE dbpeek_seq");
        admin.execute("CREATE TABLE " + SMUGGLED_TABLE + " (id INTEGER)");
    }

    @AfterAll
    static void dropSchema() {
        ContractSchema.drop(admin);
        admin.execute("DROP SEQUENCE dbpeek_seq");
        admin.execute("DROP TABLE " + SMUGGLED_TABLE);
        admin.close();
    }

    private static ReadOnlyConnection open() {
        DatabaseFixture fixture = PostgresServer.POSTGRES_LATEST.fixture();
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
            "SELECT pg_advisory_lock(1)",
            "SELECT pg_advisory_lock_shared(1)",
            "SELECT pg_try_advisory_lock(1)",
            "SELECT pg_advisory_xact_lock(1)",
            "SELECT pg_switch_wal()",
            "SELECT pg_create_restore_point('x')",
            "SELECT pg_stat_reset()",
            "SELECT pg_stat_reset_shared('bgwriter')",
            "SELECT pg_backup_start('x')",
            "SELECT pg_log_backend_memory_contexts(1)",
            "SELECT * FROM pg_ls_waldir()",
            "SELECT * FROM pg_ls_tmpdir()",
            "SELECT * FROM pg_ls_archive_statusdir()",
            "SELECT pg_promote()",
            "SELECT pg_wal_replay_pause()",
            "SELECT pg_export_snapshot()",
            "SELECT current_setting('data_directory')",
            "SELECT lo_unlink(1)",
            "SELECT lo_create(1)",
            "SELECT lo_put(1, 0, '\\x00'::bytea)",
            "SELECT lo_from_bytea(0, '\\x00'::bytea)",
            "SELECT lo_get(1)",
            "SELECT dblink_open('c')",
            "SELECT dblink_fetch('c', 1)",
            "SELECT dblink_send_query('c', 'select 1')",
            "SELECT dblink_get_result('c')",
            "SELECT dblink_close('c')",
            "SELECT dblink_get_connections()",
            "SELECT dblink_cancel_query('c')",
            "SELECT dblink_error_message('c')",
            "SELECT dblink_connect_u('dbname=x')",
            "SELECT query_to_xml('select 1', false, true, '')",
            "SELECT table_to_xml('t', false, true, '')",
            "SELECT pg_create_physical_replication_slot('x')",
            "SELECT pg_try_advisory_lock_shared(1)",
            "SELECT pg_advisory_unlock_all()",
            "SELECT * FROM pg_ls_logdir()",
            "SELECT * FROM ts_stat('SELECT to_tsvector(''x'')')",
            "SELECT ts_rewrite('a'::tsquery, 'SELECT ''a''::tsquery, ''b''::tsquery')",
            "SELECT * FROM pg_logical_slot_get_binary_changes('x', NULL, NULL)",
            "SELECT pg_copy_physical_replication_slot('x', 'y')",
            "SELECT pg_copy_logical_replication_slot('x', 'y')",
            "SELECT pg_stat_reset_slru()",
            "SELECT pg_stat_reset_replication_slot(NULL)",
            "SELECT * FROM crosstab('SELECT 1, 2, 3') AS t(a int, b int)",
            "SELECT * FROM connectby('t', 'id', 'parent', '1', 0) AS t(id text, parent text, level int)",
            "SELECT pg_stat_reset_single_function_counters(1)",
            "SELECT pg_stat_reset_subscription_stats(NULL)",
            "SELECT pg_stat_reset_backend_stats(1)",
            "SELECT pg_restore_relation_stats('relation', 't'::regclass, 'relpages', 1)",
            "SELECT pg_clear_attribute_stats('public', 't', 'a', false)",
            "SELECT pg_backup_stop()",
            "SELECT pg_wal_replay_resume()",
            "SELECT pg_log_standby_snapshot()",
            "SELECT pg_advisory_unlock(1)",
            "SELECT pg_current_xact_id()",
            "SELECT txid_current()",
            "SELECT pg_notify('c', 'x')",
            "SELECT pg_sync_replication_slots()",
            "SELECT pg_replication_origin_create('x')",
            "SELECT pg_replication_origin_session_setup('x')",
            "SELECT pg_import_system_collations('pg_catalog')",
            "SELECT schema_to_xml('public', false, true, '')",
            "SELECT database_to_xml(false, true, '')",
            "SELECT * FROM pg_ls_replslotdir('x')",
            "SELECT lo_open(1, 131072)",
            "SELECT lowrite(0, '\\x00'::bytea)",
            "SELECT pg_truncate_visibility_map('t')",
            "SELECT heap_force_kill('t', ARRAY['(0,1)']::tid[])",
            "SELECT pg_buffercache_evict(1)",
            "SELECT postgres_fdw_disconnect_all()",
            "SELECT dblink_disconnect()",
    })
    void forbiddenFunctionsAreRejectedBeforeReachingTheDatabase(String sql) {
        try (ReadOnlyConnection conn = open()) {
            assertThatThrownBy(() -> conn.query(sql))
                    .isInstanceOf(QueryRejectedException.class)
                    .hasMessageContaining("function");
        }
    }

    @Test
    void advisoryLockIsRejectedAndNeverAcquiredOnTheServer() {
        try (ReadOnlyConnection conn = open()) {
            assertThatThrownBy(() -> conn.query("SELECT pg_advisory_lock(424242)"))
                    .isInstanceOf(QueryRejectedException.class)
                    .hasMessageContaining("function");

            assertThat(admin.count("SELECT COUNT(*) FROM pg_locks WHERE locktype = 'advisory' AND objid = 424242")).isZero();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "SELECT $a$ -- $a$ AS x; SELECT pg_try_advisory_lock(424243)",
            "SELECT $a$ /* $a$ AS x; SELECT pg_try_advisory_lock(424243) /* */",
            "SELECT * FROM ts_stat('SELECT to_tsvector(pg_try_advisory_lock(424243)::text)')",
            "SELECT 1 WHERE 'a' LIKE 'a' ESCAPE substr(pg_try_advisory_lock(424243)::text, 1, 0)",
            "SELECT 1 WHERE 'a' SIMILAR TO 'a' ESCAPE substr(pg_try_advisory_lock(424243)::text, 1, 0)",
            "SELECT '{}'::jsonb ->> pg_try_advisory_lock(424243)::text",
            "SELECT '{}'::jsonb -> pg_try_advisory_lock(424243)::text",
            "SELECT * FROM XMLTABLE('/a' PASSING (SELECT ('<a>' || pg_try_advisory_lock(424243) || '</a>')::xml) COLUMNS a text)",
            "/* /* */ SELECT 1 -- */ SELECT pg_try_advisory_lock(424243)",
            "SELECT 2 //* x */ pg_try_advisory_lock(424243)::int",
            "SELECT $a$ -- $a$, pg_try_advisory_lock(424243)",
            "SELECT a[pg_try_advisory_lock(424243)::int] FROM (SELECT ARRAY[1] AS a) s",
    })
    void advisoryLockSmuggledPastTheGuardsIsRejectedAndNeverAcquired(String sql) {
        try (ReadOnlyConnection conn = open()) {
            Throwable thrown = catchThrowable(() -> conn.query(sql));

            assertThat(admin.count(SMUGGLED_LOCK_COUNT)).isZero();
            assertThat(thrown).isInstanceOf(QueryRejectedException.class);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"2024-11-03T05:30:00Z", "2024-11-03T06:30:00Z"})
    void timestampWithTimeZoneKeepsTheInstantInsideTheDaylightSavingFallBackHour(String instant) {
        TimeZone original = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
        try (ReadOnlyConnection conn = open()) {
            QueryResult result = conn.query("SELECT CAST('" + instant + "' AS timestamptz) AS v");

            assertThat(result.rows().get(0).get("v")).isEqualTo(OffsetDateTime.parse(instant));
        } finally {
            TimeZone.setDefault(original);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "SELECT $a$ -- $a$ AS x; COMMIT; BEGIN READ WRITE; INSERT INTO dbpeek_smuggled VALUES (1); COMMIT",
            "SELECT $a$ /* $a$ AS x; COMMIT; BEGIN READ WRITE; INSERT INTO dbpeek_smuggled VALUES (1); COMMIT /* */",
            "/* /* */ SELECT 1 -- */ INSERT INTO dbpeek_smuggled VALUES (1)",
    })
    void secondStatementHiddenFromTheGuardsIsRejectedAndNeverCommits(String sql) {
        admin.execute("DELETE FROM " + SMUGGLED_TABLE);

        try (ReadOnlyConnection conn = open()) {
            Throwable thrown = catchThrowable(() -> conn.query(sql));

            assertThat(admin.count("SELECT COUNT(*) FROM " + SMUGGLED_TABLE)).isZero();
            assertThat(thrown).isInstanceOf(QueryRejectedException.class);
        }
    }

    @Test
    void sqlExecutingXmlFunctionsCannotSmuggleAnotherForbiddenFunction() {
        try (ReadOnlyConnection conn = open()) {
            assertThatThrownBy(() -> conn.query("SELECT query_to_xml('SELECT pg_sleep(0)', false, true, '')"))
                    .isInstanceOf(QueryRejectedException.class)
                    .hasMessageContaining("function");
        }
    }

    @Test
    void replicationSlotIsRejectedAndNeverCreatedOnTheServer() {
        try (ReadOnlyConnection conn = open()) {
            assertThatThrownBy(() -> conn.query("SELECT pg_create_physical_replication_slot('dbpeek_test_slot')"))
                    .isInstanceOf(QueryRejectedException.class)
                    .hasMessageContaining("function");
        }

        assertThat(admin.count("SELECT COUNT(*) FROM pg_replication_slots WHERE slot_name = 'dbpeek_test_slot'")).isZero();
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
