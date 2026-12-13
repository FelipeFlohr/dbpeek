package dev.felipeflohr.dbpeek.internal.guard;

import dev.felipeflohr.dbpeek.api.GuardLayer;
import dev.felipeflohr.dbpeek.api.QueryRejectedException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LexicalGuardTest {

    private final LexicalGuard guard = new LexicalGuard();

    @ParameterizedTest
    @ValueSource(strings = {
            "select 1",
            "SELECT id FROM t",
            "with x as (select 1) select * from x",
            "explain select 1",
            "show search_path",
            "values (1), (2)",
            "  -- comment\n  select 1",
            "/* comment */ select 1",
            "(select 1)",
            "select $$it's a valid string; with a semicolon inside$$",
            "select q'[it's fine]' as msg from dual",
            "select Q'<a;b>' as msg from rdb$database",
            "select q'!a'b!' as msg from dual",
    })
    void allowsReadStatements(String sql) {
        assertThatCode(() -> guard.check(sql)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "insert into t values (1)",
            "update t set a = 1",
            "delete from t",
            "drop table t",
            "create table t (a int)",
            "alter table t add b int",
            "truncate table t",
            "grant select on t to u",
            "set transaction read write",
            "call p()",
            "begin",
            "commit",
            "merge into t using s on (1=1) when matched then update set a = 1",
            "copy t to '/tmp/x'",
    })
    void rejectsStatementsOutsideTheAllowlist(String sql) {
        assertThatThrownBy(() -> guard.check(sql))
                .isInstanceOf(QueryRejectedException.class)
                .extracting("layer").isEqualTo(GuardLayer.LEXICAL);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "select 1; drop table t",
            "select 1;",
            "select 1 /* a */ ; /* b */",
            "select $$'$$; select pg_terminate_backend(1)",
            "select $$'$$; select pg_terminate_backend(1) --'",
            "select 1 a$$ ; select pg_terminate_backend(1) --$$",
            "select e'\\'' ; select pg_terminate_backend(1) --'",
            "select E'\\'' ; select pg_terminate_backend(1) --'",
            "select 'x'e'\\';select pg_terminate_backend(1)--'",
            "select 'x'E'\\';select pg_terminate_backend(1)--'",
            "select e'z'e'\\';select pg_terminate_backend(1)--'",
            "select $a$ -- $a$; delete from t",
            "select $a$ /* $a$; delete from t /* */",
            "select $tag$ -- $tag$ as x; select pg_terminate_backend(1)",
            "select $_1$ -- $_1$; commit; begin read write; delete from t; commit",
    })
    void rejectsAnyStatementSeparator(String sql) {
        assertThatThrownBy(() -> guard.check(sql))
                .isInstanceOf(QueryRejectedException.class)
                .hasMessageContaining("';'")
                .extracting("layer").isEqualTo(GuardLayer.LEXICAL);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "SELECT /* /* */ utl_http.request('http://x') x, -- */\n1 AS y FROM dual",
            "SELECT /* /* */ GEN_ID(g, 1) x, -- */\n1 AS y FROM RDB$DATABASE",
            "SELECT /* /* */ RDB$SET_CONTEXT('USER_SESSION', 'k', 'v') x, -- */\n1 AS y FROM RDB$DATABASE",
            "SELECT 1 FROM t /* /* */ FOR UPDATE -- */",
            "/* /* */ SELECT 1 -- */ DELETE FROM t",
    })
    void rejectsBlockCommentsOpenedInsideBlockCommentsBecauseDatabasesDisagreeOnWhereTheyEnd(String sql) {
        assertThatThrownBy(() -> guard.check(sql))
                .isInstanceOf(QueryRejectedException.class)
                .extracting("layer").isEqualTo(GuardLayer.LEXICAL);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "select '; drop table t",
            "select \"unterminated",
    })
    void rejectsUnterminatedLiteralsThatCouldHideASecondStatement(String sql) {
        assertThatThrownBy(() -> guard.check(sql))
                .isInstanceOf(QueryRejectedException.class)
                .hasMessageContaining("unterminated")
                .extracting("layer").isEqualTo(GuardLayer.LEXICAL);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "-- nothing", "/* nothing */"})
    void rejectsEmptyStatements(String sql) {
        assertThatThrownBy(() -> guard.check(sql))
                .isInstanceOf(QueryRejectedException.class)
                .hasMessageContaining("empty");
    }

    @ParameterizedTest
    @ValueSource(strings = {"'x'", "123", "\"quoted\" select 1", "* from t"})
    void rejectsStatementsThatDoNotStartWithAKeyword(String sql) {
        assertThatThrownBy(() -> guard.check(sql))
                .isInstanceOf(QueryRejectedException.class)
                .hasMessageContaining("must start with");
    }
}
