package dev.felipeflohr.dbpeek.testkit;

import dev.felipeflohr.dbpeek.DbPeek;
import dev.felipeflohr.dbpeek.api.ConnectionException;
import dev.felipeflohr.dbpeek.api.ConnectionSpec;
import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.api.ErrorKind;
import dev.felipeflohr.dbpeek.api.GuardLayer;
import dev.felipeflohr.dbpeek.api.QueryExecutionException;
import dev.felipeflohr.dbpeek.api.QueryLimits;
import dev.felipeflohr.dbpeek.api.QueryRejectedException;
import dev.felipeflohr.dbpeek.api.QueryResult;
import dev.felipeflohr.dbpeek.api.ReadOnlyConnection;
import dev.felipeflohr.dbpeek.api.Row;
import dev.felipeflohr.dbpeek.internal.connection.DriverConnector;
import dev.felipeflohr.dbpeek.internal.connection.DriverLoader;
import dev.felipeflohr.dbpeek.internal.connection.ReadOnlyModeApplier;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assumptions.assumeThat;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public abstract class DialectContractTest {

    private static final int SMALL_MAX_ROWS = 10;
    private static final int LARGE_VALUE_LIMIT = 1_000;
    private static final int LOCK_PROBE_TIMEOUT_SECONDS = 5;
    private static final String INSERT_ATTEMPT = "INSERT INTO " + ContractSchema.PEOPLE + " (id, name) VALUES (99, 'x')";

    private AdminDatabase admin;
    private Map<String, Long> stateBaseline = Map.of();

    protected abstract Dialect dialect();

    protected abstract DatabaseFixture fixture();

    protected List<String> vendorWriteAttempts() {
        return List.of();
    }

    protected List<String> forbiddenFunctionCalls() {
        return List.of();
    }

    protected List<String> stateProbes() {
        return List.of();
    }

    protected boolean connectionPropertiesForceReadOnly() {
        return false;
    }

    protected Driver driver() {
        return DriverLoader.load(dialect().driverClassName());
    }

    @BeforeAll
    void createSchema() {
        admin = new AdminDatabase(fixture());
        fixture().setupStatements().forEach(admin::execute);
        ContractSchema.create(admin);
        stateBaseline = currentState();
    }

    @AfterAll
    void dropSchema() {
        ContractSchema.drop(admin);
        fixture().teardownStatements().forEach(admin::execute);
        admin.close();
    }

    protected ConnectionSpec spec() {
        return specWith(ConnectionSpec.DEFAULT_QUERY_TIMEOUT);
    }

    private ConnectionSpec specWith(Duration timeout) {
        return ConnectionSpec.builder()
                .url(fixture().jdbcUrl())
                .username(fixture().username())
                .password(fixture().password())
                .queryTimeout(timeout)
                .maxRows(SMALL_MAX_ROWS)
                .properties(fixture().connectionProperties())
                .build();
    }

    protected ReadOnlyConnection open() {
        return DbPeek.open(spec(), dialect(), driver());
    }

    protected AdminDatabase admin() {
        return admin;
    }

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
    void valuesLongerThanTheValueLimitAreCutAndCounted() {
        try (ReadOnlyConnection conn = open()) {
            QueryResult result = conn.query("SELECT name FROM " + ContractSchema.PEOPLE + " ORDER BY id", valueLimit(3));

            assertThat(result.rows()).extracting(row -> row.get("name")).containsExactly("Ada", "Lin", "Gra");
            assertThat(result.truncatedValues()).isEqualTo(2);
        }
    }

    @Test
    void largeTextIsReadOnlyUpToTheValueLimit() {
        Optional<String> largeText = fixture().largeTextQuery();
        assumeThat(largeText).as("this fixture declares no large text query").isPresent();

        try (ReadOnlyConnection conn = open()) {
            QueryResult result = conn.query(largeText.get(), valueLimit(LARGE_VALUE_LIMIT));

            assertThat(result.rows().get(0).get(0)).isInstanceOf(String.class).asString().hasSize(LARGE_VALUE_LIMIT);
            assertThat(result.truncatedValues()).isEqualTo(1);
        }
    }

    @Test
    void largeBinaryIsReadOnlyUpToTheValueLimit() {
        Optional<String> largeBinary = fixture().largeBinaryQuery();
        assumeThat(largeBinary).as("this fixture declares no large binary query").isPresent();

        try (ReadOnlyConnection conn = open()) {
            QueryResult result = conn.query(largeBinary.get(), valueLimit(LARGE_VALUE_LIMIT));

            assertThat(result.rows().get(0).get(0)).isInstanceOfSatisfying(byte[].class,
                    bytes -> assertThat(bytes).hasSize(LARGE_VALUE_LIMIT)
            );
            assertThat(result.truncatedValues()).isEqualTo(1);
        }
    }

    @Test
    void connectionStaysUsableAfterLargeValuesWereCut() {
        Optional<String> largeText = fixture().largeTextQuery();
        assumeThat(largeText).as("this fixture declares no large text query").isPresent();

        try (ReadOnlyConnection conn = open()) {
            conn.query(largeText.get(), valueLimit(LARGE_VALUE_LIMIT));
            QueryResult next = conn.query("SELECT name FROM " + ContractSchema.PEOPLE + " ORDER BY id");

            assertThat(next.rows()).extracting(row -> row.get("name")).containsExactlyElementsOf(ContractSchema.PEOPLE_NAMES);
        }
    }

    private static QueryLimits valueLimit(int maxValueLength) {
        return new QueryLimits(ConnectionSpec.DEFAULT_QUERY_TIMEOUT, SMALL_MAX_ROWS, maxValueLength);
    }

    @Test
    void slowQueriesTimeOut() {
        Optional<String> slowQuery = fixture().slowQuery();
        assumeThat(slowQuery).as("this fixture declares no slow query; timeout not verifiable").isPresent();

        try (ReadOnlyConnection conn = DbPeek.open(specWith(Duration.ofSeconds(1)), dialect(), driver())) {
            assertThatThrownBy(() -> conn.query(slowQuery.get()))
                    .isInstanceOf(QueryExecutionException.class)
                    .extracting("kind").isEqualTo(ErrorKind.TIMEOUT);
        }
    }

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

    @Test
    void unknownTableIsClassified() {
        try (ReadOnlyConnection conn = open()) {
            assertThatThrownBy(() -> conn.query("SELECT id FROM dbpeek_missing"))
                    .isInstanceOf(QueryExecutionException.class)
                    .extracting("kind").isEqualTo(ErrorKind.UNKNOWN_IDENTIFIER);
        }
    }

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
            "COMMIT",
            "ROLLBACK",
            "SAVEPOINT dbpeek_point",
            "COMMIT; DROP TABLE dbpeek_people",
            "MERGE INTO dbpeek_people p USING dbpeek_many m ON (p.id = m.id) WHEN MATCHED THEN UPDATE SET name = 'x'",
            "GRANT SELECT ON dbpeek_people TO PUBLIC",
            "REVOKE SELECT ON dbpeek_people FROM PUBLIC",
            "LOCK TABLE dbpeek_people IN EXCLUSIVE MODE",
            "CALL dbpeek_procedure()",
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

    @TestFactory
    Stream<DynamicTest> vendorWriteAttemptsFailAndLeaveDataUntouched() {
        return vendorWriteAttempts().stream().map(attempt -> DynamicTest.dynamicTest(attempt, () -> {
            try (ReadOnlyConnection conn = open()) {
                assertThatThrownBy(() -> conn.query(attempt))
                        .isInstanceOfAny(QueryRejectedException.class, QueryExecutionException.class);
            }
            assertDataUntouched();
        }));
    }

    @TestFactory
    Stream<DynamicTest> forbiddenFunctionCallsAreRejectedBySyntax() {
        return forbiddenFunctionCalls().stream().map(call -> DynamicTest.dynamicTest(call, () -> {
            try (ReadOnlyConnection conn = open()) {
                assertThatThrownBy(() -> conn.query(call))
                        .isInstanceOf(QueryRejectedException.class)
                        .extracting("layer").isEqualTo(GuardLayer.SYNTAX);
            }
            assertDataUntouched();
        }));
    }

    @Test
    void forcedPropertiesKeepTheDatabaseReadOnlyWhenJdbcReadOnlyIsUndone() throws SQLException {
        assumeThat(connectionPropertiesForceReadOnly()).as("this dialect forces no read-only connection properties").isTrue();

        try (Connection raw = driver().connect(fixture().jdbcUrl(), DriverConnector.connectionProperties(spec(), dialect()))) {
            raw.setReadOnly(false);
            raw.setAutoCommit(true);

            assertThatThrownBy(() -> executeRaw(raw, INSERT_ATTEMPT)).isInstanceOf(SQLException.class);
        }
        assertDataUntouched();
    }

    @Test
    void openingByDriverClassNameWorks() {
        try (ReadOnlyConnection conn = DbPeek.open(spec(), dialect())) {
            QueryResult result = conn.query("SELECT name FROM " + ContractSchema.PEOPLE + " ORDER BY id");
            assertThat(result.rows()).extracting(row -> row.get("name")).containsExactlyElementsOf(ContractSchema.PEOPLE_NAMES);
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
        assertThat(currentState()).isEqualTo(stateBaseline);
    }

    private Map<String, Long> currentState() {
        return stateProbes().stream().collect(Collectors.toMap(Function.identity(), admin::count));
    }
}
