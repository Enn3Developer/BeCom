package com.enn3developer.becom.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.enn3developer.becom.logic.app.Values;

/**
 * Plain data (docs/app-api.md §4.1, §4.5): nil, a boolean, an integer, a float, a string, or a table of those. It is
 * what Lua apps keep and send, in the same encoding, so a value a Lua app sent reads here exactly as it was sent: an
 * integer stays an integer and a float a float. Immutable.
 * <p>
 * Values are equal when they hold the same data. An integer and a float are never equal, as their encodings differ.
 */
public final class Value {

    public static final Value NIL = new Value(null);

    // null, Boolean, Long, Double, String, a byte string, or an unmodifiable table: plain data, as Values has it.
    private final Object plain;

    private Value(Object plain) {
        this.plain = plain;
    }

    /** Data that isn't the shape something asked for: a codec decoding it, or a read of it as what it isn't. */
    public static final class Mismatch extends IllegalArgumentException {

        public Mismatch(String message) {
            super(message);
        }

        /** This mismatch, found at {@code field} of what's being read. */
        public Mismatch at(String field) {
            return new Mismatch(field + ": " + getMessage());
        }
    }

    // region Making values

    /**
     * {@code data} as a value: null, a {@code Boolean}, any boxed integer or float, a {@code String}, a {@code byte[]}
     * (a string of those bytes), a {@code List} (a table keyed 1, 2, 3...), a {@code Map}, or a {@code Value}, nested
     * as deep as 64. A table's nil values are left out, as Lua drops them.
     *
     * @throws IllegalArgumentException for anything else, a table that holds itself, or nil in a list
     */
    public static Value of(Object data) {
        if (data instanceof Value v) return v;
        Object plain = Values.copy(data, o -> o instanceof Value v ? v.plain : o);
        return plain == null ? NIL : new Value(plain);
    }

