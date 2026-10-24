package com.enn3developer.becom.logic.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** Sends waiting for their receivers' verdicts, as docs/app-api.md §5.1 has them. */
class AcksTest {

    private static final Map<Object, Object> SENT = Map.of("type", "chat.sent");

    @Test
    void a_verdict_finds_the_send_it_answers() {
        Acks acks = new Acks();
        long id = acks.open(1234, "chat", SENT, "net.send", 300);

        assertEquals(new Acks.Pending(id, 1234, "chat", SENT, "net.send", 300), acks.close(id));
    }

    @Test
    void a_second_verdict_for_one_send_finds_nothing() {
        Acks acks = new Acks();
        long id = acks.open(1234, "chat", SENT, "net.send", 300);
        acks.close(id);

        assertNull(acks.close(id));
    }

    @Test
    void sends_past_their_deadline_time_out_in_the_order_they_were_sent() {
        Acks acks = new Acks();
        long first = acks.open(1234, "chat", SENT, "net.send", 300);
        long later = acks.open(5678, null, null, "send", 200);
        acks.open(1234, "chat", SENT, "net.send", 400);

        List<Acks.Pending> expired = acks.expired(300);

        assertEquals(
            List.of(first, later),
            expired.stream()
                .map(Acks.Pending::id)
                .toList());
    }

    @Test
    void a_verdict_after_the_timeout_finds_nothing() {
        Acks acks = new Acks();
        long id = acks.open(1234, "chat", SENT, "net.send", 300);
        acks.expired(300);

        assertNull(acks.close(id));
    }

    @Test
    void ids_go_on_after_a_restore_and_are_never_reused() {
        Acks saved = new Acks();
        saved.open(1234, "chat", SENT, "net.send", 300);
        long last = saved.open(1234, "chat", SENT, "net.send", 300);
        saved.close(last);
        Acks acks = new Acks();
        acks.restoreLast(saved.last());

        assertEquals(last + 1, acks.open(1234, "chat", SENT, "net.send", 300));
    }

    @Test
    void forgetting_an_app_drops_only_its_sends() {
        Acks acks = new Acks();
        acks.open(1234, "chat", SENT, "net.send", 300);
        long other = acks.open(1234, "notes", null, "net.send", 300);

        acks.forget(1234, "chat");

        assertEquals(
            List.of(other),
            acks.all()
                .stream()
                .map(Acks.Pending::id)
                .toList());
    }
}
