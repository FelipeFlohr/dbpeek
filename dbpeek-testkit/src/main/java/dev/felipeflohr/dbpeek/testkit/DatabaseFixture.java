package dev.felipeflohr.dbpeek.testkit;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface DatabaseFixture {

    String jdbcUrl();

    String username();

    String password();

    Optional<String> slowQuery();

    default Map<String, String> connectionProperties() {
        return Map.of();
    }

    default List<String> setupStatements() {
        return List.of();
    }

    default List<String> teardownStatements() {
        return List.of();
    }

    default List<String> lockProbeStatements() {
        return List.of();
    }

    default Optional<String> largeTextQuery() {
        return Optional.empty();
    }

    default Optional<String> largeBinaryQuery() {
        return Optional.empty();
    }

    default Duration settleAfterSchemaCreation() {
        return Duration.ZERO;
    }
}
