package com.enn3developer.becom.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.Test;

/** A Java app's manifest (docs/app-api.md §3.2): the Lua manifest's fields, under its rules (§3.1). */
class ManifestTest {

    private static String refusal(Manifest.Builder builder) {
        return assertThrows(IllegalArgumentException.class, builder::build).getMessage();
    }

    @Test
    void the_specs_example_builds_as_written() {
        Manifest m = Manifest.builder("examplemod_notes", "Notes")
            .version("2.0")
            .about("A note kept on the phone, and a counter.")
            .accent(0x2a6aaa)
            .uses(Use.STORAGE, Use.NOTIFY, Use.NET)
            .icon("........", "..aaaa..", ".a....a.", ".a.ff.a.", ".a....a.", ".a.ff.a.", "..aaaa..", "........")
            .build();

        assertEquals(
            List.of(
                "examplemod_notes",
                "Notes",
                "2.0",
                "A note kept on the phone, and a counter.",
                0x2a6aaa,
                EnumSet.of(Use.STORAGE, Use.NOTIFY, Use.NET),
                "..........aaaa...a....a..a.ff.a..a....a..a.ff.a...aaaa.........."),
            List.of(m.id(), m.name(), m.version(), m.about(), m.accent(), m.uses(), m.icon()));
    }

    @Test
    void a_bare_manifest_takes_the_lua_defaults() {
        Manifest m = Manifest.builder("examplemod_x", "X")
            .build();

        assertEquals(
            List.of("1.0", "", 0x5a5d62, EnumSet.noneOf(Use.class), ""),
            List.of(m.version(), m.about(), m.accent(), m.uses(), m.icon()));
    }

    @Test
    void an_id_with_capitals_is_refused_as_lua_refuses_it() {
        assertEquals("id 'Notes' is 1 to 32 of a-z, 0-9 and _", refusal(Manifest.builder("Notes", "Notes")));
    }

    @Test
    void an_id_named_like_a_system_namespace_is_refused() {
        assertEquals("id 'phone' is the system's phone namespace", refusal(Manifest.builder("phone", "Phone")));
    }

    @Test
    void a_name_of_33_characters_is_refused() {
        assertEquals("name is 1 to 32 characters", refusal(Manifest.builder("examplemod_x", "n".repeat(33))));
    }

    @Test
    void an_accent_past_a_colour_is_refused() {
        assertEquals(
            "accent is a colour, 0x000000 to 0xffffff",
            refusal(
                Manifest.builder("examplemod_x", "X")
                    .accent(0x1000000)));
    }

    @Test
    void an_icon_of_seven_rows_is_refused_where_its_set() {
        IllegalArgumentException e = assertThrows(
            IllegalArgumentException.class,
            () -> Manifest.builder("examplemod_x", "X")
                .icon("........", "........", "........", "........", "........", "........", "........"));
        assertEquals("icon is 8 rows of 8, not 7 rows", e.getMessage());
    }
}
