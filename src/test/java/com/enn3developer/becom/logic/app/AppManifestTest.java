package com.enn3developer.becom.logic.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import com.enn3developer.becom.api.Use;

/** The literal manifest of docs/app-api.md §3.1, and the reserved ids of §3.3. */
class AppManifestTest {

    private static String refusal(String main) {
        return assertThrows(AppManifest.Invalid.class, () -> AppManifest.read(main)).getMessage();
    }

    @Test
    void the_specs_example_reads_as_written() {
        String main = """
            local app = becom.app {
              api = 1,
              id = "notes",
              name = "Notes",
              version = "2.0",
              about = "A note kept on the phone, and a counter.",
              accent = 0x2a6aaa,
              uses = { "storage", "notify", "net" },
              icon = {
                "........",
                "..aaaa..",
                ".a....a.",
                ".a.ff.a.",
                ".a....a.",
                ".a.ff.a.",
                "..aaaa..",
                "........",
              },
            }
            return app
            """;

        AppManifest manifest = AppManifest.read(main);

        assertEquals(
            new AppManifest(
                "notes",
                "Notes",
                "2.0",
                0x2a6aaa,
                "..........aaaa...a....a..a.ff.a..a....a..a.ff.a...aaaa..........",
                "A note kept on the phone, and a counter.",
                Use.STORAGE.bit() | Use.NOTIFY.bit() | Use.NET.bit()),
            manifest);
    }

    @Test
    void the_notes_app_on_the_tools_disk_installs() throws java.io.IOException {
        String main;
        try (var in = AppManifestTest.class.getResourceAsStream("/assets/becom/lua/tools/apps/notes.lua")) {
            main = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }

        assertEquals(null, AppManifest.problem(main));
    }

    @Test
    void comments_may_come_before_the_manifest() {
        String main = """
            -- Notes, by someone
            --[[ a longer
                 comment ]]
            local app = becom.app { api = 1, id = "notes", name = "Notes" }
            """;

        assertEquals(
            "notes",
            AppManifest.read(main)
                .id());
    }

    @Test
    void the_call_may_take_its_table_in_parentheses() {
        assertEquals(
            "Notes",
            AppManifest.read("local app = becom.app({ api = 1, id = \"notes\", name = \"Notes\" })")
                .name());
    }

    @Test
    void a_manifest_that_isnt_the_first_statement_is_refused() {
        String main = """
            print("hi")
            local app = becom.app { api = 1, id = "notes", name = "Notes" }
            """;

        assertEquals("main.lua:1: the first statement must be: local app = becom.app { ... }", refusal(main));
    }

    @Test
    void a_variable_in_the_manifest_is_refused_naming_its_line() {
        String main = """
            local app = becom.app {
              api = 1,
              name = NAME,
            }
            """;

        assertEquals(
            "main.lua:3: only literals go in the manifest: strings, numbers, booleans and tables of those",
            refusal(main));
    }

    @Test
    void concatenation_in_the_manifest_is_refused() {
        String main = "local app = becom.app { api = 1, name = \"No\" .. \"tes\" }";

        assertEquals("main.lua:1: a , or } here: only literals go in the manifest", refusal(main));
    }

    @Test
    void a_call_in_the_manifest_is_refused() {
        String main = "local app = becom.app { api = 1, name = tostring(1) }";

        assertEquals(
            "main.lua:1: only literals go in the manifest: strings, numbers, booleans and tables of those",
            refusal(main));
    }

    @Test
    void an_unknown_field_is_refused_on_its_line() {
        String main = """
            local app = becom.app {
              api = 1, id = "notes",
              nmae = "Notes",
            }
            """;

        assertEquals("main.lua:3: becom.app has no field 'nmae'", refusal(main));
    }

    @Test
    void a_manifest_without_api_is_refused() {
        assertEquals(
            "main.lua:1: the manifest needs api = 1",
            refusal("local app = becom.app { id = \"notes\", name = \"Notes\" }"));
    }

    @Test
    void an_unknown_api_is_refused() {
        assertEquals(
            "main.lua:1: api 2 isn't one this server knows: use api = 1",
            refusal("local app = becom.app { api = 2, id = \"notes\", name = \"Notes\" }"));
    }

    @Test
    void a_manifest_without_a_name_is_refused() {
        assertEquals(
            "main.lua:1: the manifest needs name = \"...\"",
            refusal("local app = becom.app { api = 1, id = \"notes\" }"));
    }

    @Test
    void an_id_with_capitals_is_refused() {
        assertEquals(
            "main.lua:1: id 'Notes' is 1 to 32 of a-z, 0-9 and _",
            refusal("local app = becom.app { api = 1, id = \"Notes\", name = \"Notes\" }"));
    }

    @Test
    void an_id_of_33_characters_is_refused() {
        String id = "a".repeat(33);

        assertEquals(
            "main.lua:1: id '" + id + "' is 1 to 32 of a-z, 0-9 and _",
            refusal("local app = becom.app { api = 1, id = \"" + id + "\", name = \"A\" }"));
    }

    @Test
    void an_id_of_becoms_own_apps_is_refused() {
        assertEquals(
            "main.lua:1: ids starting becom_ are BeCom's own apps'",
            refusal("local app = becom.app { api = 1, id = \"becom_dialer\", name = \"Phone\" }"));
    }

    @Test
    void an_id_named_like_a_system_namespace_is_refused() {
        assertEquals(
            "main.lua:1: id 'phone' is the system's phone namespace",
            refusal("local app = becom.app { api = 1, id = \"phone\", name = \"Phone\" }"));
    }

    @Test
    void an_unknown_use_is_refused() {
        assertEquals(
            "main.lua:1: there's no use called telepathy",
            refusal("local app = becom.app { api = 1, id = \"x\", name = \"X\", uses = { \"net\", \"telepathy\" } }"));
    }

    @Test
    void an_icon_of_seven_rows_is_refused() {
        String main = "local app = becom.app { api = 1, id = \"x\", name = \"X\", icon = { "
            + "\"........\", ".repeat(7)
            + "} }";

        assertEquals("main.lua:1: icon is 8 rows of 8, not 7 rows", refusal(main));
    }

    @Test
    void a_field_given_twice_is_refused() {
        assertEquals(
            "main.lua:1: 'name' is there twice",
            refusal("local app = becom.app { api = 1, id = \"x\", name = \"X\", name = \"Y\" }"));
    }

    @Test
    void escapes_and_long_strings_read_as_lua_reads_them() {
        String main = "local app = becom.app { api = 1, id = \"x\", name = 'It\\'s', about = [[two\nlines]] }";

        AppManifest manifest = AppManifest.read(main);

        assertEquals("It's", manifest.name());
        assertEquals("two\nlines", manifest.about());
    }

    @Test
    void an_accent_past_a_colour_is_refused() {
        assertEquals(
            "main.lua:1: accent is a colour, 0x000000 to 0xffffff",
            refusal("local app = becom.app { api = 1, id = \"x\", name = \"X\", accent = 0x1000000 }"));
    }
}
