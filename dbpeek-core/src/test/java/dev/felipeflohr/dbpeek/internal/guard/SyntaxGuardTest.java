package dev.felipeflohr.dbpeek.internal.guard;

import dev.felipeflohr.dbpeek.api.GuardLayer;
import dev.felipeflohr.dbpeek.api.QueryRejectedException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

class SyntaxGuardTest {

    private final SyntaxGuard guard = new SyntaxGuard(Set.of("pg_terminate_backend", "dblink", "set_config", "pg_sleep"));
    private final SyntaxGuard packageGuard = new SyntaxGuard(Set.of("pg_sleep", "utl_http.request"));

    @ParameterizedTest
    @ValueSource(strings = {
            "SELECT id FROM t",
            "WITH x AS (SELECT 1 AS a) SELECT a FROM x",
            "SELECT 1 UNION ALL SELECT 2",
            "(SELECT 1)",
            "VALUES (1), (2)",
            "EXPLAIN SELECT 1",
            "EXPLAIN ANALYZE SELECT 1",
            "SHOW search_path",
            "SELECT 1::int, 'a'::text",
            "SELECT /*+ FULL(t) */ * FROM t",
            "SELECT * FROM t OFFSET 5 ROWS FETCH FIRST 10 ROWS ONLY",
            "SELECT * FROM t LIMIT 10 OFFSET 5",
            "SELECT * FROM t WHERE rownum <= 10",
            "SELECT count(*), now(), upper(name) FROM t GROUP BY name",
            "SELECT * FROM t FOR READ ONLY",
            "SELECT * FROM t FOR FETCH ONLY",
            "SELECT * FROM t -- trailing comment",
            "SELECT next_run, value FROM t WHERE for_id = 1",
            "SELECT some_seq.currval FROM dual",
            "SELECT nextval FROM t",
            "SELECT max(x) OVER (PARTITION BY y ORDER BY z) FROM t",
            "SELECT row_number() OVER (ORDER BY z) FROM t",
            "SELECT now() AT TIME ZONE 'utc' FROM t",
            "SELECT substring(name FROM 1 FOR 3) FROM t",
            "SELECT string_agg(a, ',' ORDER BY b) FROM t",
            "SELECT prediction(a COST MODEL) FROM t",
            "select \"pg_sl\\\\0065ep\"(1)",
            "select \"pg_sleep\\+zzzzzz\"(1)",
            "select \"pg_sleep\\00\"(1)",
    })
    void allowsReadOnlyTrees(String sql) {
        assertThatCode(() -> guard.check(sql)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "SELECT FIRST 10 SKIP 5 * FROM t",
            "SELECT * FROM t ROWS 1 TO 10",
            "SELECT * FROM",
            "SELECT * FROM t WHERE",
            "SELECT * FROM t\nWHERE",
    })
    void rejectsWhatItCannotParse(String sql) {
        assertThatThrownBy(() -> guard.check(sql))
                .isInstanceOf(QueryRejectedException.class)
                .hasMessageContaining("could not parse")
                .extracting("layer").isEqualTo(GuardLayer.SYNTAX);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "INSERT INTO t VALUES (1)",
            "UPDATE t SET a = 1",
            "DELETE FROM t",
            "DROP TABLE t",
            "EXPLAIN ANALYZE INSERT INTO t VALUES (1)",
            "EXPLAIN DELETE FROM t",
            "DESCRIBE t",
            "SHOW TABLES",
            "SHOW COLUMNS FROM t",
            "SHOW INDEX FROM t",
            "SHOW TABLES WHERE pg_sleep(1) = 1",
            "SHOW TABLES LIKE pg_sleep(1)",
            "/* /* */ SELECT 1 -- */ DELETE FROM t",
    })
    void rejectsRootsThatAreNotReads(String sql) {
        assertThatThrownBy(() -> guard.check(sql))
                .isInstanceOf(QueryRejectedException.class)
                .hasMessageContaining("not allowed");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "SELECT * INTO new_t FROM t",
            "SELECT * FROM t FOR UPDATE",
            "SELECT * FROM t FOR UPDATE NOWAIT",
            "SELECT * FROM t FOR SHARE",
            "SELECT * FROM (SELECT * FROM t FOR UPDATE) s",
            "SELECT 1 UNION ALL SELECT * FROM t FOR UPDATE",
            "WITH x AS (INSERT INTO t VALUES (1) RETURNING id) SELECT id FROM x",
            "WITH x AS (SELECT 1 AS a), y AS (UPDATE t SET a = 1 RETURNING a) SELECT a FROM x",
            "SELECT * FROM (WITH w AS (DELETE FROM t RETURNING id) SELECT id FROM w) s",
            "SELECT * FROM t INTO OUTFILE '/tmp/x'",
            "SELECT * FROM t INTO DUMPFILE '/tmp/x'",
            "SELECT NEXT VALUE FOR some_seq",
            "SELECT NEXTVAL FOR some_seq",
            "SELECT * FROM t WHERE id = NEXT VALUE FOR some_seq",
            "SELECT * FROM t FOR NO KEY UPDATE",
            "SELECT * FROM t FOR KEY SHARE",
            "SELECT * FROM t FOR UPDATE SKIP LOCKED",
            "SELECT * FROM t FOR UPDATE WAIT 5",
            "SELECT * FROM t FOR UPDATE OF t NOWAIT",
            "SELECT * FROM t FOR SHARE OF t",
            "EXPLAIN SELECT * FROM t FOR UPDATE",
            "EXPLAIN ANALYZE SELECT * INTO new_t FROM t",
            "WITH x AS MATERIALIZED (DELETE FROM t RETURNING id) SELECT id FROM x",
    })
    void rejectsWritingOrLockingConstructsAnywhereInTheTree(String sql) {
        assertThatThrownBy(() -> guard.check(sql))
                .isInstanceOf(QueryRejectedException.class)
                .hasMessageContaining("not allowed")
                .extracting("layer").isEqualTo(GuardLayer.SYNTAX);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "SELECT pg_terminate_backend(1)",
            "SELECT public.pg_terminate_backend(1)",
            "SELECT PG_TERMINATE_BACKEND(1)",
            "SELECT * FROM dblink('c', 'x') AS t(a int)",
            "SELECT * FROM t WHERE id IN (SELECT pg_sleep(1))",
            "SELECT (SELECT set_config('a', 'b', true)) FROM t",
            "SELECT 1 UNION ALL SELECT pg_sleep(1)",
            "SELECT * FROM t JOIN LATERAL (SELECT pg_sleep(1)) l ON true",
            "WITH x AS (SELECT pg_sleep(1) AS s) SELECT s FROM x",
            "SELECT CASE WHEN pg_sleep(1) IS NULL THEN 1 ELSE 0 END FROM t",
            "SELECT * FROM t ORDER BY pg_sleep(1)",
            "SELECT * FROM t GROUP BY id HAVING count(pg_sleep(1)) > 0",
            "EXPLAIN SELECT pg_sleep(1)",
            "SELECT \"pg_sleep\"(1)",
            "SELECT `pg_sleep`(1)",
            "SELECT public.\"pg_sleep\"(1)",
            "SELECT \"PG_SLEEP\"(1)",
            "select $tag$plain text$tag$, pg_terminate_backend(1)",
            "select max(x) over (partition by pg_sleep(1)) from (select 1 x) t",
            "select string_agg(a, ',' order by pg_sleep(1)) from t",
            "select substring('abc' from (select 1 where pg_sleep(1) is null))",
            "select position((select 'a' where pg_sleep(1) is null) in 'abc')",
            "select overlay('abc' placing 'x' from (select 1 where pg_sleep(1) is null))",
            "select now() at time zone (select 'x' where pg_sleep(1) is null)",
            "select f(1 opt pg_sleep(1)) from t",
            "select max(x opt pg_sleep(1)) over (partition by y) from t",
            "select u&\"pg_termin\\0061te_backend\"(1)",
            "select U&\"PG_SL\\0045EP\"(1)",
            "select u&\"pg_sl\\+000065ep\"(1)",
            "select u&\"pg_\\0073le\\0065p\"(1)",
            "SELECT * FROM t LIMIT pg_sleep(1)",
            "SELECT * FROM t LIMIT 1 OFFSET pg_sleep(1)",
            "SELECT * FROM t OFFSET pg_sleep(1) ROWS",
            "SELECT * FROM t FETCH FIRST (SELECT count(pg_sleep(1))) ROWS ONLY",
            "SELECT DISTINCT ON (pg_sleep(1)) * FROM t",
            "SELECT * FROM t a JOIN t b ON pg_sleep(1) IS NULL",
            "SELECT * FROM t WINDOW w AS (ORDER BY pg_sleep(1))",
            "SELECT * FROM t WINDOW w AS (PARTITION BY pg_sleep(1))",
            "SELECT x FROM t QUALIFY pg_sleep(1) IS NULL",
            "SELECT x FROM t GROUP BY GROUPING SETS ((pg_sleep(1)))",
            "SELECT x FROM t GROUP BY ROLLUP (pg_sleep(1))",
            "SELECT x FROM t PIVOT (max(pg_sleep(1)) FOR y IN (1))",
            "SELECT x FROM t CONNECT BY PRIOR x = pg_sleep(1)",
            "SELECT x FROM t START WITH pg_sleep(1) IS NULL CONNECT BY PRIOR x = y",
            "SELECT count(*) FILTER (WHERE pg_sleep(1) IS NULL) FROM t",
            "SELECT percentile_cont(0.5) WITHIN GROUP (ORDER BY pg_sleep(1)) FROM t",
            "SELECT sum(x) OVER (ORDER BY x ROWS BETWEEN pg_sleep(1) PRECEDING AND CURRENT ROW) FROM t",
            "SELECT '{}'::jsonb ? pg_sleep(1)::text",
            "SELECT * FROM t WHERE x = (VALUES (pg_sleep(1)))",
            "SELECT * FROM generate_series(1, pg_sleep(1)::int)",
            "SELECT 1 FROM t, LATERAL pg_sleep(1)",
            "SELECT * FROM pg_sleep(1) WITH ORDINALITY",
            "SELECT ARRAY[pg_sleep(1)]",
            "SELECT ARRAY(SELECT pg_sleep(1))",
            "SELECT * FROM t, UNNEST(ARRAY[pg_sleep(1)])",
            "SELECT x FROM t WHERE x = ANY (ARRAY[pg_sleep(1)])",
            "SELECT JSON_OBJECT('a': pg_sleep(1))",
            "SELECT xmlelement(name a, pg_sleep(1))",
            "SELECT pg_sleep(1) COLLATE \"C\"",
            "SELECT EXTRACT(YEAR FROM pg_sleep(1))",
            "SELECT x FROM t UNION SELECT x FROM t ORDER BY pg_sleep(1)",
            "SELECT x FROM t UNION SELECT x FROM t LIMIT pg_sleep(1)::int",
            "SELECT 1 WHERE 'a' LIKE 'a' ESCAPE substr(pg_sleep(1)::text, 1, 0)",
            "SELECT 1 WHERE 'a' SIMILAR TO 'a' ESCAPE substr(pg_sleep(1)::text, 1, 0)",
            "SELECT '{}'::jsonb -> pg_sleep(1)::text",
            "SELECT '{}'::json ->> pg_sleep(1)::text",
            "SELECT '{}'::jsonb #> ARRAY[pg_sleep(1)::text]",
            "SELECT * FROM XMLTABLE('/a' PASSING (SELECT pg_sleep(1)::text::xml) COLUMNS a text)",
            "SELECT TOP (pg_sleep(1)) * FROM t",
            "SELECT * FROM ROWS FROM (pg_sleep(1))",
            "SELECT a[pg_sleep(1)] FROM t",
            "SELECT (x)[1:pg_sleep(1)::int] FROM t",
            "SELECT pg_sleep(1) OVER () FROM t",
            "SELECT {fn pg_sleep(1)}",
            "SELECT $a$ -- $a$, pg_sleep(1)",
            "SELECT $a$ /* $a$, pg_sleep(1) AS x",
            "SELECT 1 WHERE (SELECT pg_sleep(1)) IS NULL",
    })
    void rejectsForbiddenFunctionsAnywhereInTheTree(String sql) {
        assertThatThrownBy(() -> guard.check(sql))
                .isInstanceOf(QueryRejectedException.class)
                .hasMessageContaining("function");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "SELECT 1; DELETE FROM t",
            "SELECT 1; SELECT pg_terminate_backend(1)",
            "SELECT 1; COMMIT",
    })
    void rejectsTrailingStatementsTheParserWouldOtherwiseDrop(String sql) {
        assertThatThrownBy(() -> guard.check(sql))
                .isInstanceOf(QueryRejectedException.class)
                .extracting("layer").isEqualTo(GuardLayer.SYNTAX);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "SELECT 2 //* x */ pg_sleep(1)::int",
            "SELECT 2 // pg_sleep(1)",
            "/* /* */ SELECT 1 -- */ SELECT pg_sleep(1)",
            "SELECT 1 /* /* */ , pg_sleep(1) -- */",
            "SELECT 1 a$$ AS x",
            "SELECT 1$a$ -- $a$, pg_sleep(1)",
            "SELECT 'unterminated",
    })
    void rejectsTextWhoseCommentsOrLiteralsTheParserAndTheDatabaseCouldReadDifferently(String sql) {
        assertThatThrownBy(() -> guard.check(sql))
                .isInstanceOf(QueryRejectedException.class)
                .extracting("layer").isEqualTo(GuardLayer.SYNTAX);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "SELECT * FROM t WITH LOCK",
            "SELECT 1 INTO TEMP new_t",
            "SELECT 1 INTO UNLOGGED new_t",
            "EXPLAIN ANALYZE CREATE TABLE new_t AS SELECT 1",
            "WITH FUNCTION f RETURN 1 SELECT f() FROM dual",
    })
    void rejectsVendorWriteAndLockSyntaxWhetherOrNotItCanBeParsed(String sql) {
        assertThatThrownBy(() -> guard.check(sql))
                .isInstanceOf(QueryRejectedException.class)
                .extracting("layer").isEqualTo(GuardLayer.SYNTAX);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "SELECT * FROM ROWS FROM (generate_series(1, 2))",
            "SELECT * FROM ROWS FROM (generate_series(1, 2), generate_series(1, 3)) AS r(a, b)",
    })
    void neverLeaksAnInternalErrorWhileWalkingTheTree(String sql) {
        Throwable thrown = catchThrowable(() -> guard.check(sql));

        assertThat(thrown).satisfiesAnyOf(
                failure -> assertThat(failure).isNull(),
                failure -> assertThat(failure).isInstanceOf(QueryRejectedException.class)
        );
    }

    @Test
    void reportsEveryViolationAtOnce() {
        assertThatThrownBy(() -> guard.check("SELECT pg_sleep(1) INTO new_t FROM t FOR UPDATE"))
                .isInstanceOf(QueryRejectedException.class)
                .hasMessageContaining("FOR UPDATE")
                .hasMessageContaining("INTO")
                .hasMessageContaining("pg_sleep");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "select next value for some_seq",
            "select nextval for some_seq",
    })
    void rejectsSequenceAdvancementInEveryDialect(String sql) {
        assertThatThrownBy(() -> guard.check(sql))
                .isInstanceOf(QueryRejectedException.class)
                .hasMessageContaining("NEXT VALUE FOR")
                .extracting("layer").isEqualTo(GuardLayer.SYNTAX);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "SELECT some_seq.NEXTVAL FROM dual",
            "SELECT some_seq.nextval FROM dual",
            "SELECT \"SOME_SEQ\".\"NEXTVAL\" FROM dual",
            "SELECT app.some_seq.NEXTVAL FROM dual",
            "SELECT id FROM t WHERE id = some_seq.NEXTVAL",
            "SELECT some_seq.nextval@remote FROM dual",
            "SELECT app.some_seq.NEXTVAL@remote.example.com FROM dual",
    })
    void rejectsOracleSequencePseudoColumn(String sql) {
        assertThatThrownBy(() -> guard.check(sql))
                .isInstanceOf(QueryRejectedException.class)
                .hasMessageContaining("NEXTVAL")
                .extracting("layer").isEqualTo(GuardLayer.SYNTAX);
    }

    @Test
    void forbiddenFunctionNamesAreCaseInsensitive() {
        SyntaxGuard upperCased = new SyntaxGuard(Set.of("PG_SLEEP"));

        assertThatThrownBy(() -> upperCased.check("select pg_sleep(1)"))
                .isInstanceOf(QueryRejectedException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "SELECT UTL_HTTP.REQUEST('http://x') FROM DUAL",
            "SELECT utl_http.request('http://x') FROM DUAL",
            "SELECT SYS.UTL_HTTP.REQUEST('http://x') FROM DUAL",
            "SELECT \"UTL_HTTP\".\"REQUEST\"('http://x') FROM DUAL",
            "SELECT \"SYS\".\"UTL_HTTP\".\"REQUEST\"('http://x') FROM DUAL",
            "SELECT SYS.\"utl_http\".REQUEST('http://x') FROM DUAL",
            "SELECT u&\"utl_h\\0074tp\".\"REQUEST\"('http://x') FROM DUAL",
            "SELECT * FROM t WHERE c = (SELECT UTL_HTTP.REQUEST('http://x') FROM DUAL)",
            "SELECT JSON_VALUE(UTL_HTTP.REQUEST('http://x'), '$.a') FROM DUAL",
            "SELECT * FROM JSON_TABLE(UTL_HTTP.REQUEST('http://x'), '$' COLUMNS (a VARCHAR2(10) PATH '$.a'))",
            "SELECT XMLSERIALIZE(CONTENT XMLTYPE(UTL_HTTP.REQUEST('http://x'))) FROM DUAL",
            "SELECT DECODE(1, 1, UTL_HTTP.REQUEST('http://x')) FROM DUAL",
            "SELECT CAST(MULTISET(SELECT UTL_HTTP.REQUEST('http://x') FROM DUAL) AS t) FROM DUAL",
            "SELECT x FROM t ORDER SIBLINGS BY UTL_HTTP.REQUEST('http://x')",
            "SELECT 1 FROM DUAL WHERE 'a' LIKE 'a' ESCAPE SUBSTR(UTL_HTTP.REQUEST('http://x'), 1, 1)",
            "SELECT * FROM XMLTABLE('/a' PASSING XMLTYPE(UTL_HTTP.REQUEST('http://x')) COLUMNS a VARCHAR2(10) PATH '.')",
            "SELECT MAX(x) KEEP (DENSE_RANK FIRST ORDER BY UTL_HTTP.REQUEST('http://x')) FROM t",
            "SELECT UTL_HTTP.REQUEST FROM DUAL",
            "SELECT SYS.UTL_HTTP.REQUEST FROM DUAL",
    })
    void rejectsPackageQualifiedForbiddenFunctions(String sql) {
        assertThatThrownBy(() -> packageGuard.check(sql))
                .isInstanceOf(QueryRejectedException.class)
                .hasMessageContaining("function")
                .extracting("layer").isEqualTo(GuardLayer.SYNTAX);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "SELECT REQUEST('http://x') FROM DUAL",
            "SELECT \"REQUEST\"('http://x') FROM DUAL",
            "SELECT MY_UTIL.REQUEST('http://x') FROM DUAL",
            "SELECT UTL_HTTP.GET_DETAILED_SQLCODE() FROM DUAL",
            "SELECT \"my.utl_http\".REQUEST('http://x') FROM DUAL",
            "SELECT t.request FROM t",
            "SELECT t.pg_sleep FROM t",
    })
    void qualifiedEntriesNeverMatchWithoutTheirQualification(String sql) {
        assertThatCode(() -> packageGuard.check(sql)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "SELECT pg_sleep(1)",
            "SELECT public.pg_sleep(1)",
            "SELECT a.b.pg_sleep(1)",
    })
    void unqualifiedEntriesStillMatchTheLastSegmentAtAnyDepth(String sql) {
        assertThatThrownBy(() -> packageGuard.check(sql))
                .isInstanceOf(QueryRejectedException.class)
                .hasMessageContaining("function");
    }

    @Test
    void namesTheWholeQualifiedCallInTheViolation() {
        assertThatThrownBy(() -> packageGuard.check("SELECT SYS.UTL_HTTP.REQUEST('http://x') FROM DUAL"))
                .isInstanceOf(QueryRejectedException.class)
                .hasMessageContaining("function 'sys.utl_http.request' is not allowed");
    }
}
