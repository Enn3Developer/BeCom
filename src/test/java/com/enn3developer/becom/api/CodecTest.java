package com.enn3developer.becom.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

/** Codecs, as docs/app-api.md §4.5 declares them: typed in Java, the same tables in Lua. */
class CodecTest {

    record Pin(long x, long z) {}

    static final Codec<Pin> PIN = Codec
        .object(Pin::new, Codec.field("x", Codec.LONG, Pin::x), Codec.field("z", Codec.LONG, Pin::z));

    @Test
    void an_object_is_a_table_of_its_fields() {
        assertEquals(
            Map.of("x", 1L, "z", -2L),
            PIN.encode(new Pin(1, -2))
                .plain());
    }

    @Test
    void an_object_reads_back_from_its_table() {
        assertEquals(new Pin(1, -2), PIN.decode(Value.table("x", 1, "z", -2)));
    }

    @Test
    void a_field_that_doesnt_fit_is_named() {
        Value.Mismatch e = assertThrows(Value.Mismatch.class, () -> PIN.decode(Value.table("x", 1, "z", "far")));
        assertEquals("z: an integer, not a string", e.getMessage());
    }

    @Test
    void an_object_isnt_read_from_what_isnt_a_table() {
        Value.Mismatch e = assertThrows(Value.Mismatch.class, () -> PIN.decode(Value.of(5)));
        assertEquals("a table, not an integer", e.getMessage());
    }

    @Test
    void a_field_named_twice_is_refused() {
        IllegalArgumentException e = assertThrows(
            IllegalArgumentException.class,
            () -> Codec.object(Pin::new, Codec.field("x", Codec.LONG, Pin::x), Codec.field("x", Codec.LONG, Pin::z)));
        assertEquals("field 'x' is there twice", e.getMessage());
    }

    @Test
    void a_list_item_that_doesnt_fit_is_named_by_its_place() {
        Value.Mismatch e = assertThrows(
            Value.Mismatch.class,
            () -> Codec.list(Codec.STRING)
                .decode(Value.list("a", 2)));
        assertEquals("[2]: a string, not an integer", e.getMessage());
    }

    @Test
    void a_list_is_a_sequence() {
        assertEquals(
            Lua.seq("a", "b"),
            Codec.list(Codec.STRING)
                .encode(List.of("a", "b"))
                .plain());
    }

    @Test
    void a_decoded_list_is_unmodifiable() {
        List<String> lines = Codec.list(Codec.STRING)
            .decode(Value.list("a"));

        assertThrows(UnsupportedOperationException.class, () -> lines.add("b"));
    }

    @Test
    void a_map_takes_string_keys_only() {
        Value.Mismatch e = assertThrows(
            Value.Mismatch.class,
            () -> Codec.map(Codec.LONG)
                .decode(Value.list(1)));
        assertEquals("a map has only string keys", e.getMessage());
    }

    @Test
    void a_map_reads_its_values() {
        assertEquals(
            Map.of("a", 1L),
            Codec.map(Codec.LONG)
                .decode(Value.table("a", 1)));
    }

    @Test
    void optional_reads_nil_as_empty() {
        assertEquals(
            Optional.empty(),
            Codec.optional(Codec.STRING)
                .decode(Value.NIL));
    }

    @Test
    void optional_writes_empty_as_nil() {
        assertEquals(
            Value.NIL,
            Codec.optional(Codec.STRING)
                .encode(Optional.empty()));
    }

    @Test
    void a_codec_doesnt_write_null() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> Codec.STRING.encode(null));
        assertEquals("null isn't a value this codec writes", e.getMessage());
    }

    @Test
    void value_takes_data_as_it_came() {
        Value raw = Value.table("any", Value.list(1, "two"));

        assertEquals(raw, Codec.VALUE.decode(raw));
    }
}
