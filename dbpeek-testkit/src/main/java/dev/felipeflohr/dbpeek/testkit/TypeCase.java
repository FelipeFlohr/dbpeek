package dev.felipeflohr.dbpeek.testkit;

public record TypeCase(
        String description,
        String sql,
        Object expected
) {}
