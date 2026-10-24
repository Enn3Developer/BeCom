package com.enn3developer.becom.logic.app;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Reads a Lua app's manifest without running it (how phone apps work): the literal table of the {@code becom.app}
 * call that opens its main.lua. The server has no Lua of its own, so the store, the install prompt and the permission
 * screen read the manifest here. Only literals count: strings, numbers (hex included), booleans, and tables of those;
 * anything else is refused, naming the line.
 */
final class LuaLiteral {

    /** A manifest that can't be read, with the line it's on. */
    static final class Refused extends IllegalArgumentException {

        Refused(int line, String why) {
            super("main.lua:" + line + ": " + why);
        }
    }

    private final String s;
    private int at;
    private int line = 1;

    private LuaLiteral(String source) {
        this.s = source;
    }

    /** A manifest's table, and the line each of its fields is on. */
    record Manifest(Map<Object, Object> table, Map<Object, Integer> lines) {}

    /**
     * The table of the {@code local app = becom.app { ... }} (or {@code becom.app({ ... })}) that must be the source's
     * first statement, as plain data: string keys, Long and Double numbers, Strings, Booleans and nested tables, with
     * a table's positional values under 1, 2, 3...
     *
     * @throws Refused when the first statement isn't that call, or its table isn't a literal
     */
    static Manifest manifest(String source) {
        LuaLiteral reader = new LuaLiteral(source);
        reader.space();
        if (!reader.word("local")) throw reader.refused("the first statement must be: local app = becom.app { ... }");
        reader.space();
        if (reader.name() == null) throw reader.refused("local what? It must be: local app = becom.app { ... }");
        reader.space();
        reader.expect('=', "the first statement must be: local app = becom.app { ... }");
        reader.space();
        if (!reader.word("becom")) throw reader.refused("the first statement must be: local app = becom.app { ... }");
        reader.space();
        reader.expect('.', "the first statement must be: local app = becom.app { ... }");
        reader.space();
        if (!reader.word("app")) throw reader.refused("the first statement must be: local app = becom.app { ... }");
        reader.space();
        boolean paren = reader.peek() == '(';
        if (paren) {
            reader.at++;
            reader.space();
        }
        if (reader.peek() != '{') throw reader.refused("becom.app takes a table: becom.app { ... }");
        Map<Object, Integer> lines = new LinkedHashMap<>();
        Map<Object, Object> table = reader.table(0, lines);
        if (paren) {
            reader.space();
            reader.expect(')', "a ) to close becom.app(");
        }
        return new Manifest(table, lines);
    }

    private Refused refused(String why) {
        return new Refused(line, why);
    }

    // region Lexing

    private char peek() {
        return at < s.length() ? s.charAt(at) : '\0';
    }

    private char next() {
        char c = s.charAt(at++);
        if (c == '\n') line++;
        return c;
    }

    private void expect(char c, String why) {
        if (peek() != c) throw refused(why);
        next();
    }

    /** Skips whitespace and comments. */
    private void space() {
        while (at < s.length()) {
            char c = peek();
            if (c == ' ' || c == '\t' || c == '\r' || c == '\n') {
                next();
            } else if (s.startsWith("--", at)) {
                at += 2;
                int level = longBracket();
                if (level >= 0) {
                    longString(level, "a comment");
                } else {
                    while (at < s.length() && peek() != '\n') at++;
                }
            } else {
                return;
            }
        }
    }

    /** At "[[" or "[==[": its level, having read it; -1, reading nothing, when it's not one. */
    private int longBracket() {
        if (peek() != '[') return -1;
        int i = at + 1;
        int level = 0;
        while (i < s.length() && s.charAt(i) == '=') {
            level++;
            i++;
        }
        if (i >= s.length() || s.charAt(i) != '[') return -1;
        at = i + 1;
        return level;
    }

    private String longString(int level, String what) {
        String close = "]" + "=".repeat(level) + "]";
        int end = s.indexOf(close, at);
        if (end < 0) throw refused(what + " that never ends");
        // A newline right after the opening bracket isn't part of the string.
        int start = at;
        if (start < end && s.charAt(start) == '\r') start++;
        if (start < end && s.charAt(start) == '\n') start++;
        String text = s.substring(start, end);
        while (at < end + close.length()) next();
        return text;
    }

    private boolean word(String w) {
        if (!s.startsWith(w, at)) return false;
        int end = at + w.length();
        if (end < s.length() && identifier(s.charAt(end))) return false;
        at = end;
        return true;
    }

    private String name() {
        int start = at;
        if (at >= s.length() || !(Character.isLetter(peek()) || peek() == '_') || peek() > 127) return null;
        while (at < s.length() && identifier(peek())) at++;
        return s.substring(start, at);
    }

    private static boolean identifier(char c) {
        return c < 128 && (Character.isLetterOrDigit(c) || c == '_');
    }

    // endregion

    // region Values

    private static final int MAX_DEPTH = 8;

