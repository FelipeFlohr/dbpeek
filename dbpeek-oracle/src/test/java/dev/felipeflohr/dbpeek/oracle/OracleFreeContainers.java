package dev.felipeflohr.dbpeek.oracle;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.testcontainers.containers.JdbcDatabaseContainer;
import org.testcontainers.oracle.OracleContainer;
import org.testcontainers.utility.DockerImageName;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class OracleFreeContainers {

    static JdbcDatabaseContainer<?> latest() {
        return new OracleContainer(DockerImageName.parse("gvenzl/oracle-free").withTag("latest-faststart"));
    }
}
