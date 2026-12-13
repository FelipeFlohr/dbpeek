package dev.felipeflohr.dbpeek.internal.guard;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

final class SqlScanner {

    LexicalScan scan(String sql) {
        return new Pass(sql).run();
    }

    private static final class Pass {
        private final Cursor cursor;
        private final StringBuilder canonical = new StringBuilder();
        private final Set<LexicalAmbiguity> ambiguities = EnumSet.noneOf(LexicalAmbiguity.class);
        private Optional<String> firstKeyword = Optional.empty();
        private boolean separatorFound;
        private boolean codeSeen;
        private boolean unterminatedLiteral;

        Pass(String sql) {
            this.cursor = new Cursor(sql);
        }

        LexicalScan run() {
            while (cursor.hasMore()) {
                step();
            }
            return new LexicalScan(firstKeyword, separatorFound, codeSeen, unterminatedLiteral,
                    Set.copyOf(ambiguities), canonical.toString());
        }

        private void step() {
            if (cursor.at("--")) {
                cursor.skipLineComment();
                canonical.append(' ');
            } else if (cursor.at("/*")) {
                skipBlockComment();
            } else if (cursor.at("//")) {
                ambiguities.add(LexicalAmbiguity.DOUBLE_SLASH);
                copyCode(2);
            } else if (cursor.at("'")) {
                readStringLiteral();
            } else if (cursor.atQuotedIdentifier()) {
                readQuotedIdentifier();
            } else if (cursor.at("$")) {
                readDollar();
            } else if (cursor.at(";")) {
                separatorFound = true;
                canonical.append(';');
                cursor.advance(1);
            } else if (cursor.atWhitespace() || (!codeSeen && cursor.at("("))) {
                canonical.append(cursor.current());
                cursor.advance(1);
            } else {
                readCode();
            }
        }

        private void skipBlockComment() {
            if (cursor.skipBlockComment()) {
                ambiguities.add(LexicalAmbiguity.NESTED_BLOCK_COMMENT);
            }
            canonical.append(' ');
        }

        private void readStringLiteral() {
            int start = cursor.position();
            boolean closed = cursor.skipQuoted();
            appendLiteral(cursor.text(start + 1, closed ? cursor.position() - 1 : cursor.position()), closed);
        }

        private void readQuotedIdentifier() {
            int start = cursor.position();
            if (!cursor.skipQuoted()) {
                unterminatedLiteral = true;
            }
            canonical.append(cursor.text(start, cursor.position()));
            codeSeen = true;
        }

        private void readDollar() {
            int tagLength = cursor.dollarTagLength();
            if (tagLength == 0) {
                copyCode(1);
                return;
            }
            if (cursor.precededByIdentifierCharacter()) {
                ambiguities.add(LexicalAmbiguity.DOLLAR_QUOTE_AFTER_WORD);
                copyCode(1);
                return;
            }
            String tag = cursor.text(cursor.position(), cursor.position() + tagLength);
            cursor.advance(tagLength);
            int bodyStart = cursor.position();
            boolean closed = cursor.skipPast(tag);
            appendLiteral(cursor.text(bodyStart, closed ? cursor.position() - tag.length() : cursor.position()), closed);
        }

        private void readCode() {
            Optional<String> closingSequence = cursor.tryReadAlternativeQuoteClose();
            if (closingSequence.isPresent()) {
                cursor.advance(3);
                int bodyStart = cursor.position();
                boolean closed = cursor.skipPast(closingSequence.get());
                int bodyEnd = closed ? cursor.position() - closingSequence.get().length() : cursor.position();
                appendLiteral(cursor.text(bodyStart, bodyEnd), closed);
            } else if (!codeSeen && cursor.atLetter()) {
                int start = cursor.position();
                firstKeyword = Optional.of(cursor.readWord());
                canonical.append(cursor.text(start, cursor.position()));
                codeSeen = true;
            } else {
                copyCode(1);
            }
        }

        private void appendLiteral(String body, boolean closed) {
            canonical.append('\'').append(body.replace("'", "''"));
            if (closed) {
                canonical.append('\'');
            } else {
                unterminatedLiteral = true;
            }
            codeSeen = true;
        }

        private void copyCode(int length) {
            int start = cursor.position();
            cursor.advance(length);
            canonical.append(cursor.text(start, cursor.position()));
            codeSeen = true;
        }
    }

    private static final class Cursor {
        private final String text;
        private int position;

        Cursor(String text) {
            this.text = text;
        }

        boolean hasMore() {
            return position < text.length();
        }

        int position() {
            return position;
        }

