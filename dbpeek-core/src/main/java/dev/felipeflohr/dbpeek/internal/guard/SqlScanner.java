package dev.felipeflohr.dbpeek.internal.guard;

import java.util.Locale;
import java.util.Optional;

final class SqlScanner {

    LexicalScan scan(String sql) {
        Cursor cursor = new Cursor(sql);
        Optional<String> firstKeyword = Optional.empty();
        boolean separatorFound = false;
        boolean codeSeen = false;
        boolean unterminatedLiteral = false;

        while (cursor.hasMore()) {
            if (cursor.at("--")) {
                cursor.skipLineComment();
            } else if (cursor.at("/*")) {
                cursor.skipBlockComment();
            } else if (cursor.atQuote()) {
                if (!cursor.skipQuoted()) {
                    unterminatedLiteral = true;
                }
                codeSeen = true;
            } else if (cursor.at("$")) {
                Optional<String> tag = cursor.tryReadDollarTag();
                if (tag.isPresent()) {
                    if (!cursor.skipDollarQuoted(tag.get())) {
                        unterminatedLiteral = true;
                    }
                    codeSeen = true;
                } else {
                    codeSeen = true;
                    cursor.advance(1);
                }
            } else if (cursor.at(";")) {
                separatorFound = true;
                cursor.advance(1);
            } else if (cursor.atWhitespace() || (!codeSeen && cursor.at("("))) {
                cursor.advance(1);
            } else {
                Optional<String> closingSequence = cursor.tryReadAlternativeQuoteClose();
                if (closingSequence.isPresent()) {
                    if (!cursor.skipAlternativeQuoted(closingSequence.get())) {
                        unterminatedLiteral = true;
                    }
                    codeSeen = true;
                } else if (!codeSeen && cursor.atLetter()) {
                    firstKeyword = Optional.of(cursor.readWord());
                    codeSeen = true;
                } else {
                    codeSeen = true;
                    cursor.advance(1);
                }
            }
        }
        return new LexicalScan(firstKeyword, separatorFound, codeSeen, unterminatedLiteral);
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

        boolean at(String token) {
            return text.startsWith(token, position);
        }

        boolean atQuote() {
            char c = text.charAt(position);
            return c == '\'' || c == '"' || c == '`';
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

        void skipBlockComment() {
            int end = text.indexOf("*/", position + 2);
            position = end < 0 ? text.length() : end + 2;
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

        Optional<String> tryReadDollarTag() {
            if (position > 0 && Character.isJavaIdentifierPart(text.charAt(position - 1))) {
                return Optional.empty();
            }
            if (position + 1 < text.length() && text.charAt(position + 1) == '$') {
                return Optional.of("$$");
            }
            return Optional.empty();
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

        boolean skipAlternativeQuoted(String closingSequence) {
            position += 3;
            int close = text.indexOf(closingSequence, position);
            if (close < 0) {
                position = text.length();
                return false;
            }
            position = close + closingSequence.length();
            return true;
        }

        boolean skipDollarQuoted(String tag) {
            position += tag.length();
            int close = text.indexOf(tag, position);
            if (close < 0) {
                position = text.length();
                return false;
            }
            position = close + tag.length();
            return true;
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
