package com.enn3developer.becom.logic.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** {@code timer.after}, as docs/app-api.md §6.4 has the host keep it: by key, due at a moment of the world's time. */
class AppTimersTest {

    private static Map<Object, Object> msg(String type) {
        return Map.of("type", type);
    }

    private static List<Long> dues(List<AppTimers.Timer> timers) {
        return timers.stream()
            .map(AppTimers.Timer::due)
            .toList();
    }

    @Test
    void setting_a_key_thats_set_replaces_it() {
        AppTimers timers = new AppTimers();
        timers.set("notes", "remind", 100, msg("notes.remind"));

        timers.set("notes", "remind", 200, msg("notes.remind"));

        assertEquals(List.of(200L), dues(timers.all()));
    }

    @Test
    void the_same_key_in_two_apps_is_two_timers() {
        AppTimers timers = new AppTimers();
        timers.set("notes", "remind", 100, msg("notes.remind"));

        timers.set("chat", "remind", 200, msg("chat.remind"));

        assertEquals(List.of(100L, 200L), dues(timers.all()));
    }

    @Test
    void timers_without_a_key_never_replace_each_other() {
        AppTimers timers = new AppTimers();
        timers.set("notes", null, 100, msg("notes.tick"));

        timers.set("notes", null, 100, msg("notes.tick"));

        assertEquals(
            2,
            timers.all()
                .size());
    }

    @Test
    void the_timers_due_by_now_come_out_soonest_first() {
        AppTimers timers = new AppTimers();
        timers.set("notes", "c", 300, msg("notes.c"));
        timers.set("notes", "a", 100, msg("notes.a"));
        timers.set("chat", "b", 200, msg("chat.b"));

        List<AppTimers.Timer> due = timers.due(250, app -> true);

        assertEquals(List.of(100L, 200L), dues(due), "the ones due");
        assertEquals(List.of(300L), dues(timers.all()), "the ones left");
    }

    @Test
    void the_timers_of_an_app_that_cant_take_them_stay_due() {
        AppTimers timers = new AppTimers();
        timers.set("notes", "a", 100, msg("notes.a"));
        timers.set("chat", "b", 100, msg("chat.b"));

        List<AppTimers.Timer> due = timers.due(100, "chat"::equals);

        assertEquals(
            List.of("chat"),
            due.stream()
                .map(AppTimers.Timer::app)
                .toList(),
            "the ones due");
        assertEquals(
            List.of("notes"),
            timers.all()
                .stream()
                .map(AppTimers.Timer::app)
                .toList(),
            "the ones left");
    }

    @Test
    void a_timer_due_at_now_is_due() {
        AppTimers timers = new AppTimers();
        timers.set("notes", "a", 100, msg("notes.a"));

        assertEquals(List.of(100L), dues(timers.due(100, app -> true)));
    }

    @Test
    void a_timer_isnt_due_before_its_moment() {
        AppTimers timers = new AppTimers();
        timers.set("notes", "a", 100, msg("notes.a"));

        assertEquals(List.of(), timers.due(99, app -> true));
    }

    @Test
    void a_cancelled_timer_never_fires() {
        AppTimers timers = new AppTimers();
        timers.set("notes", "a", 100, msg("notes.a"));

        timers.cancel("notes", "a");

        assertEquals(List.of(), timers.due(1000, app -> true));
    }

    @Test
    void an_app_may_have_64_timers_and_no_more() {
        AppTimers timers = new AppTimers();
        for (int i = 0; i < 63; i++) timers.set("notes", null, 100, msg("notes.tick"));

        boolean sixtyFourth = timers.set("notes", null, 100, msg("notes.tick"));
        boolean sixtyFifth = timers.set("notes", null, 100, msg("notes.tick"));

        assertTrue(sixtyFourth, "the 64th");
        assertFalse(sixtyFifth, "the 65th");
    }

    @Test
    void an_app_with_64_timers_may_still_replace_one() {
        AppTimers timers = new AppTimers();
        timers.set("notes", "remind", 100, msg("notes.remind"));
        for (int i = 0; i < 63; i++) timers.set("notes", null, 100, msg("notes.tick"));

        assertTrue(timers.set("notes", "remind", 500, msg("notes.remind")));
    }

    @Test
    void the_next_moment_is_the_soonest_timers() {
        AppTimers timers = new AppTimers();
        timers.set("notes", "c", 300, msg("notes.c"));
        timers.set("chat", "b", 200, msg("chat.b"));

        assertEquals(200, timers.next());
    }

    @Test
    void with_no_timers_nothing_is_next() {
        assertEquals(Long.MAX_VALUE, new AppTimers().next());
    }

    @Test
    void a_forgotten_app_has_no_timers() {
        AppTimers timers = new AppTimers();
        timers.set("notes", "a", 100, msg("notes.a"));
        timers.set("chat", "b", 200, msg("chat.b"));

        timers.forget("notes");

        assertEquals(List.of(200L), dues(timers.all()));
    }

    @Test
    void a_timer_set_after_a_restore_doesnt_replace_a_restored_one_without_a_key() {
        AppTimers saved = new AppTimers();
        saved.set("notes", null, 100, msg("notes.tick"));
        AppTimers timers = new AppTimers();
        timers.restore(
            saved.all()
                .get(0));

        timers.set("notes", null, 200, msg("notes.tick"));

        assertEquals(List.of(100L, 200L), dues(timers.all()));
    }
}
