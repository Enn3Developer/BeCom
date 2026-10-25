package com.enn3developer.becom.logic.me;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** A page of an ME network's stock, as {@code me.items} asks for it (docs/app-api.md §6.6). */
class MeQueryTest {

    private static MeEntry item(String name, long amount) {
        String id = "minecraft:" + name.toLowerCase()
            .replace(' ', '_');
        return new MeEntry(id + ":0", MeEntry.ITEM, id, 0, name, amount, false);
    }

    private static final List<MeEntry> STOCK = List.of(
        item("Iron Ingot", 40),
        item("Dirt", 900),
        item("Iron Block", 40),
        item("Iron Ore", 7),
        new MeEntry("fluid:iron", MeEntry.FLUID, "fluid:iron", 0, "Molten Iron", 5000, false));

    private static List<String> names(MeQuery.Page page) {
        return page.items()
            .stream()
            .map(MeEntry::name)
            .toList();
    }

    @Test
    void items_whose_names_have_the_search_in_any_case_come_the_most_first_and_then_by_name() {
        MeQuery query = MeQuery.of(Map.of("kind", "item", "search", "IRON"));

        assertEquals(List.of("Iron Block", "Iron Ingot", "Iron Ore"), names(query.apply(STOCK)));
    }

    @Test
    void a_page_past_the_last_is_the_last() {
        MeQuery query = MeQuery.of(Map.of("sort", "name", "page", 9L, "per_page", 2L));

        MeQuery.Page page = query.apply(STOCK);

        assertEquals(
            List.of(List.of("Molten Iron"), 2, 3, 5),
            List.of(names(page), page.page(), page.pages(), page.total()));
    }

    @Test
    void a_field_a_query_has_none_of_is_refused() {
        IllegalArgumentException e = assertThrows(
            IllegalArgumentException.class,
            () -> MeQuery.of(Map.of("perpage", 8L)));

        assertEquals("a query has no field perpage", e.getMessage());
    }
}
