package dev.felipeflohr.dbpeek.internal.guard;

import net.sf.jsqlparser.expression.AnalyticExpression;
import net.sf.jsqlparser.expression.Function;
import net.sf.jsqlparser.expression.NextValExpression;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.select.ForMode;
import net.sf.jsqlparser.statement.select.ParenthesedSelect;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.select.WithItem;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class ReadOnlyTreeInspector {

    private static final String SEQUENCE_NEXT_VALUE = "nextval";
    private static final String DATABASE_LINK_MARKER = "@";

    private final List<List<String>> forbiddenSegments;
    private final Set<String> violations = new LinkedHashSet<>();

    ReadOnlyTreeInspector(Set<String> lowerCaseForbiddenFunctions) {
        this.forbiddenSegments = lowerCaseForbiddenFunctions.stream()
                .map(QualifiedNames::split)
                .toList();
    }

    List<String> inspect(Statement statement) {
        SyntaxTree tree = SyntaxTree.of(statement);
        for (String type : tree.uninspectable()) {
            violations.add("syntax element '" + type + "' cannot be inspected and is not allowed");
        }
        for (Object node : tree.nodes()) {
            inspectNode(node);
        }
        return List.copyOf(violations);
    }

    private void inspectNode(Object node) {
        if (node instanceof Select select) {
            checkLockingClause(select);
        }
        if (node instanceof PlainSelect select) {
            checkInto(select);
        }
        if (node instanceof WithItem<?> item && !(item.getParenthesedStatement() instanceof ParenthesedSelect)) {
            violations.add("CTE body must be a SELECT; data-modifying CTEs are not allowed");
        }
        if (node instanceof Function function) {
            checkFunction(function.getName(), false);
        }
        if (node instanceof AnalyticExpression analytic) {
            checkFunction(analytic.getName(), false);
        }
        if (node instanceof NextValExpression) {
            violations.add("NEXT VALUE FOR is not allowed");
        }
        if (node instanceof Column column && column.getTable() != null) {
            checkQualifiedColumn(column.getFullyQualifiedName());
        }
    }

    private void checkInto(PlainSelect select) {
        if (select.getIntoTables() != null && !select.getIntoTables().isEmpty()) {
            violations.add("SELECT ... INTO is not allowed");
        }
        if (select.getMySqlSelectIntoClause() != null) {
            violations.add("SELECT ... INTO OUTFILE/DUMPFILE is not allowed");
        }
    }

    private void checkLockingClause(Select select) {
        ForMode mode = select.getForMode();
        if (mode != null && mode != ForMode.READ_ONLY && mode != ForMode.FETCH_ONLY) {
            violations.add("FOR " + mode + " is not allowed");
        }
    }

    private void checkQualifiedColumn(String qualifiedName) {
        if (callsSequenceNextValue(qualifiedName)) {
            violations.add("sequence pseudo-column NEXTVAL is not allowed");
        }
        checkFunction(qualifiedName, true);
    }

    private void checkFunction(@Nullable String qualifiedName, boolean onlyPackageMembers) {
        if (qualifiedName == null) {
            return;
        }
        List<String> called = QualifiedNames.normalizedSegments(qualifiedName);
        for (List<String> forbidden : forbiddenSegments) {
            if ((!onlyPackageMembers || forbidden.size() > 1) && QualifiedNames.endsWith(called, forbidden)) {
                violations.add("function '" + String.join(".", called) + "' is not allowed");
                return;
            }
        }
    }

    private static boolean callsSequenceNextValue(String qualifiedName) {
        List<String> segments = QualifiedNames.normalizedSegments(qualifiedName);
        return segments.subList(1, segments.size()).stream()
                .anyMatch(segment -> segment.equals(SEQUENCE_NEXT_VALUE) || segment.startsWith(SEQUENCE_NEXT_VALUE + DATABASE_LINK_MARKER));
    }
}
