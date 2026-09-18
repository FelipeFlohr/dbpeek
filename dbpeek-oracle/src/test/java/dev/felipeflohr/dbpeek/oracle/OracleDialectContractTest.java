package dev.felipeflohr.dbpeek.oracle;

import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.testkit.DatabaseFixture;
import dev.felipeflohr.dbpeek.testkit.DialectContractTest;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.oracle.OracleContainer;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
class OracleDialectContractTest extends DialectContractTest {

    @Container
    static final OracleContainer ORACLE = new OracleContainer(DockerImageName.parse("gvenzl/oracle-free").withTag("latest-faststart"));

    @Override
    protected Dialect dialect() {
        return OracleDialect.INSTANCE;
    }

    @Override
    protected DatabaseFixture fixture() {
        return new OracleFixture(ORACLE);
    }
}
