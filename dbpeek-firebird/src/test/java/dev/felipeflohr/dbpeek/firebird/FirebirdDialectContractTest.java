package dev.felipeflohr.dbpeek.firebird;

import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.testkit.DatabaseFixture;
import dev.felipeflohr.dbpeek.testkit.DialectContractTest;
import org.firebirdsql.testcontainers.FirebirdContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
class FirebirdDialectContractTest extends DialectContractTest {

    @Container
    static final FirebirdContainer<?> FIREBIRD = new FirebirdContainer<>(DockerImageName.parse(FirebirdContainer.IMAGE).withTag("5.0.3"));

    @Override
    protected Dialect dialect() {
        return FirebirdDialect.INSTANCE;
    }

    @Override
    protected DatabaseFixture fixture() {
        return new FirebirdFixture(FIREBIRD);
    }
}
