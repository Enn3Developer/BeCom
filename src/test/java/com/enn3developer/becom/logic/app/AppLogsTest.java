package com.enn3developer.becom.logic.app;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

/** An app's log, as docs/app-api.md §6.3 keeps it: a ring of its last lines, each capped at 128 characters. */
class AppLogsTest {

    private static List<String> texts(List<AppLogs.Line> lines) {
        return lines.stream()
            .map(AppLogs.Line::text)
            .toList();
    }

    @Test
    void a_line_is_kept_with_its_time_and_level() {
        AppLogs logs = new AppLogs();

        logs.add("notes", 4800, AppLogs.Level.WARN, "storage is nearly full");

        assertEquals(List.of(new AppLogs.Line(4800, AppLogs.Level.WARN, "storage is nearly full")), logs.of("notes"));
    }

    @Test
    void a_line_past_128_characters_is_cut_with_an_ellipsis() {
        AppLogs logs = new AppLogs();

        logs.add("notes", 0, AppLogs.Level.INFO, "x".repeat(200));

        assertEquals(
            "x".repeat(127) + "…",
            logs.of("notes")
                .get(0)
                .text());
    }

    @Test
    void a_line_of_128_characters_is_kept_whole() {
        AppLogs logs = new AppLogs();

        logs.add("notes", 0, AppLogs.Level.INFO, "x".repeat(128));

        assertEquals(
            "x".repeat(128),
            logs.of("notes")
                .get(0)
                .text());
    }

    @Test
    void the_ring_keeps_only_the_last_lines() {
        AppLogs logs = new AppLogs();
        logs.setLines(3);

        for (int i = 1; i <= 5; i++) logs.add("notes", i, AppLogs.Level.INFO, "line " + i);

        assertEquals(List.of("line 3", "line 4", "line 5"), texts(logs.of("notes")));
    }

    @Test
    void the_last_lines_come_oldest_first() {
        AppLogs logs = new AppLogs();
        for (int i = 1; i <= 4; i++) logs.add("notes", i, AppLogs.Level.INFO, "line " + i);

        assertEquals(List.of("line 3", "line 4"), texts(logs.last("notes", 2)));
    }

    @Test
    void each_app_has_its_own_log() {
        AppLogs logs = new AppLogs();
        logs.add("notes", 1, AppLogs.Level.INFO, "from notes");
        logs.add("chat", 2, AppLogs.Level.INFO, "from chat");

        assertEquals(List.of("from notes"), texts(logs.of("notes")));
    }

    @Test
    void a_forgotten_app_has_no_log() {
        AppLogs logs = new AppLogs();
        logs.add("notes", 1, AppLogs.Level.INFO, "hello");

        logs.forget("notes");

        assertEquals(List.of(), logs.of("notes"));
    }

    @Test
    void levels_are_named_as_log_names_them() {
        assertEquals(AppLogs.Level.ERROR, AppLogs.Level.of("error"));
        assertEquals("debug", AppLogs.Level.DEBUG.word());
    }
}