    /** {@code lines}, when given, gets the line of each field. */
    private Map<Object, Object> table(int depth, Map<Object, Integer> lines) {
        if (depth >= MAX_DEPTH) throw refused("tables nested too deep");
        expect('{', "a table here");
        Map<Object, Object> table = new LinkedHashMap<>();
        long position = 0;
        while (true) {
            space();
            if (peek() == '}') {
                next();
                return table;
            }
            int fieldLine = line;
            Object key;
            Object value;
            if (peek() == '[' && longBracket() < 0) {
                next();
                space();
                key = value(depth);
                space();
                expect(']', "a ] after the key");
                space();
                expect('=', "an = after [key]");
                space();
                value = value(depth);
            } else {
                int mark = at;
                int markLine = line;
                String name = name();
                space();
                if (name != null && peek() == '=' && !s.startsWith("==", at)) {
                    next();
                    space();
                    key = name;
                    value = value(depth);
                } else {
                    at = mark;
                    line = markLine;
                    key = ++position;
                    value = value(depth);
                }
            }
            if (table.put(key, value) != null) throw new Refused(fieldLine, "'" + key + "' is there twice");
            if (lines != null) lines.put(key, fieldLine);
            space();
            if (peek() == ',' || peek() == ';') {
                next();
            } else if (peek() != '}') {
                throw refused("a , or } here: only literals go in the manifest");
            }
        }
    }

    private Object value(int depth) {
        char c = peek();
        if (c == '{') return table(depth + 1, null);
        if (c == '"' || c == '\'') return quoted();
        if (c == '[') {
            int level = longBracket();
            if (level >= 0) return longString(level, "a string");
        }
        if (c == '-' || c == '.' || Character.isDigit(c)) return number();
        if (word("true")) return Boolean.TRUE;
        if (word("false")) return Boolean.FALSE;
        if (word("nil")) throw refused("nil isn't a value the manifest can hold");
        throw refused("only literals go in the manifest: strings, numbers, booleans and tables of those");
    }

    private Object number() {
        int start = at;
        boolean negative = false;
        if (peek() == '-') {
            negative = true;
            at++;
            if (s.startsWith("--", start)) throw refused("a number here");
            space();
        }
        int digits = at;
        while (at < s.length() && (identifier(peek()) || peek() == '.'
            || (peek() == '-' || peek() == '+') && (s.charAt(at - 1) == 'e' || s.charAt(at - 1) == 'E'
                || s.charAt(at - 1) == 'p'
                || s.charAt(at - 1) == 'P')))
            at++;
        String text = s.substring(digits, at);
        try {
            if (text.startsWith("0x") || text.startsWith("0X")) {
                String hex = text.substring(2);
                if (hex.contains(".") || hex.contains("p") || hex.contains("P")) {
                    double d = Double.parseDouble("0x" + (hex.contains("p") || hex.contains("P") ? hex : hex + "p0"));
                    return negative ? -d : d;
                }
                long l = Long.parseUnsignedLong(hex, 16);
                return negative ? -l : l;
            }
            if (text.contains(".") || text.contains("e") || text.contains("E")) {
                double d = Double.parseDouble(text);
                return negative ? -d : d;
            }
            long l = Long.parseLong(text);
            return negative ? -l : l;
        } catch (NumberFormatException e) {
            at = start;
            throw refused("'" + s.substring(start, Math.min(s.length(), start + 16)) + "' isn't a number");
        }
    }

    private String quoted() {
        char quote = next();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        // Plain characters go in a run at a time, so a character in two UTF-16 halves stays whole.
        int run = at;
        while (true) {
            if (at >= s.length()) throw refused("a string that never ends");
            char c = peek();
            if (c == quote || c == '\\' || c == '\n') {
                out.writeBytes(
                    s.substring(run, at)
                        .getBytes(StandardCharsets.UTF_8));
            }
            if (c == '\n') throw refused("a string that runs past the end of its line");
            next();
            if (c == quote) break;
            if (c != '\\') continue;
            if (at >= s.length()) throw refused("a string that never ends");
            escape(next(), out);
            run = at;
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private void escape(char e, ByteArrayOutputStream out) {
        switch (e) {
            case 'n' -> out.write('\n');
            case 't' -> out.write('\t');
            case 'r' -> out.write('\r');
            case 'a' -> out.write(7);
            case 'b' -> out.write('\b');
            case 'f' -> out.write('\f');
            case 'v' -> out.write(11);
            case '\\', '"', '\'' -> out.write(e);
            case '\n' -> out.write('\n');
            case 'z' -> {
                while (at < s.length() && Character.isWhitespace(peek())) next();
            }
            case 'x' -> {
                if (at + 2 > s.length()) throw refused("\\x needs two hex digits");
                try {
                    out.write(Integer.parseInt(s.substring(at, at + 2), 16));
                } catch (NumberFormatException ex) {
                    throw refused("\\x needs two hex digits");
                }
                at += 2;
            }
            case 'u' -> {
                int close = s.indexOf('}', at);
                if (peek() != '{' || close < 0) throw refused("\\u needs {hex digits}");
                try {
                    out.writeBytes(
                        new String(Character.toChars(Integer.parseInt(s.substring(at + 1, close), 16)))
                            .getBytes(StandardCharsets.UTF_8));
                } catch (IllegalArgumentException ex) {
                    throw refused("\\u needs {hex digits} of a character");
                }
                at = close + 1;
            }
            default -> {
                if (!Character.isDigit(e)) throw refused("\\" + e + " isn't an escape Lua knows");
                int value = e - '0';
                for (int i = 0; i < 2 && Character.isDigit(peek()); i++) value = value * 10 + (next() - '0');
                if (value > 255) throw refused("\\" + value + " is past a byte");
                out.write(value);
            }
        }
    }

    // endregion
}
