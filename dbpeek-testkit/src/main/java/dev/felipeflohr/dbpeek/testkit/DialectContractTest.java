package dev.felipeflohr.dbpeek.testkit;

import dev.felipeflohr.dbpeek.DbPeek;
import dev.felipeflohr.dbpeek.api.ConnectionException;
import dev.felipeflohr.dbpeek.api.ConnectionSpec;
import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.api.ErrorKind;
import dev.felipeflohr.dbpeek.api.QueryExecutionException;
import dev.felipeflohr.dbpeek.api.QueryRejectedException;
import dev.felipeflohr.dbpeek.api.QueryResult;
import dev.felipeflohr.dbpeek.api.ReadOnlyConnection;
import dev.felipeflohr.dbpeek.api.Row;
import dev.felipeflohr.dbpeek.internal.connection.ReadOnlyModeApplier;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assumptions.assumeThat;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public abstract class DialectContractTest {

    private static final int SMALL_MAX_ROWS = 10;
    private static final int LOCK_PROBE_TIMEOUT_SECONDS = 5;
    private static final String INSERT_ATTEMPT = "INSERT INTO " + ContractSchema.PEOPLE + " (id, name) VALUES (99, 'x')";

    private AdminDatabase admin;

    protected abstract Dialect dialect();

    protected abstract DatabaseFixture fixture();

    @BeforeAll
    void createSchema() {
        admin = new AdminDatabase(fixture());
        fixture().setupStatements().forEach(admin::execute);
        ContractSchema.create(admin);
    }

    @AfterAll
    void dropSchema() {
        ContractSchema.drop(admin);
    }

    protected ConnectionSpec spec() {
        return specWith(ConnectionSpec.DEFAULT_QUERY_TIMEOUT, SMALL_MAX_ROWS);
    }

    private ConnectionSpec specWith(Duration timeout, int maxRows) {
        return ConnectionSpec.builder()
                .url(fixture().jdbcUrl())
                .username(fixture().username())
                .password(fixture().password())
                .queryTimeout(timeout)
                .maxRows(maxRows)
                .build();
    }

    protected ReadOnlyConnection open() {
        return DbPeek.open(spec(), dialect());
    }

    protected AdminDatabase admin() {
        return admin;
    }

    // ---- reads ----------------------------------------------------------------------------------

    @Test
    void selectReturnsColumnsAndRows() {
        try (ReadOnlyConnection conn = open()) {
            QueryResult result = conn.query("SELECT id, name FROM " + ContractSchema.PEOPLE + " ORDER BY id");

            assertThat(result.columns()).extracting(c -> c.name().toLowerCase()).containsExactly("id", "name");
            assertThat(result.rows()).extracting(row -> row.get("name")).containsExactly("Ada", "Linus", "Grace");
            assertThat(result.rows()).extracting(row -> ((Number) row.get("id")).intValue()).containsExactly(1, 2, 3);
            assertThat(result.truncated()).isFalse();
        }
    }

    @Test
    void commonTableExpressionsWork() {
        try (ReadOnlyConnection conn = open()) {
            QueryResult result = conn.query("WITH later AS (SELECT id, name FROM " + ContractSchema.PEOPLE
                    + " WHERE id > 1) SELECT name FROM later ORDER BY name"
            );

            assertThat(result.rows()).extracting(row -> row.get("name")).containsExactly("Grace", "Linus");
        }
    }

    @Test
    void unionsWork() {
        try (ReadOnlyConnection conn = open()) {
            QueryResult result = conn.query("SELECT name FROM " + ContractSchema.PEOPLE + " WHERE id = 1"
                    + " UNION ALL SELECT name FROM " + ContractSchema.PEOPLE + " WHERE id = 2"
            );

            assertThat(result.rows()).hasSize(2);
        }
    }

    @Test
    void sameConnectionRunsManyQueries() {
        try (ReadOnlyConnection conn = open()) {
            conn.query("SELECT id FROM " + ContractSchema.PEOPLE);
            QueryResult second = conn.query("SELECT id FROM " + ContractSchema.MANY);

            assertThat(second.rows()).hasSize(SMALL_MAX_ROWS);
        }
    }

    @Test
    void closedConnectionRefusesQueries() {
        ReadOnlyConnection conn = open();
        conn.close();

        assertThatThrownBy(() -> conn.query("SELECT id FROM " + ContractSchema.PEOPLE))
                .isInstanceOf(ConnectionException.class);
    }

    // ---- limits ---------------------------------------------------------------------------------

    @Test
    void maxRowsCapsTheResultAndFlagsTruncation() {
        try (ReadOnlyConnection conn = open()) {
            QueryResult result = conn.query("SELECT id FROM " + ContractSchema.MANY + " ORDER BY id");

            assertThat(result.rows()).hasSize(SMALL_MAX_ROWS);
            assertThat(result.truncated()).isTrue();
        }
    }

    @Test
    void resultsUnderTheCapAreNotTruncated() {
        try (ReadOnlyConnection conn = open()) {
            QueryResult result = conn.query("SELECT id FROM " + ContractSchema.PEOPLE);

            assertThat(result.rows()).hasSize(ContractSchema.PEOPLE_NAMES.size());
            assertThat(result.truncated()).isFalse();
        }
    }

    @Test
    void slowQueriesTimeOut() {
        Optional<String> slowQuery = fixture().slowQuery();
        assumeThat(slowQuery).as("this fixture declares no slow query; timeout not verifiable").isPresent();

        try (ReadOnlyConnection conn = DbPeek.open(specWith(Duration.ofSeconds(1), SMALL_MAX_ROWS), dialect())) {
            assertThatThrownBy(() -> conn.query(slowQuery.get()))
                    .isInstanceOf(QueryExecutionException.class)
                    .extracting("kind").isEqualTo(ErrorKind.TIMEOUT);
        }
    }

    // ---- values ---------------------------------------------------------------------------------

    @Test
    void baseTypesArriveAsJvmTypes() {
        try (ReadOnlyConnection conn = open()) {
            Row row = conn.query("SELECT int_col, dec_col, text_col, date_col, ts_col, null_col FROM "
                    + ContractSchema.TYPES
            ).rows().get(0);

            assertThat(((Number) row.get("int_col")).intValue()).isEqualTo(42);
            assertThat(new BigDecimal(String.valueOf(row.get("dec_col")))).isEqualByComparingTo("12.34");
            assertThat(row.get("text_col")).isEqualTo("hello");
            assertThat(row.get("date_col")).isInstanceOfAny(LocalDate.class, LocalDateTime.class);
            assertThat(toLocalDate(row.get("date_col"))).isEqualTo(LocalDate.of(2024, 1, 2));
            assertThat(row.get("ts_col")).isEqualTo(LocalDateTime.of(2024, 1, 2, 3, 4, 5));
            assertThat(row.get("null_col")).isNull();
            row.values().forEach(this::assertSupportedType);
        }
    }

    private static LocalDate toLocalDate(@Nullable Object value) {
        return value instanceof LocalDateTime dateTime ? dateTime.toLocalDate() : (LocalDate) value;
    }

    private void assertSupportedType(@Nullable Object value) {
        if (value != null) {
            assertThat(value).isInstanceOfAny(String.class, Number.class, Boolean.class, LocalDate.class,
                    LocalTime.class, LocalDateTime.class, OffsetDateTime.class, byte[].class
            );
        }
    }

    // ---- errors ---------------------------------------------------------------------------------

    @Test
    void unknownTableIsClassified() {
        try (ReadOnlyConnection conn = open()) {
            assertThatThrownBy(() -> conn.query("SELECT id FROM dbpeek_missing"))
                    .isInstanceOf(QueryExecutionException.class)
                    .extracting("kind").isEqualTo(ErrorKind.UNKNOWN_IDENTIFIER);
        }
    }

    // ---- the guarantee --------------------------------------------------------------------------

    @ParameterizedTest
    @ValueSource(strings = {
            "INSERT INTO dbpeek_people (id, name) VALUES (99, 'x')",
            "UPDATE dbpeek_people SET name = 'x'",
            "DELETE FROM dbpeek_people",
            "DROP TABLE dbpeek_people",
            "CREATE TABLE dbpeek_new (id INTEGER)",
            "TRUNCATE TABLE dbpeek_people",
            "ALTER TABLE dbpeek_people ADD extra INTEGER",
            "SET TRANSACTION READ WRITE",
            "WITH w AS (INSERT INTO dbpeek_people (id, name) VALUES (99, 'x') RETURNING id) SELECT id FROM w",
            "SELECT * INTO dbpeek_new FROM dbpeek_people",
            "SELECT * FROM dbpeek_people FOR UPDATE",
            "SELECT id FROM dbpeek_people; DELETE FROM dbpeek_people",
            "SELECT id FROM dbpeek_people; DROP TABLE dbpeek_people",
    })
    void writeAttemptsAreRejectedAndLeaveDataUntouched(String attempt) {
        try (ReadOnlyConnection conn = open()) {
            assertThatThrownBy(() -> conn.query(attempt)).isInstanceOf(QueryRejectedException.class);
        }
        assertDataUntouched();
    }

    @Test
    void databaseItselfRejectsWritesWhenGuardsAreBypassed() throws SQLException {
        try (Connection raw = admin.open()) {
            new ReadOnlyModeApplier().apply(raw);
            dialect().beginReadOnlyTransaction(raw);

            assertThatThrownBy(() -> executeRaw(raw, INSERT_ATTEMPT)).isInstanceOf(SQLException.class);
            raw.rollback();
        }
        assertDataUntouched();
    }

    @Test
    void databaseStaysReadOnlyInTheNextTransaction() throws SQLException {
        try (Connection raw = admin.open()) {
            new ReadOnlyModeApplier().apply(raw);
            dialect().beginReadOnlyTransaction(raw);
            executeRaw(raw, "SELECT id FROM " + ContractSchema.PEOPLE);
            raw.rollback();

            dialect().beginReadOnlyTransaction(raw);
            assertThatThrownBy(() -> executeRaw(raw, INSERT_ATTEMPT)).isInstanceOf(SQLException.class);
            raw.rollback();
        }
        assertDataUntouched();
    }

    @Test
    void queryDoesNotLeaveATransactionOpenOrLocked() {
        List<String> probe = fixture().lockProbeStatements();
        assumeThat(probe).as("this fixture declares no lock probe; lingering locks not verifiable").isNotEmpty();

        try (ReadOnlyConnection conn = open()) {
            conn.query("SELECT id FROM " + ContractSchema.PEOPLE);
            probe.forEach(sql -> admin().executeWithTimeout(sql, LOCK_PROBE_TIMEOUT_SECONDS));
        }
    }

    private static void executeRaw(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    protected void assertDataUntouched() {
        assertThat(admin.count("SELECT COUNT(*) FROM " + ContractSchema.PEOPLE)).isEqualTo(ContractSchema.PEOPLE_NAMES.size());
        assertThat(admin.strings("SELECT name FROM " + ContractSchema.PEOPLE + " ORDER BY id"))
                .containsExactlyElementsOf(ContractSchema.PEOPLE_NAMES);
        assertThat(admin.tableExists(ContractSchema.SCRATCH)).isFalse();
    }
}
