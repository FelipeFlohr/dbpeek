package dev.felipeflohr.dbpeek.postgres;

import dev.felipeflohr.dbpeek.testkit.DatabaseFixture;
import org.jspecify.annotations.Nullable;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

enum PostgresServer {
    POSTGRES_15("15"),
    POSTGRES_LATEST("latest");

    private final DockerImageName image;
    private @Nullable DatabaseFixture fixture;

    PostgresServer(String tag) {
        this.image = DockerImageName.parse("postgres").withTag(tag);
    }

    synchronized DatabaseFixture fixture() {
        if (fixture == null) {
            PostgreSQLContainer container = new PostgreSQLContainer(image);
            container.start();
            fixture = new PostgresFixture(container);
        }
        return fixture;
    }
}
