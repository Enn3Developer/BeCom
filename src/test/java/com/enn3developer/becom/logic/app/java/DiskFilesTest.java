package com.enn3developer.becom.logic.app.java;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A Java app's files on the phone's disk (docs/app-api.md §6.5): in {@code <data>/<app>/}, where BeCom OS keeps Lua
 * apps' too, each weighing its bytes, the free bytes what the room leaves after every app's files.
 */
class DiskFilesTest {

    @TempDir
    File data;

    private static byte[] bytes(int n) {
        return new byte[n];
    }

    @Test
    void a_file_written_reads_back_as_it_was() throws IOException {
        DiskFiles files = new DiskFiles(data, 1000);

        files.write("examplemod_notes", "state", new byte[] { 1, 2, 3 });

        assertArrayEquals(new byte[] { 1, 2, 3 }, files.read("examplemod_notes", "state"));
    }

    @Test
    void a_file_lands_in_the_apps_own_folder_where_lua_apps_files_are() throws IOException {
        DiskFiles files = new DiskFiles(data, 1000);

        files.write("examplemod_notes", "state", new byte[] { 7 });

        assertArrayEquals(new byte[] { 7 }, Files.readAllBytes(new File(data, "examplemod_notes/state").toPath()));
    }

    @Test
    void reading_a_file_that_isnt_there_is_null() throws IOException {
        DiskFiles files = new DiskFiles(data, 1000);

        assertNull(files.read("examplemod_notes", "state"));
    }

    @Test
    void an_app_lists_only_its_own_files() throws IOException {
        DiskFiles files = new DiskFiles(data, 1000);
        files.write("examplemod_notes", "a", bytes(1));
        files.write("chat", "b", bytes(1));

        assertEquals(List.of("a"), files.list("examplemod_notes"));
    }

    @Test
    void an_app_without_files_lists_none() {
        DiskFiles files = new DiskFiles(data, 1000);

        assertEquals(List.of(), files.list("examplemod_notes"));
    }

    @Test
    void a_removed_file_is_gone() throws IOException {
        DiskFiles files = new DiskFiles(data, 1000);
        files.write("examplemod_notes", "a", bytes(1));

        files.remove("examplemod_notes", "a");

        assertNull(files.read("examplemod_notes", "a"));
    }

    @Test
    void removing_a_file_that_isnt_there_is_fine() throws IOException {
        DiskFiles files = new DiskFiles(data, 1000);

        files.remove("examplemod_notes", "a");

        assertEquals(List.of(), files.list("examplemod_notes"));
    }

    @Test
    void a_files_size_is_its_bytes_and_one_that_isnt_there_weighs_nothing() throws IOException {
        DiskFiles files = new DiskFiles(data, 1000);
        files.write("examplemod_notes", "a", bytes(42));

        assertEquals(
            List.of(42L, 0L),
            List.of(files.size("examplemod_notes", "a"), files.size("examplemod_notes", "b")));
    }

    @Test
    void an_app_uses_its_own_files_bytes() throws IOException {
        DiskFiles files = new DiskFiles(data, 1000);
        files.write("examplemod_notes", "a", bytes(10));
        files.write("examplemod_notes", "b", bytes(5));
        files.write("chat", "c", bytes(100));

        assertEquals(15, files.used("examplemod_notes"));
    }

    @Test
    void the_free_bytes_are_the_room_less_every_apps_files() throws IOException {
        DiskFiles files = new DiskFiles(data, 1000);
        files.write("examplemod_notes", "a", bytes(10));
        // A Lua app's, written by the phone's machine.
        Files.createDirectories(new File(data, "chat").toPath());
        Files.write(new File(data, "chat/log").toPath(), bytes(100));

        assertEquals(890, files.free());
    }

    @Test
    void the_free_bytes_never_go_below_none() throws IOException {
        DiskFiles files = new DiskFiles(data, 10);
        files.write("examplemod_notes", "a", bytes(20));

        assertEquals(0, files.free());
    }
}
