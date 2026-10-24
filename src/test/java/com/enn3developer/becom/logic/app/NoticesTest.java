package com.enn3developer.becom.logic.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/** Notifications, as docs/app-api.md §8.7 keeps them: by key, unread until read, capped per app. */
class NoticesTest {

    private static List<String> keys(List<Notices.Notice> notices) {
        return notices.stream()
            .map(Notices.Notice::key)
            .toList();
    }

    @Test
    void a_new_key_is_news_for_the_holders_chat() {
        Notices notices = new Notices();

        assertTrue(notices.post("chat", "1234", "Chat from 1234", "hi", 100));
    }

    @Test
    void posting_a_key_thats_there_replaces_it_and_isnt_news() {
        Notices notices = new Notices();
        notices.post("chat", "1234", "Chat from 1234", "hi", 100);

        boolean fresh = notices.post("chat", "1234", "Chat from 1234", "are you there?", 200);

        assertFalse(fresh);
        assertEquals(
            List.of(new Notices.Notice("chat", "1234", "Chat from 1234", "are you there?", 200)),
            notices.of("chat"));
    }

    @Test
    void a_replaced_notification_is_the_apps_newest() {
        Notices notices = new Notices();
        notices.post("chat", "1234", "Chat from 1234", "hi", 100);
        notices.post("chat", "5678", "Chat from 5678", "yo", 150);

        notices.post("chat", "1234", "Chat from 1234", "again", 200);

        assertEquals(List.of("5678", "1234"), keys(notices.of("chat")));
    }

    @Test
    void posting_past_the_cap_drops_the_oldest() {
        Notices notices = new Notices();
        notices.setPerApp(2);
        notices.post("recent", "missed.1", "Missed call", "Alex", 1);
        notices.post("recent", "missed.2", "Missed call", "Sam", 2);

        notices.post("recent", "missed.3", "Missed call", "Kim", 3);

        assertEquals(List.of("missed.2", "missed.3"), keys(notices.of("recent")));
    }

    @Test
    void opening_the_app_reads_all_of_its_notifications() {
        Notices notices = new Notices();
        notices.post("chat", "1234", "Chat from 1234", "hi", 100);
        notices.post("chat", "5678", "Chat from 5678", "yo", 150);

        List<Notices.Notice> read = notices.read("chat");

        assertEquals(List.of("1234", "5678"), keys(read), "what was read, oldest first");
        assertEquals(0, notices.count("chat"), "nothing is left unread");
    }

    @Test
    void clear_takes_back_one_notification() {
        Notices notices = new Notices();
        notices.post("chat", "1234", "Chat from 1234", "hi", 100);
        notices.post("chat", "5678", "Chat from 5678", "yo", 150);

        notices.clear("chat", "1234");

        assertEquals(List.of("5678"), keys(notices.of("chat")));
    }

    @Test
    void clearing_a_key_that_isnt_there_takes_nothing_back() {
        Notices notices = new Notices();
        notices.post("chat", "1234", "Chat from 1234", "hi", 100);

        assertFalse(notices.clear("chat", "9999"));
    }

    @Test
    void clear_all_takes_back_only_that_apps() {
        Notices notices = new Notices();
        notices.post("chat", "1234", "Chat from 1234", "hi", 100);
        notices.post("recent", "missed.1", "Missed call", "Alex", 120);

        notices.clearAll("chat");

        assertEquals(0, notices.count("chat"));
        assertEquals(1, notices.count("recent"));
    }

    @Test
    void the_home_cards_are_the_newest_across_apps_newest_last() {
        Notices notices = new Notices();
        notices.post("chat", "1234", "Chat from 1234", "hi", 100);
        notices.post("recent", "missed.1", "Missed call", "Alex", 300);
        notices.post("chat", "5678", "Chat from 5678", "yo", 200);

        assertEquals(List.of("5678", "missed.1"), keys(notices.newest(2)));
    }

    @Test
    void a_restored_notification_is_unread_again() {
        Notices notices = new Notices();

        notices.restore(new Notices.Notice("chat", "1234", "Chat from 1234", "hi", 100));

        assertEquals(1, notices.count("chat"));
    }
}