        char current() {
            return text.charAt(position);
        }

        String text(int start, int end) {
            return text.substring(start, end);
        }

        boolean at(String token) {
            return text.startsWith(token, position);
        }

        boolean atQuotedIdentifier() {
            char c = text.charAt(position);
            return c == '"' || c == '`';
        }

        boolean atWhitespace() {
            return Character.isWhitespace(text.charAt(position));
        }

        boolean atLetter() {
            return Character.isLetter(text.charAt(position));
        }

        void advance(int count) {
            position = Math.min(position + count, text.length());
        }

        void skipLineComment() {
            int newline = text.indexOf('\n', position);
            int carriageReturn = text.indexOf('\r', position);
            int end = (newline < 0) ? carriageReturn : (carriageReturn < 0 ? newline : Math.min(newline, carriageReturn));
            position = end < 0 ? text.length() : end + 1;
        }

        boolean skipBlockComment() {
            int bodyStart = position + 2;
            int end = text.indexOf("*/", bodyStart);
            int bodyEnd = end < 0 ? text.length() : end;
            int nestedOpening = text.indexOf("/*", bodyStart);
            position = end < 0 ? text.length() : end + 2;
            return nestedOpening >= 0 && nestedOpening < bodyEnd;
        }

        boolean skipQuoted() {
            char quote = text.charAt(position);
            boolean backslashEscapes = quote == '\'' && precededByEscapeStringPrefix();
            position++;
            while (hasMore()) {
                char current = text.charAt(position);
                if (backslashEscapes && current == '\\') {
                    advance(2);
                } else if (current != quote) {
                    position++;
                } else if (text.startsWith(String.valueOf(quote), position + 1)) {
                    position += 2;
                } else {
                    position++;
                    return true;
                }
            }
            return false;
        }

        private boolean precededByEscapeStringPrefix() {
            if (position < 2) {
                return false;
            }
            char prefix = text.charAt(position - 1);
            if (prefix != 'e' && prefix != 'E') {
                return false;
            }
            return charTerminatesIdentifier(text.charAt(position - 2));
        }

        private static boolean charTerminatesIdentifier(char c) {
            return c == '"' || isSpaceChar(c) || isOperatorChar(c);
        }

        private static boolean isSpaceChar(char c) {
            return c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '\f';
        }

        private static boolean isOperatorChar(char c) {
            return ",()[].;:+-*/%^<>=~!@#&|`?".indexOf(c) != -1;
        }

        int dollarTagLength() {
            int index = position + 1;
            if (index < text.length() && isDollarTagStart(text.charAt(index))) {
                index++;
                while (index < text.length() && isDollarTagPart(text.charAt(index))) {
                    index++;
                }
            }
            if (index < text.length() && text.charAt(index) == '$') {
                return index + 1 - position;
            }
            return 0;
        }

        boolean precededByIdentifierCharacter() {
            if (position == 0) {
                return false;
            }
            char previous = text.charAt(position - 1);
            return isDollarTagPart(previous) || previous == '$';
        }

        private static boolean isDollarTagStart(char c) {
            return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '_' || c > 127;
        }

        private static boolean isDollarTagPart(char c) {
            return isDollarTagStart(c) || (c >= '0' && c <= '9');
        }

        boolean skipPast(String closingSequence) {
            int close = text.indexOf(closingSequence, position);
            if (close < 0) {
                position = text.length();
                return false;
            }
            position = close + closingSequence.length();
            return true;
        }

        Optional<String> tryReadAlternativeQuoteClose() {
            if (position + 2 >= text.length()) {
                return Optional.empty();
            }
            char letter = text.charAt(position);
            if ((letter != 'q' && letter != 'Q') || text.charAt(position + 1) != '\'') {
                return Optional.empty();
            }
            if (position > 0 && Character.isJavaIdentifierPart(text.charAt(position - 1))) {
                return Optional.empty();
            }
            return Optional.of(matchingCloseDelimiter(text.charAt(position + 2)) + "'");
        }

        private static String matchingCloseDelimiter(char opener) {
            return switch (opener) {
                case '[' -> "]";
                case '<' -> ">";
                case '{' -> "}";
                case '(' -> ")";
                default -> String.valueOf(opener);
            };
        }

        String readWord() {
            int start = position;
            while (hasMore() && isWordChar(text.charAt(position))) {
                position++;
            }
            return text.substring(start, position).toUpperCase(Locale.ROOT);
        }

        private static boolean isWordChar(char c) {
            return Character.isLetterOrDigit(c) || c == '_';
        }
    }
}
