package dev.ndh.survival.core.audit;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Serializador y analizador JSON mínimo para las entradas de auditoría.
 * Solo cubre objetos planos con cadenas, números, booleanos, {@code null} y
 * objetos anidados, que es exactamente el formato que escribe el plugin.
 */
final class Json {

    private final String text;
    private int position;

    private Json(String text) {
        this.text = text;
    }

    static Map<String, Object> parseObject(String text) {
        Json parser = new Json(text);
        parser.skipWhitespace();
        Map<String, Object> value = parser.readObject();
        parser.skipWhitespace();
        if (parser.position != text.length()) {
            throw new IllegalArgumentException("Contenido extra tras el objeto JSON");
        }
        return value;
    }

    static String quote(String value) {
        StringBuilder builder = new StringBuilder(value.length() + 2);
        builder.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> builder.append("\\\"");
                case '\\' -> builder.append("\\\\");
                case '\b' -> builder.append("\\b");
                case '\f' -> builder.append("\\f");
                case '\n' -> builder.append("\\n");
                case '\r' -> builder.append("\\r");
                case '\t' -> builder.append("\\t");
                default -> {
                    if (c < 0x20) {
                        builder.append(String.format("\\u%04x", (int) c));
                    } else {
                        builder.append(c);
                    }
                }
            }
        }
        return builder.append('"').toString();
    }

    private Map<String, Object> readObject() {
        expect('{');
        Map<String, Object> map = new LinkedHashMap<>();
        skipWhitespace();
        if (peek() == '}') {
            position++;
            return map;
        }
        while (true) {
            skipWhitespace();
            String key = readString();
            skipWhitespace();
            expect(':');
            skipWhitespace();
            map.put(key, readValue());
            skipWhitespace();
            char separator = next();
            if (separator == '}') {
                return map;
            }
            if (separator != ',') {
                throw error("Se esperaba ',' o '}'");
            }
        }
    }

    private Object readValue() {
        skipWhitespace();
        return switch (peek()) {
            case '"' -> readString();
            case '{' -> readObject();
            case '[' -> {
                skipArray();
                yield List.of();
            }
            case 't' -> {
                expectWord("true");
                yield Boolean.TRUE;
            }
            case 'f' -> {
                expectWord("false");
                yield Boolean.FALSE;
            }
            case 'n' -> {
                expectWord("null");
                yield null;
            }
            default -> readNumber();
        };
    }

    private String readString() {
        expect('"');
        StringBuilder builder = new StringBuilder();
        while (true) {
            char c = next();
            if (c == '"') {
                return builder.toString();
            }
            if (c != '\\') {
                builder.append(c);
                continue;
            }
            char escaped = next();
            switch (escaped) {
                case '"' -> builder.append('"');
                case '\\' -> builder.append('\\');
                case '/' -> builder.append('/');
                case 'b' -> builder.append('\b');
                case 'f' -> builder.append('\f');
                case 'n' -> builder.append('\n');
                case 'r' -> builder.append('\r');
                case 't' -> builder.append('\t');
                case 'u' -> {
                    if (position + 4 > text.length()) {
                        throw error("Secuencia unicode incompleta");
                    }
                    builder.append((char) Integer.parseInt(text.substring(position, position + 4), 16));
                    position += 4;
                }
                default -> throw error("Escape desconocido: \\" + escaped);
            }
        }
    }

    private Number readNumber() {
        int start = position;
        while (position < text.length()) {
            char c = text.charAt(position);
            if (c == ',' || c == '}' || c == ']' || Character.isWhitespace(c)) {
                break;
            }
            position++;
        }
        if (start == position) {
            throw error("Número vacío");
        }
        String raw = text.substring(start, position);
        if (raw.contains(".") || raw.contains("e") || raw.contains("E")) {
            return Double.parseDouble(raw);
        }
        return Long.parseLong(raw);
    }

    private void skipArray() {
        expect('[');
        int depth = 1;
        while (depth > 0) {
            char c = next();
            if (c == '[') {
                depth++;
            } else if (c == ']') {
                depth--;
            } else if (c == '"') {
                position--;
                readString();
            }
        }
    }

    private void expectWord(String word) {
        if (!text.startsWith(word, position)) {
            throw error("Se esperaba '" + word + "'");
        }
        position += word.length();
    }

    private void expect(char expected) {
        char actual = next();
        if (actual != expected) {
            throw error("Se esperaba '" + expected + "'");
        }
    }

    private char peek() {
        if (position >= text.length()) {
            throw error("Fin de JSON inesperado");
        }
        return text.charAt(position);
    }

    private char next() {
        char c = peek();
        position++;
        return c;
    }

    private void skipWhitespace() {
        while (position < text.length() && Character.isWhitespace(text.charAt(position))) {
            position++;
        }
    }

    private IllegalArgumentException error(String message) {
        return new IllegalArgumentException(message + " en la posición " + position);
    }
}
