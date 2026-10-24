package com.enn3developer.becom.logic.app;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * The encoding plain data travels in (Values' doc). The expected bytes are worked out by hand from the format; the OS's
 * serializer is held to the same bytes in src/test/lua/serial_test.lua, which is what keeps the two in step.
 */
class ValuesTest {

    private static byte[] ascii(String s) {
        return s.getBytes(StandardCharsets.ISO_8859_1);
    }

    /** {@code text} with {@code \}{@code xNN} escapes for the bytes that aren't printable. */
    private static byte[] bytes(Object... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (Object part : parts) {
            if (part instanceof String s) out.writeBytes(ascii(s));
            else for (int b : (int[]) part) out.write(b);
        }
        return out.toByteArray();
    }

    private static Map<Object, Object> table(Object... keysAndValues) {
        Map<Object, Object> t = new LinkedHashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) t.put(keysAndValues[i], keysAndValues[i + 1]);
        return t;
    }

    @Test
    void nil_and_booleans_are_one_byte_each() {
        assertArrayEquals(ascii("n"), Values.encode(null));
        assertArrayEquals(ascii("t"), Values.encode(true));
        assertArrayEquals(ascii("f"), Values.encode(false));
    }

    @Test
    void an_integer_is_its_decimal_digits() {
        assertArrayEquals(ascii("i-7;"), Values.encode(-7L));
    }

    @Test
    void the_smallest_integer_survives_a_round_trip() {
        assertEquals(Long.MIN_VALUE, Values.decode(ascii("i-9223372036854775808;")));
    }

    @Test
    void a_float_is_its_ieee_bits_big_endian() {
        // 1.5 = 0x3FF8000000000000.
        assertArrayEquals(bytes("d", new int[] { 0x3f, 0xf8, 0, 0, 0, 0, 0, 0 }), Values.encode(1.5));
    }

    @Test
    void every_nan_is_written_the_same() {
        double otherNan = Double.longBitsToDouble(0xfff8000000000001L);

        assertArrayEquals(bytes("d", new int[] { 0x7f, 0xf8, 0, 0, 0, 0, 0, 0 }), Values.encode(otherNan));
    }

    @Test
    void a_float_with_a_whole_value_stays_a_float() {
        assertEquals(2.0, Values.decode(Values.encode(2.0)));
    }

    @Test
    void a_string_is_its_utf8_length_and_bytes() {
        assertArrayEquals(bytes("s2:", new int[] { 0xc3, 0xa9 }), Values.encode("é"));
    }

    @Test
    void table_keys_go_booleans_then_numbers_then_strings() {
        Map<Object, Object> t = table("b", 1L, "a", 2L, 1L, true, false, 0L);

        assertArrayEquals(ascii("{fi0;i1;ts1:ai2;s1:bi1;}"), Values.encode(t));
    }

    @Test
    void strings_sort_by_their_bytes() {
        // "B" (0x42) before "a" (0x61), and "é" (0xC3...) after both.
        Map<Object, Object> t = table("é", 1L, "a", 2L, "B", 3L);

        assertArrayEquals(bytes("{s1:Bi3;s1:ai2;s2:", new int[] { 0xc3, 0xa9 }, "i1;}"), Values.encode(t));
    }

    @Test
    void integer_and_float_keys_sort_by_value() {
        Map<Object, Object> t = table(2L, "z", 1.5, "y", 1L, "x");

        assertArrayEquals(
            bytes("{i1;s1:xd", new int[] { 0x3f, 0xf8, 0, 0, 0, 0, 0, 0 }, "s1:yi2;s1:z}"),
            Values.encode(t));
    }

    @Test
    void the_largest_integer_key_sorts_before_two_to_the_63_as_a_float() {
        // Compared through a double the two are equal; as numbers the integer is one less.
        Map<Object, Object> t = table(0x1p63, "f", Long.MAX_VALUE, "i");

        assertArrayEquals(
            bytes("{i9223372036854775807;s1:id", new int[] { 0x43, 0xe0, 0, 0, 0, 0, 0, 0 }, "s1:f}"),
            Values.encode(t));
    }

    @Test
    void a_float_key_with_a_whole_value_is_written_as_an_integer_as_lua_keeps_it() {
        assertArrayEquals(ascii("{i2;t}"), Values.encode(table(2.0, true)));
    }

    @Test
    void nil_values_in_a_table_are_left_out() {
        Map<Object, Object> t = new HashMap<>();
        t.put("gone", null);
        t.put("kept", 1L);

        assertArrayEquals(ascii("{s4:kepti1;}"), Values.encode(t));
    }

    @Test
    void nested_tables_survive_a_round_trip() {
        Map<Object, Object> value = table("lines", table(1L, "one", 2L, "two"), "count", 2L, "ratio", 0.25);

        assertEquals(value, Values.decode(Values.encode(value)));
    }

    @Test
    void a_string_that_isnt_utf8_comes_back_as_the_same_bytes() {
        byte[] encoded = bytes("s2:", new int[] { 0xff, 0x00 });

        Object decoded = Values.decode(encoded);

        assertEquals(new Values.Bytes(new byte[] { (byte) 0xff, 0 }), decoded);
        assertArrayEquals(encoded, Values.encode(decoded));
    }

    @Test
    void raw_bytes_are_written_as_they_are() {
        Map<Object, Object> t = table("data", new Values.Raw(ascii("{i1;t}")));

        assertArrayEquals(ascii("{s4:data{i1;t}}"), Values.encode(t));
    }

    @Test
    void a_table_that_holds_itself_is_refused() {
        Map<Object, Object> t = new HashMap<>();
        t.put("me", t);

        Values.Malformed e = assertThrows(Values.Malformed.class, () -> Values.encode(t));
        assertEquals("a table that holds itself", e.getMessage());
    }

    @Test
    void a_table_shared_twice_is_written_twice() {
        Map<Object, Object> shared = table(1L, true);

        assertArrayEquals(ascii("{s1:a{i1;t}s1:b{i1;t}}"), Values.encode(table("a", shared, "b", shared)));
    }

    @Test
    void tables_sixty_four_deep_are_refused() {
        Map<Object, Object> deep = new HashMap<>();
        Map<Object, Object> at = deep;
        for (int i = 0; i < Values.MAX_DEPTH; i++) {
            Map<Object, Object> next = new HashMap<>();
            at.put(1L, next);
            at = next;
        }
        Map<Object, Object> tooDeep = deep;

        Values.Malformed e = assertThrows(Values.Malformed.class, () -> Values.encode(tooDeep));
        assertEquals("tables nested more than 64 deep", e.getMessage());
    }

    @Test
    void anything_but_plain_data_is_refused() {
        Values.Malformed e = assertThrows(Values.Malformed.class, () -> Values.encode(new Object()));
        assertEquals("not plain data: Object", e.getMessage());
    }

    @Test
    void a_table_key_is_refused() {
        Map<Object, Object> t = table(table(), 1L);

        Values.Malformed e = assertThrows(Values.Malformed.class, () -> Values.encode(t));
        assertEquals("not a key: LinkedHashMap", e.getMessage());
    }

    @Test
    void bytes_after_a_value_are_refused() {
        Values.Malformed e = assertThrows(Values.Malformed.class, () -> Values.decode(ascii("tt")));
        assertEquals("bytes after the value, at 1", e.getMessage());
    }

    @Test
    void a_string_longer_than_what_follows_is_refused() {
        Values.Malformed e = assertThrows(Values.Malformed.class, () -> Values.decode(ascii("s9:abc")));
        assertEquals("a string past the end, at 1", e.getMessage());
    }

    @Test
    void an_unknown_tag_is_refused() {
        Values.Malformed e = assertThrows(Values.Malformed.class, () -> Values.decode(ascii("x")));
        assertEquals("unknown tag x at 0", e.getMessage());
    }

    @Test
    void a_table_with_no_end_is_refused() {
        Values.Malformed e = assertThrows(Values.Malformed.class, () -> Values.decode(ascii("{i1;t")));
        assertEquals("a table with no end", e.getMessage());
    }
}
