package dev.felipeflohr.dbpeek.internal.guard;

import java.util.Optional;
import java.util.Set;

record LexicalScan(
        Optional<String> firstKeyword,
        boolean hasStatementSeparator,
        boolean hasCode,
        boolean hasUnterminatedLiteral,
        Set<LexicalAmbiguity> ambiguities,
        String canonicalSql
) {}
