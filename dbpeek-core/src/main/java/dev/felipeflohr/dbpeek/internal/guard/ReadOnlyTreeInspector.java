package dev.felipeflohr.dbpeek.internal.guard;

import net.sf.jsqlparser.expression.AnalyticExpression;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.Function;
import net.sf.jsqlparser.expression.NextValExpression;
import net.sf.jsqlparser.expression.TimezoneExpression;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.select.ForMode;
import net.sf.jsqlparser.statement.select.ParenthesedSelect;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.select.SetOperationList;
import net.sf.jsqlparser.statement.select.TableFunction;
import net.sf.jsqlparser.statement.select.Values;
import net.sf.jsqlparser.statement.select.WithItem;
import net.sf.jsqlparser.util.TablesNamesFinder;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

final class ReadOnlyTreeInspector extends TablesNamesFinder<Void> {

    private static final String SEQUENCE_NEXT_VALUE = "nextval";
    private static final String DATABASE_LINK_MARKER = "@";

    private final List<List<String>> forbiddenSegments;
    private final Set<String> violations = new LinkedHashSet<>();

    ReadOnlyTreeInspector(Set<String> lowerCaseForbiddenFunctions) {
        this.forbiddenSegments = lowerCaseForbiddenFunctions.stream()
                .map(ReadOnlyTreeInspector::split)
                .toList();
    }

    List<String> inspect(Statement statement) {
        getTables(statement);
        return List.copyOf(violations);
    }

    @Override
    public <S> Void visit(PlainSelect select, S context) {
        checkLockingClause(select);
        if (select.getIntoTables() != null && !select.getIntoTables().isEmpty()) {
            violations.add("SELECT ... INTO is not allowed");
        }
        if (select.getMySqlSelectIntoClause() != null) {
            violations.add("SELECT ... INTO OUTFILE/DUMPFILE is not allowed");
        }
        return super.visit(select, context);
    }

    @Override
    public <S> Void visit(SetOperationList list, S context) {
        checkLockingClause(list);
        return super.visit(list, context);
    }

    @Override
    public <S> Void visit(ParenthesedSelect select, S context) {
        checkLockingClause(select);
        return super.visit(select, context);
    }

    @Override
    public <S> Void visit(Values values, S context) {
        checkLockingClause(values);
        return super.visit(values, context);
    }

    @Override
    public <S> Void visit(WithItem<?> item, S context) {
        if (!(item.getParenthesedStatement() instanceof ParenthesedSelect)) {
            violations.add("CTE body must be a SELECT; data-modifying CTEs are not allowed");
        }
        return super.visit(item, context);
    }

    @Override
    public <S> Void visit(Function function, S context) {
        checkFunction(function.getName());
        visitExpressions(function.getNamedParameters(), context);
        visitOrderBy(function.getOrderByElements(), context);
        visitKeywordArguments(function.getKeywordArguments(), context);
        return super.visit(function, context);
    }

    @Override
    public <S> Void visit(TableFunction tableFunction, S context) {
        checkFunction(tableFunction.getFunction().getName());
        return super.visit(tableFunction, context);
    }

    @Override
    public <S> Void visit(AnalyticExpression analytic, S context) {
        visitExpressions(analytic.getPartitionExpressionList(), context);
        visitKeywordArguments(analytic.getKeywordArguments(), context);
        return super.visit(analytic, context);
    }

    @Override
    public <S> Void visit(TimezoneExpression timezoneExpression, S context) {
        for (Expression expression : timezoneExpression.getTimezoneExpressions()) {
            expression.accept(this, context);
        }
        return super.visit(timezoneExpression, context);
    }

    @Override
    public <S> Void visit(NextValExpression nextValExpression, S context) {
        violations.add("NEXT VALUE FOR is not allowed");
        return null;
    }

    @Override
    public <S> Void visit(Column column, S context) {
        if (column.getTable() != null && callsSequenceNextValue(column.getFullyQualifiedName())) {
            violations.add("sequence pseudo-column NEXTVAL is not allowed");
        }
        return super.visit(column, context);
    }

    private <S> void visitKeywordArguments(@Nullable List<Function.KeywordArgument> arguments, S context) {
        if (arguments == null) {
            return;
        }
        for (Function.KeywordArgument argument : arguments) {
            argument.getExpression().accept(this, context);
        }
    }

