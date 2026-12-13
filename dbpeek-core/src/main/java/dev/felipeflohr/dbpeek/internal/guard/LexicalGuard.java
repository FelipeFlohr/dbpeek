package dev.felipeflohr.dbpeek.internal.guard;

import dev.felipeflohr.dbpeek.api.GuardLayer;
import dev.felipeflohr.dbpeek.api.QueryRejectedException;

import java.util.Set;

public final class LexicalGuard implements QueryGuard {

    private static final Set<String> ALLOWED_FIRST_KEYWORDS = Set.of("SELECT", "WITH", "EXPLAIN", "SHOW", "VALUES");

    private final SqlScanner scanner = new SqlScanner();

    @Override
    public void check(String sql) {
        LexicalScan scan = scanner.scan(sql);
        if (scan.hasUnterminatedLiteral()) {
            throw reject("statement contains an unterminated string or quoted identifier");
        }
        if (scan.hasStatementSeparator()) {
            throw reject("only one statement per query is allowed; found ';' outside literals and comments");
        }
        scan.ambiguities().stream().sorted().findFirst().ifPresent(ambiguity -> {
            throw reject(ambiguity.reason());
        });
        if (!scan.hasCode()) {
            throw reject("statement is empty");
        }
        String keyword = scan.firstKeyword()
                .orElseThrow(() -> reject("statement must start with a keyword; found a literal, number or symbol"));
        if (!ALLOWED_FIRST_KEYWORDS.contains(keyword)) {
            throw reject("statement must start with one of " + ALLOWED_FIRST_KEYWORDS + "; found '" + keyword + "'");
        }
    }

    private static QueryRejectedException reject(String reason) {
        return new QueryRejectedException(GuardLayer.LEXICAL, reason);
    }
}
