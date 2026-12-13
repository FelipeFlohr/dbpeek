package dev.felipeflohr.dbpeek.postgres;

import dev.felipeflohr.dbpeek.api.Column;
import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.api.ErrorKind;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.postgresql.util.PGobject;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PostgresDialect implements Dialect {

    public static final PostgresDialect INSTANCE = new PostgresDialect();

    private static final String URL_PREFIX = "jdbc:postgresql:";
    private static final String TIMESTAMP_WITH_TIME_ZONE = "timestamptz";

    private static final String READ_ONLY = "readOnly";
    private static final String OPTIONS = "options";
    private static final String READ_ONLY_SESSION = "-c default_transaction_read_only=on";

    private static final Map<String, String> READ_ONLY_PROPERTIES = Map.of(
            READ_ONLY, "true",
            OPTIONS, READ_ONLY_SESSION
    );

    private static final Set<String> FORBIDDEN_FUNCTIONS = Set.of(
            "pg_terminate_backend", "pg_cancel_backend", "pg_reload_conf", "pg_rotate_logfile",
            "pg_switch_wal", "pg_create_restore_point", "pg_backup_start", "pg_backup_stop",
            "pg_start_backup", "pg_stop_backup", "pg_promote",
            "pg_wal_replay_pause", "pg_wal_replay_resume", "pg_log_backend_memory_contexts",
            "pg_log_standby_snapshot",
            "pg_stat_reset", "pg_stat_reset_shared", "pg_stat_reset_single_table_counters",
            "pg_stat_reset_single_function_counters", "pg_stat_reset_slru", "pg_stat_reset_replication_slot",
            "pg_stat_reset_subscription_stats", "pg_stat_reset_backend_stats",
            "pg_stat_statements_reset",
            "pg_restore_relation_stats", "pg_restore_attribute_stats",
            "pg_clear_relation_stats", "pg_clear_attribute_stats",
            "pg_set_relation_stats", "pg_set_attribute_stats",
            "pg_advisory_lock", "pg_advisory_lock_shared", "pg_try_advisory_lock", "pg_advisory_xact_lock",
            "pg_try_advisory_lock_shared", "pg_advisory_xact_lock_shared", "pg_try_advisory_xact_lock",
            "pg_try_advisory_xact_lock_shared", "pg_advisory_unlock", "pg_advisory_unlock_shared",
            "pg_advisory_unlock_all",
            "pg_export_snapshot", "pg_current_xact_id", "txid_current", "pg_notify",
            "pg_create_physical_replication_slot", "pg_create_logical_replication_slot",
            "pg_copy_physical_replication_slot", "pg_copy_logical_replication_slot",
            "pg_drop_replication_slot", "pg_replication_slot_advance", "pg_sync_replication_slots",
            "pg_logical_slot_get_changes", "pg_logical_slot_get_binary_changes",
            "pg_logical_emit_message",
            "pg_replication_origin_create", "pg_replication_origin_drop", "pg_replication_origin_advance",
            "pg_replication_origin_session_setup", "pg_replication_origin_session_reset",
            "pg_replication_origin_xact_setup", "pg_replication_origin_xact_reset",
            "pg_import_system_collations",
            "query_to_xml", "query_to_xmlschema", "query_to_xml_and_xmlschema",
            "table_to_xml", "table_to_xmlschema", "table_to_xml_and_xmlschema",
            "schema_to_xml", "schema_to_xmlschema", "schema_to_xml_and_xmlschema",
            "database_to_xml", "database_to_xmlschema", "database_to_xml_and_xmlschema",
            "cursor_to_xml", "cursor_to_xmlschema",
            "ts_stat", "ts_rewrite",
            "crosstab", "crosstab2", "crosstab3", "crosstab4", "connectby",
            "dblink", "dblink_exec", "dblink_connect", "dblink_connect_u", "dblink_disconnect",
            "dblink_open", "dblink_fetch", "dblink_send_query", "dblink_get_result", "dblink_close",
            "dblink_get_connections", "dblink_cancel_query", "dblink_error_message", "dblink_is_busy",
            "dblink_get_notify",
            "postgres_fdw_disconnect", "postgres_fdw_disconnect_all",
            "pg_read_file", "pg_read_binary_file", "pg_ls_dir", "pg_stat_file",
            "pg_ls_waldir", "pg_ls_tmpdir", "pg_ls_archive_statusdir", "pg_ls_logdir",
            "pg_ls_replslotdir", "pg_ls_logicalsnapdir", "pg_ls_logicalmapdir",
            "pg_file_write", "pg_file_rename", "pg_file_unlink", "pg_file_sync", "pg_logdir_ls",
            "lo_import", "lo_export", "lo_unlink", "lo_create", "lo_creat", "lo_open", "lo_put",
            "lo_from_bytea", "lo_get", "lowrite", "loread", "lo_truncate", "lo_truncate64",
            "pg_truncate_visibility_map", "heap_force_kill", "heap_force_freeze",
            "pg_buffercache_evict", "pg_buffercache_evict_relation", "pg_buffercache_evict_all",
            "pg_prewarm", "autoprewarm_start_worker", "autoprewarm_dump_now",
            "set_config", "current_setting"
    );

    @Override
    public String driverClassName() {
        return "org.postgresql.Driver";
    }

    @Override
    public boolean accepts(String jdbcUrl) {
        return jdbcUrl.startsWith(URL_PREFIX);
    }

    @Override
    public Map<String, String> connectionProperties() {
        return READ_ONLY_PROPERTIES;
    }

    @Override
    public Map<String, String> connectionProperties(Map<String, String> requested) {
        String requestedOptions = requested.get(OPTIONS);
        if (requestedOptions == null || requestedOptions.isBlank()) {
            return READ_ONLY_PROPERTIES;
        }
        return Map.of(
                READ_ONLY, "true",
                OPTIONS, requestedOptions.strip() + " " + READ_ONLY_SESSION
        );
    }

    @Override
    public void beginReadOnlyTransaction(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("SET TRANSACTION READ ONLY");
        }
    }

    @Override
    public Set<String> forbiddenFunctions() {
        return FORBIDDEN_FUNCTIONS;
    }

    @Override
    public @Nullable Object readValue(ResultSet resultSet, int columnIndex, Column column) throws SQLException {
        if (TIMESTAMP_WITH_TIME_ZONE.equals(column.typeName())) {
            return resultSet.getObject(columnIndex, OffsetDateTime.class);
        }
        return resultSet.getObject(columnIndex);
    }

    @Override
    public @Nullable Object normalizeValue(@Nullable Object value, Column column, Connection connection) {
        if (value instanceof PGobject pgObject) {
            return pgObject.getValue();
        }
        if (value instanceof OffsetDateTime offsetDateTime) {
            return offsetDateTime.withOffsetSameInstant(ZoneOffset.UTC);
        }
        return value;
    }

    @Override
    public ErrorKind classify(SQLException exception) {
        return switch (Objects.requireNonNullElse(exception.getSQLState(), "")) {
            case "42P01", "42703" -> ErrorKind.UNKNOWN_IDENTIFIER;
            case "42501" -> ErrorKind.PERMISSION;
            case "57014" -> ErrorKind.TIMEOUT;
            default -> ErrorKind.OTHER;
        };
    }
}
