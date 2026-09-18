package dev.felipeflohr.dbpeek.testkit;

import java.time.Duration;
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

    /**
     * Statements that add a throwaway column to the people table and drop it again. They must take the
     * strongest table lock this vendor has, so that they block while any transaction still holds the
     * table. Column DDL is not portable, so each vendor spells its own; empty when the vendor has no
     * verified spelling here, in which case the lingering-lock contract test is skipped, never silently
     * passed.
     */
    default List<String> lockProbeStatements() {
        return List.of();
    }

    /**
     * How long to wait after the contract schema is created before querying it. Oracle needs a few
     * seconds: a read-only transaction opened right after DDL fails with ORA-01466 because the
     * SCN-to-time mapping is coarse. Zero for vendors without that quirk.
     */
    default Duration settleAfterSchemaCreation() {
        return Duration.ZERO;
    }
}
