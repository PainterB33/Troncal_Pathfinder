package com.troncalpathfinder.importer;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class JsonParser {
    private final String source;
    private int position;

    private JsonParser(String source) {
        this.source = source;
    }

    static Object parse(String source) throws IOException {
        JsonParser parser = new JsonParser(source);
        Object value = parser.readValue();
        parser.skipWhitespace();
        if (parser.position != source.length()) {
            throw parser.error("Unexpected content after JSON value");
        }
        return value;
    }

    private Object readValue() throws IOException {
        skipWhitespace();
        if (position >= source.length()) {
            throw error("Expected a JSON value");
        }

        return switch (source.charAt(position)) {
            case '{' -> readObject();
            case '[' -> readArray();
            case '"' -> readString();
            case 't' -> readLiteral("true", Boolean.TRUE);
            case 'f' -> readLiteral("false", Boolean.FALSE);
            case 'n' -> readLiteral("null", null);
            default -> readNumber();
        };
    }

    private Map<String, Object> readObject() throws IOException {
        position++;
        skipWhitespace();
        Map<String, Object> object = new LinkedHashMap<>();
        if (consume('}')) {
            return object;
        }

        while (true) {
            skipWhitespace();
            if (position >= source.length() || source.charAt(position) != '"') {
                throw error("Expected an object key");
            }
            String key = readString();
            skipWhitespace();
            expect(':');
            Object value = readValue();
            if (object.containsKey(key)) {
                throw error("Duplicate object key: " + key);
            }
            object.put(key, value);
            skipWhitespace();
            if (consume('}')) {
                return object;
            }
            expect(',');
        }
    }

    private List<Object> readArray() throws IOException {
        position++;
        skipWhitespace();
        List<Object> array = new ArrayList<>();
        if (consume(']')) {
            return array;
        }

        while (true) {
            array.add(readValue());
            skipWhitespace();
            if (consume(']')) {
                return array;
            }
            expect(',');
        }
    }

    private String readString() throws IOException {
        expect('"');
        StringBuilder value = new StringBuilder();
        while (position < source.length()) {
            char current = source.charAt(position++);
            if (current == '"') {
                return value.toString();
            }
            if (current < 0x20) {
                throw error("Unescaped control character in JSON string");
            }
            if (current != '\\') {
                value.append(current);
                continue;
            }
            if (position >= source.length()) {
                throw error("Unterminated JSON escape");
            }
            char escaped = source.charAt(position++);
            switch (escaped) {
                case '"', '\\', '/' -> value.append(escaped);
                case 'b' -> value.append('\b');
                case 'f' -> value.append('\f');
                case 'n' -> value.append('\n');
                case 'r' -> value.append('\r');
                case 't' -> value.append('\t');
                case 'u' -> value.append(readUnicodeEscape());
                default -> throw error("Invalid JSON escape");
            }
        }
        throw error("Unterminated JSON string");
    }

    private char readUnicodeEscape() throws IOException {
        if (position + 4 > source.length()) {
            throw error("Incomplete Unicode escape");
        }
        int value = 0;
        for (int i = 0; i < 4; i++) {
            int digit = hexValue(source.charAt(position++));
            if (digit < 0) {
                throw error("Invalid Unicode escape");
            }
            value = (value << 4) | digit;
        }
        return (char) value;
    }

    private Object readLiteral(String literal, Object value) throws IOException {
        if (!source.startsWith(literal, position)) {
            throw error("Invalid JSON literal");
        }
        position += literal.length();
        return value;
    }

    private BigDecimal readNumber() throws IOException {
        int start = position;
        consume('-');
        if (consume('0')) {
            if (position < source.length() && isDigit(source.charAt(position))) {
                throw error("Leading zero in JSON number");
            }
        } else {
            readDigits(true);
        }
        if (consume('.')) {
            readDigits(true);
        }
        if (consume('e') || consume('E')) {
            if (!consume('+')) {
                consume('-');
            }
            readDigits(true);
        }
        try {
            return new BigDecimal(source.substring(start, position));
        } catch (NumberFormatException exception) {
            throw error("Invalid JSON number");
        }
    }

    private void readDigits(boolean required) throws IOException {
        int start = position;
        while (position < source.length() && isDigit(source.charAt(position))) {
            position++;
        }
        if (required && start == position) {
            throw error("Expected a digit in JSON number");
        }
    }

    private void expect(char expected) throws IOException {
        skipWhitespace();
        if (!consume(expected)) {
            throw error("Expected '" + expected + "'");
        }
    }

    private boolean consume(char expected) {
        if (position < source.length() && source.charAt(position) == expected) {
            position++;
            return true;
        }
        return false;
    }

    private static boolean isDigit(char value) {
        return value >= '0' && value <= '9';
    }

    private static int hexValue(char value) {
        if (value >= '0' && value <= '9') {
            return value - '0';
        }
        if (value >= 'a' && value <= 'f') {
            return value - 'a' + 10;
        }
        if (value >= 'A' && value <= 'F') {
            return value - 'A' + 10;
        }
        return -1;
    }

    private void skipWhitespace() {
        while (position < source.length()) {
            char current = source.charAt(position);
            if (current != ' ' && current != '\t' && current != '\r' && current != '\n') {
                return;
            }
            position++;
        }
    }

    private IOException error(String message) {
        return new IOException(message + " at JSON offset " + position);
    }
}
