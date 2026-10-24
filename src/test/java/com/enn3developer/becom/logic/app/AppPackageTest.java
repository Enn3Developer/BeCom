package com.enn3developer.becom.logic.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** The package rules of docs/app-api.md §3.1, "More than one file". */
class AppPackageTest {

    private static final AppLimits LIMITS = new AppLimits(16, 10, 2, 262144, 16384, 1024, 32);

    @Test
    void a_single_file_installs_as_main_lua() {
        AppPackage pkg = AppPackage.single("return 1");

        assertEquals(Map.of("main.lua", "return 1"), pkg.files());
    }

    @Test
    void main_lua_comes_first_and_the_rest_by_path() {
        AppPackage pkg = new AppPackage(Map.of("net.lua", "", "ui/compose.lua", "", "main.lua", "", "history.lua", ""));

        assertEquals(
            List.of("main.lua", "history.lua", "net.lua", "ui/compose.lua"),
            List.copyOf(
                pkg.files()
                    .keySet()));
    }

    @Test
    void a_package_without_main_lua_is_malformed() {
        AppPackage pkg = new AppPackage(Map.of("net.lua", "return 1"));

        assertEquals("no main.lua", pkg.malformed());
    }

    @Test
    void a_file_three_folders_deep_is_allowed() {
        assertNull(AppPackage.badPath("a/b/c.lua"));
    }

    @Test
    void a_file_four_folders_deep_is_refused() {
        assertEquals(
            "bad file name: a/b/c/d.lua (a-z, 0-9 and _ only, up to 3 folders deep, ending in .lua)",
            AppPackage.badPath("a/b/c/d.lua"));
    }

    @Test
    void a_file_that_isnt_lua_is_refused() {
        assertEquals(
            "bad file name: data.txt (a-z, 0-9 and _ only, up to 3 folders deep, ending in .lua)",
            AppPackage.badPath("data.txt"));
    }

    @Test
    void capitals_in_a_path_are_refused() {
        assertEquals(
            "bad file name: Main.lua (a-z, 0-9 and _ only, up to 3 folders deep, ending in .lua)",
            AppPackage.badPath("Main.lua"));
    }

    @Test
    void a_path_climbing_out_of_the_package_is_refused() {
        assertEquals(
            "bad file name: ../main.lua (a-z, 0-9 and _ only, up to 3 folders deep, ending in .lua)",
            AppPackage.badPath("../main.lua"));
    }

    @Test
    void an_empty_folder_name_is_refused() {
        assertEquals(
            "bad file name: a//b.lua (a-z, 0-9 and _ only, up to 3 folders deep, ending in .lua)",
            AppPackage.badPath("a//b.lua"));
    }

    @Test
    void a_package_with_a_bad_path_is_malformed() {
        AppPackage pkg = new AppPackage(Map.of("main.lua", "", "UI.lua", ""));

        assertEquals(
            "bad file name: UI.lua (a-z, 0-9 and _ only, up to 3 folders deep, ending in .lua)",
            pkg.malformed());
    }

    @Test
    void its_size_is_every_file_in_utf8_bytes() {
        // "é" is two bytes in UTF-8.
        AppPackage pkg = new AppPackage(Map.of("main.lua", "ab", "x.lua", "é"));

        assertEquals(4, pkg.size());
    }

    @Test
    void a_package_at_the_size_cap_fits() {
        AppPackage tenBytes = new AppPackage(Map.of("main.lua", "12345", "b.lua", "12345"));

        assertNull(LIMITS.misfit(tenBytes));
    }

    @Test
    void a_package_one_byte_over_the_cap_is_too_big() {
        AppPackage elevenBytes = new AppPackage(Map.of("main.lua", "123456", "b.lua", "12345"));

        assertEquals("too big: 11 bytes of at most 10", LIMITS.misfit(elevenBytes));
    }

    @Test
    void a_package_one_file_over_the_cap_has_too_many_files() {
        AppPackage threeFiles = new AppPackage(Map.of("main.lua", "", "b.lua", "", "c.lua", ""));

        assertEquals("too many files: 3 of at most 2", LIMITS.misfit(threeFiles));
    }
}
