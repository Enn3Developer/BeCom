package com.enn3developer.becom.logic.me;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

/** What an app names a thing in an ME network by: a key, or an id (docs/app-api.md §6.6). */
class MeWhatTest {

    @Test
    void ids_and_keys_name_an_item_by_its_registry_name_meta_and_nbt_or_a_fluid() {
        List<MeWhat> parsed = Arrays.asList(
            MeWhat.parse("minecraft:iron_ingot"),
            MeWhat.parse("gregtech:gt.metaitem.01:11305"),
            MeWhat.parse("minecraft:written_book:0#1f2e"),
            MeWhat.parse("fluid:water"),
            MeWhat.parse("iron_ingot"));

        assertEquals(
            Arrays.asList(
                MeWhat.item("minecraft:iron_ingot", 0, null),
                MeWhat.item("gregtech:gt.metaitem.01", 11305, null),
                MeWhat.item("minecraft:written_book", 0, "1f2e"),
                MeWhat.fluid("water"),
                null),
            parsed);
    }
}
