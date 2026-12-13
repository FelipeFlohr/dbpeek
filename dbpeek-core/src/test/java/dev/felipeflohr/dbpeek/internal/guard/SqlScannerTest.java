package dev.felipeflohr.dbpeek.internal.guard;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class SqlScannerTest {

    private final SqlScanner scanner = new SqlScanner();

    static Stream<Arguments> firstKeywordCases() {
        return Stream.of(
                Arguments.of("select 1", "SELECT"),
                Arguments.of("   \n\t SELECT 1", "SELECT"),
                Arguments.of("-- drop table t\nselect 1", "SELECT"),
                Arguments.of("/* drop table t */ select 1", "SELECT"),
                Arguments.of("/*+ FULL(t) */ select * from t", "SELECT"),
                Arguments.of("(select 1)", "SELECT"),
                Arguments.of("((select 1))", "SELECT"),
                Arguments.of("with x as (select 1) select * from x", "WITH"),
                Arguments.of("explain select 1", "EXPLAIN"),
                Arguments.of("Drop table t", "DROP"),
                Arguments.of("select '", "SELECT"),
                Arguments.of("select 1 /* unterminated", "SELECT"),
                Arguments.of("select", "SELECT"),
                Arguments.of("my_table select 1", "MY_TABLE")
        );
    }

    @ParameterizedTest
    @MethodSource("firstKeywordCases")
    void findsFirstKeyword(String sql, String expected) {
        assertThat(scanner.scan(sql).firstKeyword()).contains(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "-- only a comment", "/* only */", "'x' select", "123 select", "\"quoted\" select"})
    void hasNoKeywordWhenCodeDoesNotStartWithAWord(String sql) {
        assertThat(scanner.scan(sql).firstKeyword()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "select 1; drop table t",
            "select 1;",
            ";select 1",
            "select 1 /* a */ ; /* b */",
            "select 'a'; select 'b'",
            "select 1 -- x\r; drop table t",
            "select $$'$$; select pg_terminate_backend(1)",
            "select $$'$$; select pg_terminate_backend(1) --'",
            "select $$'$$; select pg_terminate_backend(1) /* ' */",
            "select $$'$$; select pg_read_file('/etc/hostname') --'",
            "select $$'$$; select lo_export(1,'/tmp/x') --'",
            "select $$'$$; drop table t --'",
            "select 1 a$$ ; select pg_terminate_backend(1) --$$",
            "select 1 z$$;select pg_terminate_backend(1)--$$",
            "select 1 as a$$ ; select pg_terminate_backend(1) --$$",
            "select e'\\'' ; select pg_terminate_backend(1) --'",
            "select E'\\'' ; select pg_terminate_backend(1) --'",
            "select * from t where'a\\';b'",
            "select 'x'e'\\';select pg_terminate_backend(1)--'",
            "select 'x'E'\\';select pg_terminate_backend(1)--'",
            "select e'z'e'\\';select pg_terminate_backend(1)--'",
            "e'a\\';b'",
            "select $a$ -- $a$; delete from t",
            "select $a$ /* $a$; delete from t /* */",
            "select $tag$ -- $tag$ as x; select pg_terminate_backend(1)",
            "select $_1$ -- $_1$; commit; begin read write; delete from t; commit",
    })
    void detectsStatementSeparator(String sql) {
        assertThat(scanner.scan(sql).hasStatementSeparator()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "select 1",
            "select ';' from t",
            "select \"a;b\" from t",
            "select `a;b` from t",
            "select 'it''s; fine' from t",
            "select 1 -- ; comment",
            "select 1 /* ; */",
            "select 1 /* ; unterminated",
            "select '; unterminated",
            "select $$it's a valid string; with a semicolon inside$$",
            "select $my_tag$it is a valid string; with a semicolon inside$my_tag$",
            "select $a$ -- $b$; $a$",
            "select $_1$ ; $_1$",
            "select $a$ $A$; $a$",
    })
    void ignoresSeparatorsInsideLiteralsAndComments(String sql) {
        assertThat(scanner.scan(sql).hasStatementSeparator()).isFalse();
    }

    @Test
    void doesNotNestBlockComments() {
        // A nesting scanner would treat the whole tail as one comment and miss the separator.
        assertThat(scanner.scan("select 1 /* /* */ ; drop table t */").hasStatementSeparator()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "select '; unterminated",
            "select \"unterminated",
            "select `unterminated",
            "select 'it''s still open",
            "select $$ unterminated",
            "select $tag$it's$tag, pg_terminate_backend(1)",
            "select $tag$it's$TAG$, pg_terminate_backend(1)",
            "select e'\\' unterminated",
            "select E'\\' unterminated",
    })
    void reportsUnterminatedLiterals(String sql) {
        assertThat(scanner.scan(sql).hasUnterminatedLiteral()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "select 1",
            "select 'closed'",
            "select \"closed\" from t",
            "select 'it''s fine' from t",
            "select 1 /* unterminated block",
            "select $$it's a valid string; with a semicolon inside$$",
            "select $my_tag$it is a valid string; with a semicolon inside$my_tag$",
    })
    void reportsNoUnterminatedLiteralWhenEveryQuoteIsClosed(String sql) {
        assertThat(scanner.scan(sql).hasUnterminatedLiteral()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"select 1 $ from t", "select 1 $", "select 1 $notatag"})
    void treatsALoneDollarSignAsOrdinaryCode(String sql) {
        LexicalScan scan = scanner.scan(sql);
        assertThat(scan.hasCode()).isTrue();
        assertThat(scan.hasStatementSeparator()).isFalse();
        assertThat(scan.hasUnterminatedLiteral()).isFalse();
        assertThat(scan.firstKeyword()).contains("SELECT");
    }

    @Test
    void treatsANamedDollarTagAsOneClosedLiteral() {
        LexicalScan scan = scanner.scan("select $tag$plain text$tag$, pg_terminate_backend(1)");

        assertThat(scan.hasCode()).isTrue();
        assertThat(scan.hasStatementSeparator()).isFalse();
        assertThat(scan.hasUnterminatedLiteral()).isFalse();
        assertThat(scan.ambiguities()).isEmpty();
        assertThat(scan.firstKeyword()).contains("SELECT");
    }

    @ParameterizedTest
    @ValueSource(strings = {"select $1$ from t", "select $1 from t", "select $9$a from t"})
    void neverOpensADollarQuoteWhoseTagStartsWithADigit(String sql) {
        LexicalScan scan = scanner.scan(sql);

        assertThat(scan.hasUnterminatedLiteral()).isFalse();
        assertThat(scan.ambiguities()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "select 1 a$$ from t",
            "select 1$a$ -- $a$, pg_terminate_backend(1)",
            "select x$tag$ from t",
            "select $$a$$$$b$$",
    })
    void reportsADollarQuoteGluedToAWordOrNumberAsAmbiguous(String sql) {
        assertThat(scanner.scan(sql).ambiguities()).contains(LexicalAmbiguity.DOLLAR_QUOTE_AFTER_WORD);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "select 1 from RDB$DATABASE",
            "select RDB$SET_CONTEXT('USER_SESSION', 'k', 'v') from RDB$DATABASE",
            "select * from SYS.OBJ$ o, SYS.USER$ u",
            "select * from V$SESSION",
    })
    void treatsDollarSignsInsideIdentifiersAsOrdinaryCode(String sql) {
        LexicalScan scan = scanner.scan(sql);

        assertThat(scan.ambiguities()).isEmpty();
        assertThat(scan.hasUnterminatedLiteral()).isFalse();
        assertThat(scan.canonicalSql()).isEqualTo(sql);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "select 1 /* /* */ */",
            "/* /* */ SELECT 1 -- */ DELETE FROM t",
            "select 1 /* a /*/ b */",
            "select 1 /* /* unterminated",
    })
    void reportsABlockCommentOpenedInsideABlockCommentAsAmbiguous(String sql) {
        assertThat(scanner.scan(sql).ambiguities()).contains(LexicalAmbiguity.NESTED_BLOCK_COMMENT);
    }

    @ParameterizedTest
    @ValueSource(strings = {"select 1 /**/", "select 1 /* a */* 2", "select 1 /*/ a */", "select 1 /* -- */ , 2"})
    void acceptsBlockCommentsThatEveryDatabaseEndsAtTheSamePlace(String sql) {
        assertThat(scanner.scan(sql).ambiguities()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"select 2 //* x */ 1", "select 2 // 1", "select 1 */// 2"})
    void reportsDoubleSlashOutsideLiteralsAndCommentsAsAmbiguous(String sql) {
        assertThat(scanner.scan(sql).ambiguities()).contains(LexicalAmbiguity.DOUBLE_SLASH);
    }

    @ParameterizedTest
    @ValueSource(strings = {"select '//' from t", "select 1 -- //", "select 1 /* // */", "select $$//$$", "select \"a//b\" from t"})
    void acceptsDoubleSlashInsideLiteralsAndComments(String sql) {
        assertThat(scanner.scan(sql).ambiguities()).isEmpty();
    }

    static Stream<Arguments> canonicalSqlCases() {
        return Stream.of(
                Arguments.of("select 1 -- c\n, 2", "select 1  , 2"),
                Arguments.of("select 1 /* c */ , 2", "select 1   , 2"),
                Arguments.of("select 1-/* c */-2", "select 1- -2"),
                Arguments.of("select $a$ -- $a$, f(1)", "select ' -- ', f(1)"),
                Arguments.of("select $$it's$$", "select 'it''s'"),
                Arguments.of("select $q$a\\$q$", "select 'a\\'"),
                Arguments.of("select e'it\\'s', f(1)", "select e'it\\''s', f(1)"),
                Arguments.of("select 'it''s'", "select 'it''''s'"),
                Arguments.of("select q'[it's]' from dual", "select 'it''s' from dual"),
                Arguments.of("select \"a--b\" from t", "select \"a--b\" from t")
        );
    }

    @ParameterizedTest
    @MethodSource("canonicalSqlCases")
    void rewritesCommentsAndLiteralsIntoAFormEveryParserReadsTheSameWay(String sql, String expected) {
        assertThat(scanner.scan(sql).canonicalSql()).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "$$a;b$$",
            "select $$hello$$ from t",
            "select $$a;b$$ from t",
            "select ($$a;b$$) from t",
            "select 1, $$a;b$$ from t",
    })
    void opensDollarQuotingAfterANonIdentifierCharacter(String sql) {
        LexicalScan scan = scanner.scan(sql);

        assertThat(scan.hasStatementSeparator()).isFalse();
        assertThat(scan.hasUnterminatedLiteral()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "select e'it\\'s fine' from t",
            "select E'it\\'s fine' from t",
            "select e'a;b' from t",
            "select (e'a\\';b') from t",
            "select 1, e'a\\';b' from t",
            "select\te'a\\';b' from t",
            "select\ne'a\\';b' from t",
            "select\re'a\\';b' from t",
            "select\fe'a\\';b' from t",
    })
    void treatsBackslashAsAnEscapeInsideEscapeStrings(String sql) {
        LexicalScan scan = scanner.scan(sql);

        assertThat(scan.hasStatementSeparator()).isFalse();
        assertThat(scan.hasUnterminatedLiteral()).isFalse();
    }

    @Test
    void opensAnEscapeStringAfterAClosingDoubleQuote() {
        // pgjdbc's charTerminatesIdentifier accepts '"', so the E here really does open an escape
        // string: the backslash escapes the following quote and the literal closes on the next one.
        LexicalScan scan = scanner.scan("select \"c\"e'\\'' from t");

        assertThat(scan.hasStatementSeparator()).isFalse();
        assertThat(scan.hasUnterminatedLiteral()).isFalse();
    }

    @Test
    void doesNotOpenAnEscapeStringAfterAClosingSingleQuote() {
        // pgjdbc's charTerminatesIdentifier rejects '\'', so the backslash is ordinary, the literal
        // closes early and the ';' that follows is a real statement separator.
        LexicalScan scan = scanner.scan("select 'x'e'\\';select pg_terminate_backend(1)--'");

        assertThat(scan.hasStatementSeparator()).isTrue();
        assertThat(scan.hasUnterminatedLiteral()).isFalse();
    }

    @Test
    void treatsBackslashAsAnOrdinaryCharacterInsideAPlainLiteral() {
        // standard_conforming_strings is on, so this literal holds a backslash, then doubles the
        // following quote pair and runs off the end of the input without ever being closed.
        LexicalScan scan = scanner.scan("select '\\'' from t");

        assertThat(scan.hasUnterminatedLiteral()).isTrue();
        assertThat(scan.hasStatementSeparator()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "select q'[it's fine]' from t",
            "select Q'[it's fine]' from t",
            "select q'!a'b!' from t",
            "select q'<a;b>' from t",
            "select q'{a;b}' from t",
            "select q'(a;b)' from t",
            "select q'|a;b|' from t",
    })
    void treatsAlternativeQuotedLiteralsAsOneClosedString(String sql) {
        LexicalScan scan = scanner.scan(sql);

        assertThat(scan.hasUnterminatedLiteral()).isFalse();
        assertThat(scan.hasStatementSeparator()).isFalse();
        assertThat(scan.firstKeyword()).contains("SELECT");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "select q'[unterminated",
            "select Q'<unterminated",
            "select q'!unterminated",
    })
    void reportsUnterminatedAlternativeQuotedLiterals(String sql) {
        assertThat(scanner.scan(sql).hasUnterminatedLiteral()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"select quantity from t", "select q from t", "select Q, q1 from t", "select aq'x' from t"})
    void treatsAQThatDoesNotOpenAnAlternativeQuoteAsOrdinaryCode(String sql) {
        LexicalScan scan = scanner.scan(sql);

        assertThat(scan.hasCode()).isTrue();
        assertThat(scan.hasStatementSeparator()).isFalse();
        assertThat(scan.firstKeyword()).contains("SELECT");
    }

    @Test
    void readsAWordStartingWithQAsTheFirstKeyword() {
        // A statement whose leading word merely starts with 'q' must still be read as one keyword.
        assertThat(scanner.scan("quantity select 1").firstKeyword()).contains("QUANTITY");
    }

    @Test
    void opensAnAlternativeQuoteAtTheVeryStartOfTheInput() {
        LexicalScan scan = scanner.scan("q'[a;b]'");

        assertThat(scan.hasCode()).isTrue();
        assertThat(scan.hasStatementSeparator()).isFalse();
        assertThat(scan.hasUnterminatedLiteral()).isFalse();
        assertThat(scan.firstKeyword()).isEmpty();
    }

    @Test
    void endsAnAlternativeQuotedLiteralAtTheFirstClosingPair() {
        // No nesting: the literal ends at the first "]'" so the ';' after it is a real separator.
        LexicalScan scan = scanner.scan("select q'[a]' ; select pg_terminate_backend(1)");

        assertThat(scan.hasStatementSeparator()).isTrue();
        assertThat(scan.hasUnterminatedLiteral()).isFalse();
    }

    @Test
    void reportsWhetherAnyCodeWasSeen() {
        assertThat(scanner.scan("/* x */ -- y").hasCode()).isFalse();
        assertThat(scanner.scan("   ").hasCode()).isFalse();
        assertThat(scanner.scan("'x'").hasCode()).isTrue();
        assertThat(scanner.scan("select 1").hasCode()).isTrue();
    }
}