    private void checkLockingClause(Select select) {
        ForMode mode = select.getForMode();
        if (mode != null && mode != ForMode.READ_ONLY && mode != ForMode.FETCH_ONLY) {
            violations.add("FOR " + mode + " is not allowed");
        }
    }

    private void checkFunction(@Nullable String qualifiedName) {
        if (qualifiedName == null) {
            return;
        }
        List<String> called = normalizedSegments(qualifiedName);
        for (List<String> forbidden : forbiddenSegments) {
            if (endsWith(called, forbidden)) {
                violations.add("function '" + String.join(".", called) + "' is not allowed");
                return;
            }
        }
    }

    private static boolean endsWith(List<String> called, List<String> forbidden) {
        int offset = called.size() - forbidden.size();
        if (offset < 0) {
            return false;
        }
        for (int index = 0; index < forbidden.size(); index++) {
            if (!called.get(offset + index).equals(forbidden.get(index))) {
                return false;
            }
        }
        return true;
    }

    private static boolean callsSequenceNextValue(String qualifiedName) {
        List<String> segments = normalizedSegments(qualifiedName);
        return segments.subList(1, segments.size()).stream()
                .anyMatch(segment -> segment.equals(SEQUENCE_NEXT_VALUE) || segment.startsWith(SEQUENCE_NEXT_VALUE + DATABASE_LINK_MARKER));
    }

    private static List<String> normalizedSegments(String qualifiedName) {
        List<String> normalized = new ArrayList<>();
        for (String segment : split(qualifiedName)) {
            normalized.add(decodeUnicodeEscapes(unquote(segment)).toLowerCase(Locale.ROOT));
        }
        return normalized;
    }

    private static List<String> split(String qualifiedName) {
        List<String> segments = new ArrayList<>();
        StringBuilder segment = new StringBuilder();
        char closingDelimiter = 0;
        for (int index = 0; index < qualifiedName.length(); index++) {
            char character = qualifiedName.charAt(index);
            if (closingDelimiter != 0) {
                if (character == closingDelimiter) {
                    closingDelimiter = 0;
                }
            } else if (closingDelimiterOf(character) != 0) {
                closingDelimiter = closingDelimiterOf(character);
            } else if (character == '.') {
                segments.add(segment.toString());
                segment.setLength(0);
                continue;
            }
            segment.append(character);
        }
        segments.add(segment.toString());
        return segments;
    }

    private static String unquote(String identifier) {
        if (identifier.length() < 2) {
            return identifier;
        }
        char first = identifier.charAt(0);
        if (closingDelimiterOf(first) != identifier.charAt(identifier.length() - 1)) {
            return identifier;
        }
        String inner = identifier.substring(1, identifier.length() - 1);
        return first == '"' ? inner.replace("\"\"", "\"") : inner;
    }

    private static char closingDelimiterOf(char opening) {
        if (opening == '"' || opening == '`') {
            return opening;
        }
        return opening == '[' ? ']' : 0;
    }

    private static String decodeUnicodeEscapes(String identifier) {
        StringBuilder decoded = new StringBuilder(identifier.length());
        int index = 0;
        while (index < identifier.length()) {
            if (identifier.startsWith("\\\\", index)) {
                decoded.append('\\');
                index += 2;
            } else if (identifier.startsWith("\\+", index) && isHex(identifier, index + 2, 6)) {
                decoded.appendCodePoint(Integer.parseInt(identifier.substring(index + 2, index + 8), 16));
                index += 8;
            } else if (identifier.charAt(index) == '\\' && isHex(identifier, index + 1, 4)) {
                decoded.appendCodePoint(Integer.parseInt(identifier.substring(index + 1, index + 5), 16));
                index += 5;
            } else {
                decoded.append(identifier.charAt(index));
                index++;
            }
        }
        return decoded.toString();
    }

    private static boolean isHex(String text, int start, int length) {
        if (start + length > text.length()) {
            return false;
        }
        for (int index = start; index < start + length; index++) {
            if (Character.digit(text.charAt(index), 16) < 0) {
                return false;
            }
        }
        return true;
    }
}
