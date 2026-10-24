package com.enn3developer.becom.api;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** Plain data as docs/app-api.md §4.1 has it, in the encoding Lua apps share (§4.5: "the wire is the same"). */
class ValueTest {

    @Test
    void an_integer_stays_an_integer_and_a_float_a_float() {
        assertEquals(
            List.of(true, false),
            List.of(
                Value.of(3)
                    .isInteger(),
                Value.of(3.0)
                    .isInteger()));
    }

    @Test
    void an_integer_and_an_equal_float_are_different_values() {
        assertNotEquals(Value.of(1), Value.of(1.0));
    }

    @Test
    void a_list_is_a_table_keyed_from_one() {
        assertEquals(
            "b",
            Value.list("a", "b")
                .get(2)
                .asString());
    }

    @Test
    void nil_in_a_table_is_left_out_as_lua_drops_it() {
        assertEquals(
            1,
            Value.table("a", null, "b", 1)
                .size());
    }

    @Test
    void nil_in_a_list_is_refused() {
        java.util.ArrayList<Object> holey = new java.util.ArrayList<>();
        holey.add("a");
        holey.add(null);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> Value.of(holey));
        assertEquals("nil in a list: it would end the sequence", e.getMessage());
    }

    @Test
    void a_table_that_holds_itself_is_refused() {
        Map<Object, Object> loop = new HashMap<>();
        loop.put("me", loop);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> Value.of(loop));
        assertEquals("a table that holds itself", e.getMessage());
    }

    @Test
    void a_float_key_with_a_whole_value_is_that_integer_as_in_lua() {
        assertEquals(
            "x",
            Value.of(Map.of(1.0, "x"))
                .get(1)
                .asString());
    }

    @Test
    void it_encodes_as_becom_os_does() {
        // The Notes example's saved state, as src/test/lua/notes_test.lua sees BeCom OS write it.
        byte[] bytes = Value.table("note", "", "count", 1)
            .bytes();

        assertEquals("{s5:counti1;s4:notes0:}", new String(bytes, StandardCharsets.UTF_8));
    }

    @Test
    void its_bytes_read_back_as_the_same_value() {
        Value v = Value.table("n", 1.5, "list", Value.list(1, 2), "on", true);

        assertEquals(v, Value.fromBytes(v.bytes()));
    }

    @Test
    void a_float_with_a_whole_value_reads_as_an_integer() {
        assertEquals(
            3L,
            Value.of(3.0)
                .asLong());
    }

    @Test
    void a_fraction_doesnt_read_as_an_integer() {
        Value.Mismatch e = assertThrows(
            Value.Mismatch.class,
            () -> Value.of(2.5)
                .asLong());
        assertEquals("an integer, not a float", e.getMessage());
    }

    @Test
    void a_missing_field_read_as_an_integer_names_the_field() {
        Value.Mismatch e = assertThrows(
            Value.Mismatch.class,
            () -> Value.table()
                .getLong("id"));
        assertEquals("id: an integer, not nil", e.getMessage());
    }

    @Test
    void reading_a_field_of_what_isnt_a_table_is_a_mismatch() {
        Value.Mismatch e = assertThrows(
            Value.Mismatch.class,
            () -> Value.of("hi")
                .get("x"));
        assertEquals("a table, not a string", e.getMessage());
    }

    @Test
    void a_string_that_isnt_utf8_keeps_its_bytes() {
        byte[] bytes = { (byte) 0xff, 'a' };

        assertArrayEquals(
            bytes,
            Value.of(bytes)
                .asBytes());
    }

    @Test
    void a_table_needs_keys_and_values_in_pairs() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> Value.table("a", 1, "b"));
        assertEquals("a table takes keys and values in pairs, not 3", e.getMessage());
    }
}
