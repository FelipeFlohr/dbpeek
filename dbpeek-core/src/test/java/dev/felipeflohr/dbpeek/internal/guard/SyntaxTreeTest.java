package dev.felipeflohr.dbpeek.internal.guard;

import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.Function;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class SyntaxTreeTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "SELECT 1 WHERE 'a' LIKE 'a' ESCAPE probe(1)",
            "SELECT 1 WHERE 'a' SIMILAR TO 'a' ESCAPE probe(1)",
            "SELECT '{}'::jsonb -> probe(1)::text",
            "SELECT '{}'::json ->> probe(1)::text",
            "SELECT '{}'::jsonb #> ARRAY[probe(1)::text]",
            "SELECT * FROM XMLTABLE('/a' PASSING probe(1) COLUMNS a text)",
            "SELECT MAX(x) KEEP (DENSE_RANK FIRST ORDER BY probe(1)) FROM t",
            "SELECT TOP (probe(1)) * FROM t",
            "SELECT * FROM ROWS FROM (probe(1))",
            "SELECT a[probe(1)] FROM t",
            "SELECT {fn probe(1)}",
    })
    void reachesFunctionsInPositionsTheVisitorUsedToSkip(String sql) throws Exception {
        Statement statement = CCJSqlParserUtil.parse(sql);

        SyntaxTree tree = SyntaxTree.of(statement);

        assertThat(tree.uninspectable()).isEmpty();
        assertThat(tree.nodes())
                .filteredOn(Function.class::isInstance)
                .map(node -> ((Function) node).getName())
                .contains("probe");
    }

    @Test
    void reportsEveryObjectItDoesNotKnowHowToInspect() {
        SyntaxTree tree = SyntaxTree.of(List.of(new StringBuilder("plain"), new Object(), Optional.of(new Thread())));

        assertThat(tree.uninspectable()).containsExactly("java.lang.Object", "java.lang.Thread");
    }

    @Test
    void walksContainersAndStopsOnCycles() throws Exception {
        Expression expression = CCJSqlParserUtil.parseExpression("probe(1)");
        List<Object> cyclic = new ArrayList<>();
        cyclic.add(cyclic);
        cyclic.add(Map.of("key", new Object[] {expression}));

        SyntaxTree tree = SyntaxTree.of(cyclic);

        assertThat(tree.nodes()).contains(expression);
        assertThat(tree.uninspectable()).isEmpty();
    }
}
