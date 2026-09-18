package dev.felipeflohr.dbpeek.postgres;

import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.testkit.DatabaseFixture;
import dev.felipeflohr.dbpeek.testkit.DialectContractTest;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
class PostgresDialectContractTest extends DialectContractTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(DockerImageName.parse("postgres").withTag("latest"));

    @Override
    protected Dialect dialect() {
        return PostgresDialect.INSTANCE;
    }

    @Override
    protected DatabaseFixture fixture() {
        return new PostgresFixture(POSTGRES);
    }
}
