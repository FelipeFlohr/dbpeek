package dev.felipeflohr.dbpeek.oracle;

import dev.felipeflohr.dbpeek.api.Column;
import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.api.ErrorKind;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import oracle.sql.INTERVALDS;
import oracle.sql.INTERVALYM;
import oracle.sql.TIMESTAMP;
import oracle.sql.TIMESTAMPLTZ;
import oracle.sql.TIMESTAMPTZ;
import org.jspecify.annotations.Nullable;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.Set;

/**
 * Oracle dialect. Oracle's driver ignores {@code Connection.setReadOnly}, so this dialect issues
 * {@code SET TRANSACTION READ ONLY} at the start of every transaction, forbids the system package
 * functions that reach the network, the filesystem, another session or the dynamic-SQL engine from
 * inside a plain {@code SELECT}, and converts the {@code oracle.sql} temporal and interval types
 * the driver returns from {@code getObject}.
 *
 * <p>The denylist cannot close every hole: a user-defined PL/SQL function declared with
 * {@code PRAGMA AUTONOMOUS_TRANSACTION} commits its own writes even inside a read-only
 * transaction, and no list of names can recognise an arbitrary user-defined function.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class OracleDialect implements Dialect {

    /** The single instance; the dialect has no state. */
    public static final OracleDialect INSTANCE = new OracleDialect();

    private static final String URL_PREFIX = "jdbc:oracle:";

    private static final Map<String, String> IN_BAND_BREAKS = Map.of("oracle.net.disableOob", "true");

    private static final Set<String> FORBIDDEN_FUNCTIONS = Set.of(
            "utl_http.request", "utl_http.request_pieces", "utl_http.begin_request", "utl_http.get_response",
            "utl_inaddr.get_host_address", "utl_inaddr.get_host_name",
            "utl_tcp.open_connection", "utl_tcp.write_line", "utl_tcp.write_text", "utl_tcp.write_raw",
            "utl_tcp.read_line", "utl_tcp.read_text", "utl_tcp.read_raw",
            "utl_tcp.get_line", "utl_tcp.get_text", "utl_tcp.get_raw",
            "utl_smtp.open_connection", "utl_smtp.mail", "utl_smtp.rcpt", "utl_smtp.data",
            "utl_smtp.open_data", "utl_smtp.close_data", "utl_smtp.command", "utl_smtp.command_replies",
            "utl_file.fopen", "utl_file.fopen_nchar",
            "httpuritype", "xdburitype", "dburitype", "urifactory.geturi",
            "httpuritype.createuri", "xdburitype.createuri", "dburitype.createuri",
            "dbms_xmlgen.getxml", "dbms_xmlgen.getxmltype", "dbms_xmlgen.newcontext",
            "dbms_xmlquery.getxml", "dbms_xmlquery.newcontext",
            "dbms_xmlstore.newcontext", "dbms_xmlstore.insertxml", "dbms_xmlstore.updatexml",
            "dbms_xmlstore.deletexml",
            "dbms_sql.open_cursor", "dbms_sql.execute", "dbms_sql.execute_and_fetch", "dbms_sql.fetch_rows",
            "dbms_lock.request", "dbms_lock.convert", "dbms_lock.release",
            "dbms_pipe.create_pipe", "dbms_pipe.remove_pipe",
            "dbms_pipe.send_message", "dbms_pipe.receive_message",
            "dbms_aq.enqueue_array", "dbms_aq.dequeue_array",
            "dbms_ldap.init", "dbms_ldap.simple_bind_s", "dbms_ldap.bind_s",
            "dbms_ldap.search_s", "dbms_ldap.search_st",
            "dbms_java.runjava", "dbms_java.runjava_in_current_session", "dbms_java_test.funcall",
            "dbms_export_extension.get_domain_index_tables",
            "dbms_export_extension.get_v2_domain_index_tables",
            "dbms_export_extension.get_domain_index_metadata",
            "dbms_xslprocessor.read2clob",
            "drithsx.sn"
    );

    private static final int TABLE_DOES_NOT_EXIST = 942;
    private static final int INVALID_IDENTIFIER = 904;
    private static final int INSUFFICIENT_PRIVILEGES = 1031;
    private static final int USER_REQUESTED_CANCEL = 1013;

    @Override
    public String driverClassName() {
        return "oracle.jdbc.OracleDriver";
    }

    @Override
    public boolean accepts(String jdbcUrl) {
        return jdbcUrl.startsWith(URL_PREFIX);
    }

    @Override
    public void beginReadOnlyTransaction(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("SET TRANSACTION READ ONLY");
        }
    }

    @Override
    public Map<String, String> connectionProperties() {
        return IN_BAND_BREAKS;
    }

    @Override
    public Set<String> forbiddenFunctions() {
        return FORBIDDEN_FUNCTIONS;
    }

    @Override
    public @Nullable Object normalizeValue(@Nullable Object value, Column column, Connection connection)
            throws SQLException {
        if (value instanceof TIMESTAMPTZ timestampTz) {
            return timestampTz.offsetDateTimeValue();
        }
        if (value instanceof TIMESTAMPLTZ timestampLtz) {
            return timestampLtz.toLocalDateTime(connection);
        }
        if (value instanceof TIMESTAMP timestamp) {
            return timestamp.toLocalDateTime();
        }
        if (value instanceof INTERVALYM intervalYm) {
            return intervalYm.stringValue();
        }
        if (value instanceof INTERVALDS intervalDs) {
            return intervalDs.stringValue();
        }
        return value;
    }

    @Override
    public ErrorKind classify(SQLException exception) {
        return switch (exception.getErrorCode()) {
            case TABLE_DOES_NOT_EXIST, INVALID_IDENTIFIER -> ErrorKind.UNKNOWN_IDENTIFIER;
            case INSUFFICIENT_PRIVILEGES -> ErrorKind.PERMISSION;
            case USER_REQUESTED_CANCEL -> ErrorKind.TIMEOUT;
            default -> ErrorKind.OTHER;
        };
    }
}
