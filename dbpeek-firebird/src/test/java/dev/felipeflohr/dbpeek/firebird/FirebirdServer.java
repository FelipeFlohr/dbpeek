package dev.felipeflohr.dbpeek.firebird;

import dev.felipeflohr.dbpeek.testkit.DatabaseFixture;
import org.firebirdsql.testcontainers.FirebirdContainer;
import org.jspecify.annotations.Nullable;
import org.testcontainers.utility.DockerImageName;

import java.util.function.Supplier;

enum FirebirdServer {
    FIREBIRD_25(Firebird25Container::new),
    FIREBIRD_LATEST(() -> new FirebirdContainer<>(DockerImageName.parse(FirebirdContainer.IMAGE).withTag("5.0.4")));

    private final Supplier<FirebirdContainer<?>> containerFactory;
    private @Nullable DatabaseFixture fixture;

    FirebirdServer(Supplier<FirebirdContainer<?>> containerFactory) {
        this.containerFactory = containerFactory;
    }

    synchronized DatabaseFixture fixture() {
        if (fixture == null) {
            FirebirdContainer<?> container = containerFactory.get();
            container.start();
            fixture = new FirebirdFixture(container);
        }
        return fixture;
    }
}
