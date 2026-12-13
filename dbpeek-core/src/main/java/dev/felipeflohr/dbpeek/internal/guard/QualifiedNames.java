package dev.felipeflohr.dbpeek.internal.guard;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class QualifiedNames {

    private QualifiedNames() {
    }

    static List<String> normalizedSegments(String qualifiedName) {
        List<String> normalized = new ArrayList<>();
        for (String segment : split(qualifiedName)) {
            normalized.add(decodeUnicodeEscapes(unquote(segment)).toLowerCase(Locale.ROOT));
        }
        return normalized;
    }

    static List<String> split(String qualifiedName) {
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

    static boolean endsWith(List<String> called, List<String> suffix) {
        int offset = called.size() - suffix.size();
        if (offset < 0) {
            return false;
        }
        for (int index = 0; index < suffix.size(); index++) {
            if (!called.get(offset + index).equals(suffix.get(index))) {
                return false;
            }
        }
        return true;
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
