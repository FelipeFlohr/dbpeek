package dev.felipeflohr.dbpeek.oracle;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.testcontainers.containers.JdbcDatabaseContainer;
import org.testcontainers.containers.OracleContainer;
import org.testcontainers.utility.DockerImageName;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class OracleXeContainers {

    static JdbcDatabaseContainer<?> oracle11() {
        return new OracleContainer(DockerImageName.parse("gvenzl/oracle-xe").withTag("11-slim")).usingSid();
    }
}
