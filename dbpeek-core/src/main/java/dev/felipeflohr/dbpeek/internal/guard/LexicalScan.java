package dev.felipeflohr.dbpeek.internal.guard;

import java.util.Optional;

record LexicalScan(Optional<String> firstKeyword, boolean hasStatementSeparator, boolean hasCode, boolean hasUnterminatedLiteral) {
}
