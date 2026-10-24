package com.enn3developer.becom.logic.app;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * Plain data, as apps keep and send it (how phone apps work): nil, booleans, integers, floats, strings and tables of
 * those, in one encoding that BeCom OS's serializer writes byte for byte the same. What an app saves, what it sends
 * another app, and every round between the OS and the server travel in it, so nothing is lost between Lua and Java: an
 * integer stays an integer, a float a float, and a string the bytes it was.
 * <p>
 * In Java a value is {@code null}, {@link Boolean}, {@link Long}, {@link Double}, {@link String} (a Lua string that's
 * UTF-8) or {@link Bytes} (one that isn't), or a table: a {@code Map} whose keys are any of those but nil. A table is
 * written with its keys in one order (booleans, then numbers, then strings), so equal values are equal bytes.
 *
 * <pre>
 * n                nil         t, f            booleans
 * i-12;            integer     d + 8 bytes     float, IEEE 754 big-endian
 * s5:hello         string      { k v k v ... } table
 * </pre>
 */
public final class Values {

    /** How deep tables nest: deeper data is refused, so a reader's stack is never at the data's mercy. */
    public static final int MAX_DEPTH = 64;

    // NaN has many bit patterns; the encoding writes one.
    private static final long NAN_BITS = 0x7ff8000000000000L;

    private Values() {}

    /** A Lua string that isn't UTF-8, kept as its bytes. */
    public record Bytes(byte[] bytes) {

        @Override
        public boolean equals(Object o) {
            return o instanceof Bytes other && Arrays.equals(bytes, other.bytes);
        }

        @Override
        public int hashCode() {
            return Arrays.hashCode(bytes);
        }

        @Override
        public String toString() {
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }

    /** A value already encoded, written as it is: data passed along without being read. */
    public record Raw(byte[] encoded) {}

    /** Thrown for data that isn't plain, or bytes that aren't an encoding. */
    public static final class Malformed extends IllegalArgumentException {

        public Malformed(String message) {
            super(message);
        }
    }

    // region Writing

    /**
     * The encoding of {@code value}.
     *
     * @throws Malformed for anything that isn't plain data: another type, a table as a key, NaN as a key, a cycle, or
     *                   tables nested past {@link #MAX_DEPTH}
     */
    public static byte[] encode(Object value) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        write(out, value, new IdentityHashMap<>(), 0);
        return out.toByteArray();
    }

    private static void write(ByteArrayOutputStream out, Object value, IdentityHashMap<Object, Boolean> path,
        int depth) {
        switch (value) {
            case null -> out.write('n');
            case Boolean b -> out.write(b ? 't' : 'f');
            case Long l -> ascii(out, "i" + l + ";");
            case Integer i -> ascii(out, "i" + i + ";");
            case Double d -> {
                out.write('d');
                long bits = Double.isNaN(d) ? NAN_BITS : Double.doubleToRawLongBits(d);
                for (int shift = 56; shift >= 0; shift -= 8) out.write((int) (bits >>> shift));
            }
            case Float f -> write(out, (double) f, path, depth);
            case String s -> string(out, s.getBytes(StandardCharsets.UTF_8));
            case Bytes b -> string(out, b.bytes());
            case Raw r -> out.write(r.encoded(), 0, r.encoded().length);
            case Map<?, ?> table -> {
                if (depth >= MAX_DEPTH) throw new Malformed("tables nested more than " + MAX_DEPTH + " deep");
                if (path.put(table, Boolean.TRUE) != null) throw new Malformed("a table that holds itself");
                List<Map.Entry<Object, Object>> entries = new ArrayList<>(table.size());
                for (Map.Entry<?, ?> e : table.entrySet()) {
                    if (e.getValue() == null) continue;
                    entries.add(Map.entry(key(e.getKey()), e.getValue()));
                }
                entries.sort(Map.Entry.comparingByKey(KEYS));
                out.write('{');
                for (Map.Entry<Object, Object> e : entries) {
                    write(out, e.getKey(), path, depth + 1);
                    write(out, e.getValue(), path, depth + 1);
                }
                out.write('}');
                path.remove(table);
            }
            default -> throw new Malformed(
                "not plain data: " + value.getClass()
                    .getSimpleName());
        }
    }

    /** A key as Lua keeps it: a float with an integer's value is that integer. */
    private static Object key(Object key) {
        return switch (key) {
            case null -> throw new Malformed("nil as a key");
            case Integer i -> (long) i;
            case Float f -> key((double) f);
            case Double d when Double.isNaN(d) -> throw new Malformed("NaN as a key");
            case Double d when d == Math.rint(d) && d >= -0x1p63 && d < 0x1p63 -> (long) (double) d;
            case Boolean b -> b;
            case Long l -> l;
            case Double d -> d;
            case String s -> s;
            case Bytes b -> b;
            default -> throw new Malformed(
                "not a key: " + key.getClass()
                    .getSimpleName());
        };
    }

    private static void string(ByteArrayOutputStream out, byte[] bytes) {
        ascii(out, "s" + bytes.length + ":");
        out.write(bytes, 0, bytes.length);
    }

    private static void ascii(ByteArrayOutputStream out, String s) {
        for (int i = 0; i < s.length(); i++) out.write(s.charAt(i));
    }

    // Booleans, then numbers, then strings, as BeCom OS sorts them.
    private static final Comparator<Object> KEYS = (a, b) -> {
        int ra = rank(a), rb = rank(b);
        if (ra != rb) return Integer.compare(ra, rb);
        return switch (ra) {
            case 0 -> Boolean.compare((Boolean) a, (Boolean) b);
            case 1 -> numbers(a, b);
            default -> Arrays.compareUnsigned(utf8(a), utf8(b));
        };
    };

    private static int rank(Object key) {
        if (key instanceof Boolean) return 0;
        if (key instanceof Long || key instanceof Double) return 1;
        return 2;
    }

    /** Two numbers by value, exactly: a long and a double are compared as numbers, never through a rounded double. */
    private static int numbers(Object a, Object b) {
        if (a instanceof Long x && b instanceof Long y) return Long.compare(x, y);
        if (a instanceof Double x && b instanceof Double y) return Double.compare(x, y);
        if (a instanceof Long x) return -numbers(b, x);
        double d = (Double) a;
        long l = (Long) b;
        if (d >= 0x1p63) return 1;
        if (d < -0x1p63) return -1;
        double floor = Math.floor(d);
        int whole = Long.compare((long) floor, l);
        if (whole != 0) return whole;
        return d > floor ? 1 : 0;
    }

    private static byte[] utf8(Object key) {
        return key instanceof Bytes b ? b.bytes() : ((String) key).getBytes(StandardCharsets.UTF_8);
    }

    // endregion

    // region Copying

    /**
     * {@code data} as plain data, copied and unmodifiable: an {@code Integer} or a {@code Float} becomes a {@code Long}
     * or a {@code Double}, a {@code byte[]} a string, a {@code List} a sequence, and a table's keys what Lua makes
     * them; nil values in a table are left out, as Lua drops them. {@code adapt} first turns what isn't Java's plain
     * data into it, as an API's own value type does; it returns anything else as it is.
     *
     * @throws Malformed for anything {@link #encode} refuses, and for nil in a list, which would end a Lua sequence
     */
    public static Object copy(Object data, UnaryOperator<Object> adapt) {
        return copy(data, adapt, new IdentityHashMap<>(), 0);
    }

    private static Object copy(Object data, UnaryOperator<Object> adapt, IdentityHashMap<Object, Boolean> path,
        int depth) {
        Object value = adapt.apply(data);
        return switch (value) {
            case null -> null;
            case Boolean b -> b;
            case Long l -> l;
            case Integer i -> (long) i;
            case Short h -> (long) h;
            case Byte b -> (long) b;
            case Double d -> d;
            case Float f -> (double) f;
            case String s -> s;
            case Bytes b -> b;
            case byte[] bytes -> text(bytes.clone());
            case Map<?, ?> table -> {
                enter(table, path, depth);
                Map<Object, Object> out = new LinkedHashMap<>();
                for (Map.Entry<?, ?> e : table.entrySet()) {
                    Object v = copy(e.getValue(), adapt, path, depth + 1);
                    if (v == null) continue;
                    Object k = copy(e.getKey(), adapt, path, depth + 1);
                    if (k instanceof Map<?, ?>) throw new Malformed("a table as a key");
                    out.put(key(k), v);
                }
                path.remove(table);
                yield Collections.unmodifiableMap(out);
            }
            case List<?> list -> {
                enter(list, path, depth);
                Map<Object, Object> out = new LinkedHashMap<>();
                for (Object item : list) {
                    Object v = copy(item, adapt, path, depth + 1);
                    if (v == null) throw new Malformed("nil in a list: it would end the sequence");
                    out.put((long) out.size() + 1, v);
                }
                path.remove(list);
                yield Collections.unmodifiableMap(out);
            }
            default -> throw new Malformed(
                "not plain data: " + value.getClass()
                    .getSimpleName());
        };
    }

    private static void enter(Object table, IdentityHashMap<Object, Boolean> path, int depth) {
        if (depth >= MAX_DEPTH) throw new Malformed("tables nested more than " + MAX_DEPTH + " deep");
        if (path.put(table, Boolean.TRUE) != null) throw new Malformed("a table that holds itself");
    }

    // endregion

    // region Reading

    /**
     * The value {@code bytes} encode.
     *
     * @throws Malformed when they aren't exactly one encoded value
     */
    public static Object decode(byte[] bytes) {
        Reader reader = new Reader(bytes);
        Object value = reader.value(0);
        if (reader.at != bytes.length) throw new Malformed("bytes after the value, at " + reader.at);
        return value;
    }

    private static final class Reader {

        final byte[] in;
        int at;

        Reader(byte[] in) {
            this.in = in;
        }

        Object value(int depth) {
            byte tag = next();
            return switch (tag) {
                case 'n' -> null;
                case 't' -> Boolean.TRUE;
                case 'f' -> Boolean.FALSE;
                case 'i' -> integer();
                case 'd' -> {
                    long bits = 0;
                    for (int i = 0; i < 8; i++) bits = bits << 8 | (next() & 0xff);
                    yield Double.longBitsToDouble(bits);
                }
                case 's' -> string();
                case '{' -> table(depth);
                default -> throw new Malformed("unknown tag " + (char) tag + " at " + (at - 1));
            };
        }

        private Long integer() {
            int start = at;
            while (at < in.length && in[at] != ';') at++;
            if (at >= in.length) throw new Malformed("an integer with no end, at " + start);
            String digits = new String(in, start, at - start, StandardCharsets.US_ASCII);
            at++;
            try {
                return Long.parseLong(digits);
            } catch (NumberFormatException e) {
                throw new Malformed("not an integer: " + digits);
            }
        }

        private Object string() {
            int start = at;
            long length = 0;
            while (true) {
                byte c = next();
                if (c == ':' && at - 1 > start) break;
                if (c < '0' || c > '9') throw new Malformed("a bad string length at " + start);
                length = length * 10 + (c - '0');
                if (length > in.length) throw new Malformed("a string past the end, at " + start);
            }
            if (at + length > in.length) throw new Malformed("a string past the end, at " + start);
            byte[] bytes = Arrays.copyOfRange(in, at, at + (int) length);
            at += (int) length;
            return text(bytes);
        }

        private Map<Object, Object> table(int depth) {
            if (depth >= MAX_DEPTH) throw new Malformed("tables nested more than " + MAX_DEPTH + " deep");
            Map<Object, Object> table = new LinkedHashMap<>();
            while (true) {
                if (at >= in.length) throw new Malformed("a table with no end");
                if (in[at] == '}') {
                    at++;
                    return table;
                }
                Object key = value(depth + 1);
                Object value = value(depth + 1);
                if (key instanceof Map<?, ?>) throw new Malformed("a table as a key, before " + at);
                table.put(key(key), value);
            }
        }

        private byte next() {
            if (at >= in.length) throw new Malformed("the value ends too soon");
            return in[at++];
        }
    }

    /**
     * A table's values at 1, 2, 3... up to the first missing one, as Lua's {@code ipairs} reads them; empty for
     * anything but a table.
     */
    public static List<Object> list(Object table) {
        if (!(table instanceof Map<?, ?>t)) return List.of();
        List<Object> out = new ArrayList<>();
        for (long i = 1; t.containsKey(i); i++) out.add(t.get(i));
        return out;
    }

    /** {@code items} as a Lua sequence: a table keyed 1, 2, 3... */
    public static Map<Object, Object> sequence(List<?> items) {
        Map<Object, Object> t = new LinkedHashMap<>();
        for (Object item : items) t.put((long) t.size() + 1, item);
        return t;
    }

    /** A Lua string as Java has it: a {@code String} when it's UTF-8, else its bytes. */
    public static Object text(byte[] bytes) {
        try {
            CharBuffer chars = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes));
            return chars.toString();
        } catch (CharacterCodingException e) {
            return new Bytes(bytes);
        }
    }

    // endregion
}
