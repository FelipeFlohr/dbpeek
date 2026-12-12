package dev.felipeflohr.dbpeek.postgres;

import dev.felipeflohr.dbpeek.api.Column;
import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.api.ErrorKind;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.postgresql.util.PGobject;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.ZoneId;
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
            "pg_switch_wal", "pg_create_restore_point", "pg_backup_start", "pg_promote",
            "pg_wal_replay_pause", "pg_log_backend_memory_contexts",
            "pg_stat_reset", "pg_stat_reset_shared", "pg_stat_reset_single_table_counters",
            "pg_stat_statements_reset",
            "pg_advisory_lock", "pg_advisory_lock_shared", "pg_try_advisory_lock", "pg_advisory_xact_lock",
            "pg_try_advisory_lock_shared", "pg_advisory_xact_lock_shared", "pg_try_advisory_xact_lock",
            "pg_try_advisory_xact_lock_shared", "pg_advisory_unlock_all",
            "pg_export_snapshot",
            "pg_create_physical_replication_slot", "pg_create_logical_replication_slot",
            "pg_drop_replication_slot", "pg_replication_slot_advance", "pg_logical_slot_get_changes",
            "pg_logical_emit_message",
            "query_to_xml", "query_to_xmlschema", "query_to_xml_and_xmlschema",
            "table_to_xml", "table_to_xmlschema", "table_to_xml_and_xmlschema",
            "dblink", "dblink_exec", "dblink_connect", "dblink_connect_u", "dblink_open", "dblink_fetch",
            "dblink_send_query", "dblink_get_result", "dblink_close", "dblink_get_connections",
            "dblink_cancel_query", "dblink_error_message",
            "pg_read_file", "pg_read_binary_file", "pg_ls_dir", "pg_stat_file",
            "pg_ls_waldir", "pg_ls_tmpdir", "pg_ls_archive_statusdir", "pg_ls_logdir",
            "lo_import", "lo_export", "lo_unlink", "lo_create", "lo_put", "lo_from_bytea", "lo_get",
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
    public @Nullable Object normalizeValue(@Nullable Object value, Column column, Connection connection) {
        if (value instanceof PGobject pgObject) {
            return pgObject.getValue();
        }
        if (value instanceof LocalDateTime localDateTime && TIMESTAMP_WITH_TIME_ZONE.equals(column.typeName())) {
            return localDateTime.atZone(ZoneId.systemDefault()).toOffsetDateTime().withOffsetSameInstant(ZoneOffset.UTC);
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
