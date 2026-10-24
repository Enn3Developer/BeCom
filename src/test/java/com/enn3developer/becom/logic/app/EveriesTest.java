package com.enn3developer.becom.logic.app;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * A Java app's {@code timer.every}s (docs/app-api.md §6.4): one per key, firing in their keys' order and again a
 * period on, kept across rounds and restarts, and gone at a cold start.
 */
class EveriesTest {

    private static Map<Object, Object> msg(String type) {
        return Map.of("type", type);
    }

    private static List<Object> types(List<Map<Object, Object>> fired) {
        return fired.stream()
            .map(m -> m.get("type"))
            .toList();
    }

    @Test
    void the_ones_due_fire_in_their_keys_order() {
        Everies everies = new Everies();
        everies.set("b", 1, msg("notes.b"), 0);
        everies.set("a", 2, msg("notes.a"), 0);

        assertEquals(List.of("notes.a", "notes.b"), types(everies.due(2)));
    }

    @Test
    void one_that_fired_is_due_again_a_period_after_it_did() {
        Everies everies = new Everies();
        everies.set("tick", 1, msg("notes.tick"), 0);

        everies.due(5);

        assertEquals(6.0, everies.next());
    }

    @Test
    void a_copy_changes_without_changing_what_it_was_copied_from() {
        Everies everies = new Everies();
        everies.set("tick", 1, msg("notes.tick"), 0);

        Everies copy = everies.copy();
        copy.cancel("tick");

        assertEquals(List.of(1.0, Double.NaN), List.of(everies.next(), copy.next()));
    }

    @Test
    void timers_restored_fire_as_they_were_set_to() {
        Everies everies = new Everies();

        everies.restore(new Everies.Every("tick", 2, msg("notes.tick"), 10));

        assertEquals(List.of("notes.tick"), types(everies.due(10)));
    }

    @Test
    void a_timer_set_without_a_key_after_a_restore_takes_none_of_the_restored_ones_place() {
        Everies everies = new Everies();
        everies.set(null, 1, msg("notes.first"), 0);
        Everies restored = new Everies();
        for (Everies.Every every : everies.all()) restored.restore(every);

        restored.set(null, 1, msg("notes.second"), 0);

        assertEquals(List.of("notes.first", "notes.second"), types(restored.due(1)));
    }

    @Test
    void a_cleared_one_has_none() {
        Everies everies = new Everies();
        everies.set("tick", 1, msg("notes.tick"), 0);

        everies.clear();

        assertEquals(List.of(), everies.all());
    }
}