    /**
     * A table of {@code keysAndValues}: a key, its value, the next key...
     *
     * <pre>
     * Value.table("heat", 840, "max", 1000)
     * </pre>
     *
     * @throws IllegalArgumentException for an odd count, or anything {@link #of} refuses
     */
    public static Value table(Object... keysAndValues) {
        if (keysAndValues.length % 2 != 0)
            throw new IllegalArgumentException("a table takes keys and values in pairs, not " + keysAndValues.length);
        Map<Object, Object> t = new LinkedHashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            if (keysAndValues[i] == null) throw new IllegalArgumentException("nil as a key, at " + (i + 1));
            t.put(keysAndValues[i], keysAndValues[i + 1]);
        }
        return of(t);
    }

    /** A table of {@code items} keyed 1, 2, 3..., as Lua's {@code {a, b, c}}. */
    public static Value list(Object... items) {
        return of(List.of(items));
    }

    /** The value {@code bytes} encode, in BeCom's encoding: what {@link #bytes()} wrote, here or in Lua. */
    public static Value fromBytes(byte[] bytes) {
        try {
            return of(Values.decode(bytes));
        } catch (Values.Malformed e) {
            throw new Mismatch("not a value's encoding: " + e.getMessage());
        }
    }

    // endregion

    // region What it is

    public boolean isNil() {
        return plain == null;
    }

    public boolean isBoolean() {
        return plain instanceof Boolean;
    }

    /** Whether it's a number, an integer or a float. */
    public boolean isNumber() {
        return plain instanceof Long || plain instanceof Double;
    }

    /** Whether it's an integer, as Lua's {@code math.type} says: a float with a whole value isn't one. */
    public boolean isInteger() {
        return plain instanceof Long;
    }

    public boolean isString() {
        return plain instanceof String || plain instanceof Values.Bytes;
    }

    public boolean isTable() {
        return plain instanceof Map<?, ?>;
    }

    // endregion

    // region Reading it

    /** @throws Mismatch when it isn't a boolean */
    public boolean asBoolean() {
        if (plain instanceof Boolean b) return b;
        throw mismatch("a boolean");
    }

    /**
     * It as a {@code long}: an integer, or a float with a whole value in range, as Lua's {@code math.tointeger} reads
     * one.
     *
     * @throws Mismatch for anything else
     */
    public long asLong() {
        if (plain instanceof Long l) return l;
        if (plain instanceof Double d && d == Math.rint(d) && d >= -0x1p63 && d < 0x1p63) return (long) (double) d;
        throw mismatch("an integer");
    }

    /** @throws Mismatch when it isn't a number */
    public double asDouble() {
        if (plain instanceof Long l) return l;
        if (plain instanceof Double d) return d;
        throw mismatch("a number");
    }

    /**
     * It as text. A Lua string that isn't UTF-8 reads with its bad bytes replaced, as {@link #asBytes()} keeps them.
     *
     * @throws Mismatch when it isn't a string
     */
    public String asString() {
        if (plain instanceof String s) return s;
        if (plain instanceof Values.Bytes b) return b.toString();
        throw mismatch("a string");
    }

    /** The string's bytes, as Lua has them. @throws Mismatch when it isn't a string */
    public byte[] asBytes() {
        if (plain instanceof String s) return s.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if (plain instanceof Values.Bytes b) return b.bytes()
            .clone();
        throw mismatch("a string");
    }

    /** The table's value at {@code key}; nil when it has none. @throws Mismatch when this isn't a table */
    public Value get(String key) {
        return wrap(table().get(key));
    }

    /** The table's value at index {@code i}, as Lua's {@code t[i]}; nil when it has none. */
    public Value get(long i) {
        return wrap(table().get(i));
    }

    public boolean getBoolean(String key) {
        try {
            return get(key).asBoolean();
        } catch (Mismatch e) {
            throw e.at(key);
        }
    }

    public long getLong(String key) {
        try {
            return get(key).asLong();
        } catch (Mismatch e) {
            throw e.at(key);
        }
    }

    public double getDouble(String key) {
        try {
            return get(key).asDouble();
        } catch (Mismatch e) {
            throw e.at(key);
        }
    }

    public String getString(String key) {
        try {
            return get(key).asString();
        } catch (Mismatch e) {
            throw e.at(key);
        }
    }

    /** The table's values at 1, 2, 3... up to the first missing one, as Lua's {@code ipairs} reads them. */
    public List<Value> list() {
        Map<?, ?> t = table();
        List<Value> out = new ArrayList<>();
        for (long i = 1; t.containsKey(i); i++) out.add(wrap(t.get(i)));
        return Collections.unmodifiableList(out);
    }

    /** The table's values under string keys. */
    public Map<String, Value> fields() {
        Map<String, Value> out = new LinkedHashMap<>();
        for (Map.Entry<?, ?> e : table().entrySet()) if (e.getKey() instanceof String k) out.put(k, wrap(e.getValue()));
        return Collections.unmodifiableMap(out);
    }

    /** How many entries the table has, of every key. @throws Mismatch when this isn't a table */
    public int size() {
        return table().size();
    }

    // endregion

    // region For runtimes

    /**
     * It as BeCom's runtimes keep plain data: null, a {@code Boolean}, a {@code Long}, a {@code Double}, a
     * {@code String}, a byte string, or an unmodifiable {@code Map}. Apps read values through the methods above.
     */
    public Object plain() {
        return plain;
    }

    /** It in BeCom's encoding, which BeCom OS's serializer writes byte for byte the same. */
    public byte[] bytes() {
        return Values.encode(plain);
    }

    // endregion

    private Map<?, ?> table() {
        if (plain instanceof Map<?, ?>t) return t;
        throw mismatch("a table");
    }

    private static Value wrap(Object plain) {
        return plain == null ? NIL : new Value(plain);
    }

    private Mismatch mismatch(String wanted) {
        return new Mismatch(wanted + ", not " + kind());
    }

    /** What it is, in words, as errors name it. */
    String kind() {
        return switch (plain) {
            case null -> "nil";
            case Boolean b -> "a boolean";
            case Long l -> "an integer";
            case Double d -> "a float";
            case Map<?, ?> m -> "a table";
            default -> "a string";
        };
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Value v && java.util.Objects.equals(plain, v.plain);
    }

    @Override
    public int hashCode() {
        return java.util.Objects.hashCode(plain);
    }

    /** It as Lua would write it, for logs: {@code {count = 3, note = "hi"}}. */
    @Override
    public String toString() {
        StringBuilder out = new StringBuilder();
        write(out, plain);
        return out.toString();
    }

    private static void write(StringBuilder out, Object v) {
        switch (v) {
            case null -> out.append("nil");
            case String s -> out.append('"')
                .append(
                    s.replace("\\", "\\\\")
                        .replace("\"", "\\\""))
                .append('"');
            case Values.Bytes b -> write(out, b.toString());
            case Map<?, ?> t -> {
                out.append('{');
                boolean first = true;
                long next = 1;
                for (Map.Entry<?, ?> e : t.entrySet()) {
                    if (!first) out.append(", ");
                    first = false;
                    if (Long.valueOf(next)
                        .equals(e.getKey())) {
                        next++;
                    } else if (e.getKey() instanceof String k && k.matches("[A-Za-z_][A-Za-z0-9_]*")) {
                        out.append(k)
                            .append(" = ");
                    } else {
                        out.append('[');
                        write(out, e.getKey());
                        out.append("] = ");
                    }
                    write(out, e.getValue());
                }
                out.append('}');
            }
            default -> out.append(v);
        }
    }
}
