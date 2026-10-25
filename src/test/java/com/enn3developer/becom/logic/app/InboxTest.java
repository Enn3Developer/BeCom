package com.enn3developer.becom.logic.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

/** The messages waiting for a phone's apps (docs/app-api.md §1.3, §5): in order, capped, waking only for some. */
class InboxTest {

    private static Inbox.Entry entry(String app, String type, boolean wakes) {
        return new Inbox.Entry(app, Inbox.REMOTE, Map.of("type", type), 0, wakes, null);
    }

    private static List<Object> types(List<Inbox.Entry> entries) {
        return entries.stream()
            .map(
                e -> e.message()
                    .get("type"))
            .toList();
    }

    @Test
    void messages_come_out_in_the_order_they_came() {
        Inbox inbox = new Inbox();
        inbox.add(entry("chat", "chat.say", true));
        inbox.add(entry("notes", "notes.set", true));
        inbox.add(entry("chat", "chat.say2", true));

        assertEquals(List.of("chat.say", "notes.set", "chat.say2"), types(inbox.take(10, app -> true)));
    }

    @Test
    void a_round_takes_at_most_what_it_asks_for() {
        Inbox inbox = new Inbox();
        inbox.add(entry("chat", "chat.a", true));
        inbox.add(entry("chat", "chat.b", true));
        inbox.add(entry("chat", "chat.c", true));

        List<Inbox.Entry> first = inbox.take(2, app -> true);

        assertEquals(List.of("chat.a", "chat.b"), types(first), "the round's");
        assertEquals(List.of("chat.c"), types(inbox.all()), "what waits for the next");
    }

    @Test
    void a_round_takes_only_its_own_apps_messages_and_leaves_the_rest_in_order() {
        Inbox inbox = new Inbox();
        inbox.add(entry("chat", "chat.a", true));
        inbox.add(entry("notes", "notes.b", true));
        inbox.add(entry("chat", "chat.c", true));
        inbox.add(entry("notes", "notes.d", true));

        List<Inbox.Entry> taken = inbox.take(10, "notes"::equals);

        assertEquals(List.of("notes.b", "notes.d"), types(taken), "the round's");
        assertEquals(List.of("chat.a", "chat.c"), types(inbox.all()), "what waits for the others");
    }

    @Test
    void a_round_of_some_apps_takes_at_most_what_it_asks_for() {
        Inbox inbox = new Inbox();
        inbox.add(entry("chat", "chat.a", true));
        inbox.add(entry("notes", "notes.b", true));
        inbox.add(entry("notes", "notes.c", true));
        inbox.add(entry("notes", "notes.d", true));

        List<Inbox.Entry> taken = inbox.take(2, "notes"::equals);

        assertEquals(List.of("notes.b", "notes.c"), types(taken), "the round's");
        assertEquals(List.of("chat.a", "notes.d"), types(inbox.all()), "what waits");
    }

    @Test
    void the_apps_with_messages_waiting_come_in_the_order_their_first_message_did() {
        Inbox inbox = new Inbox();
        inbox.add(entry("notes", "notes.a", false));
        inbox.add(entry("chat", "chat.b", true));
        inbox.add(entry("notes", "notes.c", true));
        inbox.add(entry("radio", "radio.d", true));

        assertEquals(List.of("notes", "radio"), inbox.apps(app -> !app.equals("chat")));
    }

    @Test
    void a_message_past_256_is_dropped() {
        Inbox inbox = new Inbox();
        for (int i = 0; i < 256; i++) inbox.add(entry("chat", "chat.say", true));

        assertFalse(inbox.add(entry("chat", "chat.last", true)));
    }

    @Test
    void only_a_background_apps_waking_messages_wake_the_phone() {
        Inbox inbox = new Inbox();
        inbox.add(entry("chat", "chat.say", true));
        inbox.add(entry("notes", "notes.set", true));
        inbox.add(entry("radio", "phone.signal", false));
        Set<String> background = Set.of("chat", "radio");

        assertEquals(List.of("chat"), inbox.waking(background::contains));
    }

    @Test
    void dropping_news_takes_out_only_that_apps_messages_of_that_type() {
        Inbox inbox = new Inbox();
        inbox.add(entry("recent", "history.changed", true));
        inbox.add(entry("recent", "recent.tap", true));
        inbox.add(entry("dialer", "history.changed", true));

        inbox.drop("recent", "history.changed");

        assertEquals(List.of("recent.tap", "history.changed"), types(inbox.all()));
    }

    @Test
    void dropping_news_leaves_a_message_whose_sender_waits_on_it() {
        Inbox inbox = new Inbox();
        inbox.add(new Inbox.Entry("recent", Inbox.REMOTE, Map.of("type", "recent.ping"), 7, true, null));

        assertFalse(inbox.drop("recent", "recent.ping"));
    }

    @Test
    void forgetting_an_app_takes_out_its_messages_and_hands_them_back() {
        Inbox inbox = new Inbox();
        inbox.add(entry("chat", "chat.say", true));
        inbox.add(entry("notes", "notes.set", true));

        List<Inbox.Entry> forgotten = inbox.forget("chat");

        assertEquals(List.of("chat.say"), types(forgotten), "handed back");
        assertEquals(List.of("notes.set"), types(inbox.all()), "left");
    }
}
