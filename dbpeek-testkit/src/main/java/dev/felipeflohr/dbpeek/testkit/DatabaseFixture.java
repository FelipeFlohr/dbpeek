package dev.felipeflohr.dbpeek.testkit;

import java.util.List;
import java.util.Optional;

public interface DatabaseFixture {

    String jdbcUrl();

    String username();

    String password();

    /**
     * A query that takes at least five seconds on this vendor, or empty if the vendor has no reliable way
     * to produce one. When empty, the timeout contract test is skipped, never silently passed.
     */
    Optional<String> slowQuery();

    default List<String> setupStatements() {
        return List.of();
    }
}
