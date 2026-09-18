package dev.felipeflohr.dbpeek.internal.guard;

import java.util.Locale;
import java.util.Optional;

final class SqlScanner {

    LexicalScan scan(String sql) {
        Cursor cursor = new Cursor(sql);
        Optional<String> firstKeyword = Optional.empty();
        boolean separatorFound = false;
        boolean codeSeen = false;

        while (cursor.hasMore()) {
            if (cursor.at("--")) {
                cursor.skipLineComment();
            } else if (cursor.at("/*")) {
                cursor.skipBlockComment();
            } else if (cursor.atQuote()) {
                cursor.skipQuoted();
                codeSeen = true;
            } else if (cursor.at(";")) {
                separatorFound = true;
                cursor.advance(1);
            } else if (cursor.atWhitespace() || (!codeSeen && cursor.at("("))) {
                cursor.advance(1);
            } else if (!codeSeen && cursor.atLetter()) {
                firstKeyword = Optional.of(cursor.readWord());
                codeSeen = true;
            } else {
                codeSeen = true;
                cursor.advance(1);
            }
        }
        return new LexicalScan(firstKeyword, separatorFound, codeSeen);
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
            int end = text.indexOf('\n', position);
            position = end < 0 ? text.length() : end + 1;
        }

        void skipBlockComment() {
            int end = text.indexOf("*/", position + 2);
            position = end < 0 ? text.length() : end + 2;
        }

        void skipQuoted() {
            char quote = text.charAt(position);
            position++;
            while (hasMore()) {
                if (text.charAt(position) != quote) {
                    position++;
                } else if (text.startsWith(String.valueOf(quote), position + 1)) {
                    position += 2;
                } else {
                    position++;
                    return;
                }
            }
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
