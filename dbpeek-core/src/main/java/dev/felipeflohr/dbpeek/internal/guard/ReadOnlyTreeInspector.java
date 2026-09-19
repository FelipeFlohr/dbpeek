package dev.felipeflohr.dbpeek.internal.guard;

import net.sf.jsqlparser.expression.AnalyticExpression;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.Function;
import net.sf.jsqlparser.expression.NextValExpression;
import net.sf.jsqlparser.expression.TimezoneExpression;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.select.ForMode;
import net.sf.jsqlparser.statement.select.ParenthesedSelect;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.select.SetOperationList;
import net.sf.jsqlparser.statement.select.TableFunction;
import net.sf.jsqlparser.statement.select.Values;
import net.sf.jsqlparser.statement.select.WithItem;
import lombok.RequiredArgsConstructor;
import net.sf.jsqlparser.util.TablesNamesFinder;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@RequiredArgsConstructor
final class ReadOnlyTreeInspector extends TablesNamesFinder<Void> {

    private final Set<String> lowerCaseForbiddenFunctions;
    private final Set<String> violations = new LinkedHashSet<>();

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
        String name = unqualified(qualifiedName);
        if (lowerCaseForbiddenFunctions.contains(name)) {
            violations.add("function '" + name + "' is not allowed");
        }
    }

    private static String unqualified(String qualifiedName) {
        String lastSegment = qualifiedName.substring(qualifiedName.lastIndexOf('.') + 1);
        return unquote(lastSegment).toLowerCase(Locale.ROOT);
    }

    private static String unquote(String identifier) {
        if (identifier.length() >= 2) {
            char first = identifier.charAt(0);
            char last = identifier.charAt(identifier.length() - 1);
            if (first == '"' && last == '"') {
                return identifier.substring(1, identifier.length() - 1).replace("\"\"", "\"");
            }
            if ((first == '`' && last == '`') || (first == '[' && last == ']')) {
                return identifier.substring(1, identifier.length() - 1);
            }
        }
        return identifier;
    }
}
