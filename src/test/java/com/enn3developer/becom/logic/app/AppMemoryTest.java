package com.enn3developer.becom.logic.app;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * A Java app's memory on a phone (docs/app-api.md §1.4): a cold start wipes its state and its timers, and leaves what
 * it was told of the screen, as BeCom OS does a Lua app's.
 */
class AppMemoryTest {

    @Test
    void a_wipe_takes_the_state_and_the_timers_and_leaves_what_it_was_told_of_the_screen() {
        AppMemory memory = new AppMemory();
        memory.setState(new byte[] { 1 });
        memory.setShown(true);
        memory.everies()
            .set("tick", 1, Map.of("type", "notes.tick"), 0);

        memory.wipe();

        assertEquals(
            Arrays.asList(null, true, List.of()),
            Arrays.asList(
                memory.state(),
                memory.shown(),
                memory.everies()
                    .all()));
    }

    @Test
    void it_has_started_once_it_has_a_state() {
        AppMemory memory = new AppMemory();
        boolean before = memory.started();

        memory.setState(new byte[] { 1 });

        assertEquals(List.of(false, true), List.of(before, memory.started()));
    }
}
