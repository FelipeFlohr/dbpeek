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
import org.firebirdsql.testcontainers.FirebirdContainer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers
class FirebirdDialectTest {

    @Container
    static final FirebirdContainer<?> FIREBIRD = new FirebirdContainer<>(DockerImageName.parse(FirebirdContainer.IMAGE).withTag("5.0.3"));

    private static AdminDatabase admin;

    @BeforeAll
    static void createSchema() {
        admin = new AdminDatabase(new FirebirdFixture(FIREBIRD));
        ContractSchema.create(admin);
    }

    @AfterAll
    static void dropSchema() {
        ContractSchema.drop(admin);
    }

    private static ReadOnlyConnection open() {
        FirebirdFixture fixture = new FirebirdFixture(FIREBIRD);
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

    @Test
    void unknownColumnIsClassified() {
        try (ReadOnlyConnection conn = open()) {
            assertThatThrownBy(() -> conn.query("SELECT nope FROM dbpeek_people"))
                    .isInstanceOf(QueryExecutionException.class)
                    .extracting("kind").isEqualTo(ErrorKind.UNKNOWN_IDENTIFIER);
        }
    }
}
