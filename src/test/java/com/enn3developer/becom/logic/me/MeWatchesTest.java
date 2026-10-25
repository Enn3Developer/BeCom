package com.enn3developer.becom.logic.me;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** A watch fires once when its amount is past its limit, and again only after it was back (docs/app-api.md §6.6). */
class MeWatchesTest {

    private static final String IRON = "minecraft:iron_ingot:0";

    private static MeEntry iron(long amount) {
        return new MeEntry(IRON, MeEntry.ITEM, "minecraft:iron_ingot", 0, "Iron Ingot", amount, false);
    }

    @Test
    void a_watch_fires_once_past_its_limit_and_again_only_after_it_was_back() {
        MeWatches watches = new MeWatches();
        watches.set("stock", "iron", IRON, true, 10, Map.of("type", "stock.low"), 16);
        List<Long> fired = new ArrayList<>();

        for (long amount : new long[] { 5, 4, 10, 3 })
            for (MeWatches.Fired f : watches.check("stock", what -> iron(amount))) fired.add(
                f.entry()
                    .amount());

        assertEquals(List.of(5L, 3L), fired);
    }

    @Test
    void a_key_set_again_replaces_its_watch_and_one_past_the_most_is_refused() {
        MeWatches watches = new MeWatches();
        watches.set("stock", "iron", IRON, true, 10, Map.of("type", "stock.low"), 2);
        watches.set("stock", null, IRON, false, 99, Map.of("type", "stock.high"), 2);

        boolean replaced = watches.set("stock", "iron", IRON, true, 20, Map.of("type", "stock.low"), 2);
        boolean third = watches.set("stock", "gold", IRON, true, 5, Map.of("type", "stock.low"), 2);

        assertEquals(List.of(true, false, 2), List.of(replaced, third, watches.count("stock")));
    }
}
