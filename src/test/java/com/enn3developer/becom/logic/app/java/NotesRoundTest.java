package com.enn3developer.becom.logic.app.java;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.enn3developer.becom.logic.app.Values;

/** The Notes example in Java (docs/app-api.md §13.2) runs on the Java runtime as the spec shows it. */
class NotesRoundTest {

    private static final String ID = NotesApp.ID;

    private static RoundRig phone() {
        RoundRig rig = new RoundRig(new NotesApp());
        rig.foreground = ID;
        return rig;
    }

    private static Map<Object, Object> t(Object... fieldsThenItems) {
        Map<Object, Object> t = new LinkedHashMap<>();
        int i = 0;
        long item = 0;
        while (i < fieldsThenItems.length) {
            if (fieldsThenItems[i] instanceof String name && i + 1 < fieldsThenItems.length) {
                t.put(name, fieldsThenItems[i + 1]);
                i += 2;
            } else {
                t.put(++item, fieldsThenItems[i++]);
            }
        }
        return t;
    }

    private static Object value(Map<?, ?> page, long widget, String field) {
        return ((Map<?, ?>) page.get(widget)).get(field);
    }

    @Test
    void its_page_shows_the_note_the_counter_and_two_buttons() {
        RoundRig phone = phone();

        JavaRound.Output out = phone.round(phone.on("app.open"));

        assertEquals(
            t(
                "type",
                "page",
                "title",
                "Notes",
                t("type", "input", "value", "", "hint", "Write a note", "on", ID + ".edit"),
                t("type", "value", "text", "Counter", "value", 0L),
                t(
                    "type",
                    "row",
                    t("type", "button", "text", "Add one", "on", ID + ".add", "style", "go"),
                    t("type", "button", "text", "Clear", "on", ID + ".ask_clear", "style", "danger"))),
            RoundRig.view(out, ID));
    }

    @Test
    void opening_it_the_first_time_starts_it_for_its_install() {
        RoundRig phone = phone();

        JavaRound.Output out = phone.round(phone.on("app.open"));

        assertEquals(List.of(ID), RoundRig.list(out, "started"));
    }

    @Test
    void add_one_counts_and_saves_the_state() {
        RoundRig phone = phone();
        phone.round(phone.on("app.open"));

        JavaRound.Output out = phone.round(phone.on(ID + ".add"));

        // The state loaded from no file is {}: only what add set is in it.
        assertEquals(
            List.of(1L, "{s5:counti1;}"),
            List.of(
                value(RoundRig.view(out, ID), 2, "value"),
                new String(phone.files.files.get(ID + "/state"), StandardCharsets.UTF_8)));
    }

    @Test
    void clear_asks_first_and_draws_nothing() {
        RoundRig phone = phone();
        phone.round(phone.on("app.open"));

        JavaRound.Output out = phone.round(phone.on(ID + ".ask_clear"));

        assertEquals(
            List.of(
                List.of(
                    Map.of(
                        "effect",
                        "phone.confirm",
                        "title",
                        "Clear?",
                        "text",
                        "The note and the counter go.",
                        "result",
                        Map.of("type", ID + ".clear"),
                        "app",
                        ID)),
                Map.of()),
            List.of(
                RoundRig.list(out, "effects"),
                out.outbox()
                    .get("views")));
    }

    @Test
    void a_yes_clears_the_note_and_the_counter() {
        RoundRig phone = phone();
        phone.round(phone.on("app.open"));
        phone.round(phone.on(ID + ".add"));

        JavaRound.Output out = phone.round(phone.on(ID + ".clear", "ok", true, "yes", true));

        assertEquals(0L, value(RoundRig.view(out, ID), 2, "value"));
    }

    @Test
    void a_no_changes_nothing_and_draws_nothing() {
        RoundRig phone = phone();
        phone.round(phone.on("app.open"));

        JavaRound.Output out = phone.round(phone.on(ID + ".clear", "ok", true, "yes", false));

        assertEquals(
            java.util.Arrays.asList(Map.of(), null),
            java.util.Arrays.asList(
                out.outbox()
                    .get("views"),
                out.state()));
    }

    @Test
    void a_note_from_the_network_is_shown_saved_and_notified() {
        RoundRig phone = phone();
        phone.round(phone.on("app.open"));

        JavaRound.Output out = phone.round(phone.remote(ID + ".set", "Hello", 3));

        assertEquals(
            List.of(
                "Hello",
                List.of(Map.of("ack", 3L, "verdict", "ok")),
                Map.of("effect", "phone.notify", "key", "note", "title", "Note from 77", "text", "Hello", "app", ID)),
            List.of(
                value(RoundRig.view(out, ID), 1, "value"),
                RoundRig.list(out, "verdicts"),
                RoundRig.list(out, "effects")
                    .get(0)));
    }

    @Test
    void a_note_that_isnt_text_is_bad_data_and_never_reaches_the_handler() {
        RoundRig phone = phone();
        phone.round(phone.on("app.open"));

        JavaRound.Output out = phone.round(phone.remote(ID + ".set", 5L, 4));

        assertEquals(
            List.of(
                List.of(Map.of("ack", 4L, "verdict", "bad_data")),
                List.of("dropped " + ID + ".set: its data doesn't fit: a string, not an integer")),
            List.of(RoundRig.list(out, "verdicts"), RoundRig.lines(out)));
    }

    @Test
    void with_net_switched_off_a_note_from_the_network_is_refused() {
        RoundRig phone = phone();
        phone.uses.remove("net");
        phone.round(phone.on("app.open"));

        JavaRound.Output out = phone.round(phone.remote(ID + ".set", "Hello", 5));

        assertEquals(List.of(Map.of("ack", 5L, "verdict", "refused")), RoundRig.list(out, "verdicts"));
    }

    @Test
    void it_starts_from_what_it_saved() {
        RoundRig phone = phone();
        phone.files.files.put(ID + "/state", Values.encode(Map.of("note", "kept", "count", 4L)));

        JavaRound.Output out = phone.round(phone.on("app.open"));

        assertEquals(
            List.of("kept", 4L),
            List.of(value(RoundRig.view(out, ID), 1, "value"), value(RoundRig.view(out, ID), 2, "value")));
    }
}
