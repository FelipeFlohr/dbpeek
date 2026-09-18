package dev.felipeflohr.dbpeek.internal.guard;

import dev.felipeflohr.dbpeek.api.GuardLayer;
import dev.felipeflohr.dbpeek.api.QueryRejectedException;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.ExplainStatement;
import net.sf.jsqlparser.statement.ShowColumnsStatement;
import net.sf.jsqlparser.statement.ShowStatement;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.show.ShowIndexStatement;
import net.sf.jsqlparser.statement.show.ShowTablesStatement;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

public final class SyntaxGuard implements QueryGuard {

    private final Set<String> forbiddenFunctions;

    public SyntaxGuard(Set<String> forbiddenFunctions) {
        this.forbiddenFunctions = forbiddenFunctions.stream()
                .map(name -> name.toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public void check(String sql) {
        Statement statement = parse(sql);
        if (!isReadStatement(statement)) {
            throw reject("statement type " + describe(statement) + " is not allowed");
        }
        if (!supportsTreeInspection(statement)) {
            return;
        }
        List<String> violations = new ReadOnlyTreeInspector(forbiddenFunctions).inspect(statement);
        if (!violations.isEmpty()) {
            throw reject(String.join("; ", violations));
        }
    }

    private static boolean supportsTreeInspection(Statement statement) {
        return !(statement instanceof ShowTablesStatement)
                && !(statement instanceof ShowColumnsStatement)
                && !(statement instanceof ShowIndexStatement);
    }

    private static Statement parse(String sql) {
        try {
            return CCJSqlParserUtil.parse(sql);
        } catch (JSQLParserException e) {
            throw reject("could not parse statement: " + firstLine(e));
        }
    }

    private static boolean isReadStatement(Statement statement) {
        if (statement instanceof ExplainStatement explain) {
            return explain.getStatement() instanceof Select;
        }
        return statement instanceof Select
                || statement instanceof ShowStatement
                || statement instanceof ShowTablesStatement
                || statement instanceof ShowColumnsStatement
                || statement instanceof ShowIndexStatement;
    }

    private static String describe(Statement statement) {
        if (statement instanceof ExplainStatement explain) {
            return "EXPLAIN of " + explain.getStatement().getClass().getSimpleName();
        }
        return statement.getClass().getSimpleName();
    }

    private static String firstLine(Exception e) {
        String message = String.valueOf(e.getMessage());
        int newline = message.indexOf('\n');
        return newline < 0 ? message : message.substring(0, newline);
    }

    private static QueryRejectedException reject(String reason) {
        return new QueryRejectedException(GuardLayer.SYNTAX, reason);
    }
}
