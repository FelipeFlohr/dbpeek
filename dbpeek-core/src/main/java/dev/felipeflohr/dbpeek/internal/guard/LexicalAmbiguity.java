package dev.felipeflohr.dbpeek.internal.guard;

enum LexicalAmbiguity {

    NESTED_BLOCK_COMMENT("block comments opened inside block comments are not allowed,"
            + " because databases disagree on where they end"),
    DOUBLE_SLASH("'//' outside literals and comments is not allowed,"
            + " because the SQL parser reads it as a comment and the database does not"),
    DOLLAR_QUOTE_AFTER_WORD("a dollar quote written directly after a word or number is not allowed,"
            + " because drivers and databases disagree on whether it opens a literal");

    private final String reason;

    LexicalAmbiguity(String reason) {
        this.reason = reason;
    }

    String reason() {
        return reason;
    }
}
