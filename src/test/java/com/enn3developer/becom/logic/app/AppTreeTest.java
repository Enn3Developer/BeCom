package com.enn3developer.becom.logic.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

/** The widget rules of docs/app-api.md §8, and the message rules of §4, as AppTree checks a view. */
class AppTreeTest {

    private static final Set<AppManifest.Use> NO_USES = EnumSet.noneOf(AppManifest.Use.class);

    /** A widget as Lua hands it over: its type, its fields, then its children 1, 2, 3... */
    private static Map<Object, Object> w(String type, Object... fieldsThenChildren) {
        Map<Object, Object> t = new LinkedHashMap<>();
        t.put("type", type);
        int i = 0;
        long child = 0;
        while (i < fieldsThenChildren.length) {
            if (fieldsThenChildren[i] instanceof String name && i + 1 < fieldsThenChildren.length) {
                t.put(name, fieldsThenChildren[i + 1]);
                i += 2;
            } else {
                t.put(++child, fieldsThenChildren[i++]);
            }
        }
        return t;
    }

    /** A sequence, as Lua sends one: keyed 1, 2, 3... */
    private static Map<Object, Object> seq(Object... items) {
        Map<Object, Object> t = new LinkedHashMap<>();
        for (int i = 0; i < items.length; i++) t.put((long) i + 1, items[i]);
        return t;
    }

    private static AppTree.Node page(Object view) {
        return AppTree.page(view, "Notes", NO_USES);
    }

    private static String refusal(Object view) {
        return assertThrows(AppTree.Invalid.class, () -> page(view)).getMessage();
    }

    @Test
    void a_plain_list_of_widgets_is_a_page_titled_with_the_apps_name() {
        AppTree.Node page = page(seq(w("text", "text", "hi")));

        assertEquals("Notes", page.text("title"));
        assertEquals(
            "text",
            page.children()
                .get(0)
                .type());
    }

    @Test
    void an_unknown_widget_is_refused_by_where_it_is() {
        assertEquals("2: there's no widget ui.buton", refusal(seq(w("text", "text", "a"), w("buton"))));
    }

    @Test
    void an_unknown_field_is_refused() {
        assertEquals(
            "1 (ui.button): ui.button has no field 'lable'",
            refusal(seq(w("button", "lable", "Add", "on", "notes.add"))));
    }

    @Test
    void a_field_of_the_wrong_type_is_refused() {
        assertEquals("1 (ui.text).text is a boolean, not text", refusal(seq(w("text", "text", true))));
    }

    @Test
    void an_unknown_value_is_refused() {
        assertEquals(
            "1 (ui.text).tone is 'pink', not one of [plain, dim, good, info, warn, bad, accent]",
            refusal(seq(w("text", "text", "a", "tone", "pink"))));
    }

    @Test
    void a_missing_required_field_is_refused() {
        assertEquals("1 (ui.button): ui.button needs 'on'", refusal(seq(w("button", "text", "Add"))));
    }

    @Test
    void text_past_the_limit_is_cut_with_an_ellipsis() {
        String long300 = "x".repeat(300);

        AppTree.Node page = page(seq(w("text", "text", long300)));

        assertEquals(
            "x".repeat(255) + "…",
            page.children()
                .get(0)
                .text("text"));
    }

    @Test
    void a_clickable_widget_in_a_list_needs_a_key() {
        assertEquals(
            "1.1 (ui.button): a widget you can click in a list needs a key",
            refusal(seq(w("list", w("button", "text", "Pick", "on", "x.pick")))));
    }

    @Test
    void text_in_a_list_needs_no_key() {
        AppTree.Node page = page(seq(w("list", w("text", "text", "one"), w("text", "text", "two"))));

        assertEquals(
            2,
            page.children()
                .get(0)
                .children()
                .size());
    }

    @Test
    void an_entry_with_nothing_to_tap_needs_no_key_in_a_list() {
        AppTree.Node page = page(seq(w("list", w("entry", "text", "Alice"))));

        assertEquals(
            "entry",
            page.children()
                .get(0)
                .children()
                .get(0)
                .type());
    }

    @Test
    void a_key_used_twice_is_refused() {
        assertEquals(
            "2 (ui.button): key 'add' is used twice",
            refusal(
                seq(
                    w("button", "text", "A", "on", "x.a", "key", "add"),
                    w("button", "text", "B", "on", "x.b", "key", "add"))));
    }

    @Test
    void layouts_nest_four_deep() {
        Map<Object, Object> four = w("row", w("column", w("row", w("column", w("text", "text", "deep")))));

        assertEquals(
            "row",
            page(seq(four)).children()
                .get(0)
                .type());
    }

    @Test
    void a_fifth_layout_is_refused() {
        Map<Object, Object> five = w("row", w("column", w("row", w("column", w("row")))));

        assertEquals("1.1.1.1.1 (ui.row): layouts nest only 4 deep", refusal(seq(five)));
    }

    @Test
    void a_list_in_a_list_is_refused() {
        assertEquals("1.1 (ui.list): a list can't be inside another list", refusal(seq(w("list", w("list")))));
    }

    @Test
    void a_page_inside_a_widget_is_refused() {
        assertEquals("1.1 (ui.page): it can't be inside another widget", refusal(seq(w("row", w("page")))));
    }

    @Test
    void a_widget_holding_widgets_it_cant_is_refused() {
        assertEquals(
            "1 (ui.text): ui.text holds no widgets",
            refusal(seq(w("text", "text", "a", w("text", "text", "b")))));
    }

    @Test
    void a_gap_in_the_children_is_refused() {
        Map<Object, Object> row = w("row", w("text", "text", "a"));
        row.put(3L, w("text", "text", "c"));

        assertEquals("1 (ui.row): a gap before widget 3", refusal(seq(row)));
    }

    @Test
    void a_message_in_a_system_namespace_is_refused() {
        assertEquals(
            "1 (ui.button).on: 'app.start' is in the system's app namespace",
            refusal(seq(w("button", "text", "Go", "on", "app.start"))));
    }

    @Test
    void a_malformed_message_name_is_refused() {
        assertEquals(
            "1 (ui.button).on: 'add' isn't a message name: dotted words, like notes.add",
            refusal(seq(w("button", "text", "Go", "on", "add"))));
    }

    @Test
    void a_message_table_keeps_its_fields() {
        Map<Object, Object> pick = new LinkedHashMap<>();
        pick.put("type", "list.pick");
        pick.put("n", 3L);

        AppTree.Node page = page(seq(w("button", "text", "Third", "on", pick)));

        assertEquals(
            Map.of("type", "list.pick", "n", 3L),
            page.children()
                .get(0)
                .message("on"));
    }

    @Test
    void a_message_name_becomes_a_table_with_its_type() {
        AppTree.Node page = page(seq(w("button", "text", "Add", "on", "notes.add")));

        assertEquals(
            Map.of("type", "notes.add"),
            page.children()
                .get(0)
                .message("on"));
    }

    @Test
    void video_needs_the_calls_use() {
        assertEquals("1 (ui.video): it needs the calls use", refusal(seq(w("video"))));
    }

    @Test
    void video_shows_with_the_calls_use() {
        AppTree.Node page = AppTree.page(seq(w("video")), "Phone", EnumSet.of(AppManifest.Use.CALLS));

        assertEquals(
            "video",
            page.children()
                .get(0)
                .type());
    }

    @Test
    void a_fraction_a_hair_past_one_is_one() {
        AppTree.Node page = page(seq(w("progress", "value", 1.0000000001)));

        assertEquals(
            1.0,
            page.children()
                .get(0)
                .number("value", -1));
    }

    @Test
    void a_fraction_past_one_is_refused() {
        assertEquals("1 (ui.progress).value is 1.5, not 0 to 1", refusal(seq(w("progress", "value", 1.5))));
    }

    @Test
    void a_number_shows_as_text_where_text_goes() {
        AppTree.Node page = page(seq(w("value", "text", "Counter", "value", 3L)));

        assertEquals(
            "3",
            page.children()
                .get(0)
                .text("value"));
    }

    @Test
    void the_foot_holds_widgets_addressed_from_foot() {
        Map<Object, Object> view = w("page", "foot", seq(w("button", "text", "Go", "on", "x.go", "lable", "y")));

        assertEquals("foot.1 (ui.button): ui.button has no field 'lable'", refusal(view));
    }

    @Test
    void a_button_on_the_hud_is_refused() {
        Object panels = seq(w("hud", w("button", "text", "x", "on", "x.y")));

        AppTree.Invalid e = assertThrows(AppTree.Invalid.class, () -> AppTree.hud(panels, NO_USES));
        assertEquals("panel 1.1 (ui.button): it can't be on the HUD", e.getMessage());
    }

    @Test
    void a_keycap_goes_only_on_the_hud() {
        assertEquals("1 (ui.keycap): it goes only on the HUD", refusal(seq(w("keycap", "bind", "phone"))));
    }

    @Test
    void the_hud_takes_panels_of_hud_widgets() {
        Object panels = seq(w("hud", "anchor", "corner", w("text", "text", "Ringing"), w("keycap", "bind", "phone")));

        List<AppTree.Node> hud = AppTree.hud(panels, NO_USES);

        assertEquals(
            List.of("text", "keycap"),
            hud.get(0)
                .children()
                .stream()
                .map(AppTree.Node::type)
                .toList());
    }

    @Test
    void no_hud_is_no_panels() {
        assertEquals(List.of(), AppTree.hud(null, NO_USES));
    }

    @Test
    void the_schema_names_a_fields_choices_and_what_is_required() {
        Map<?, ?> button = (Map<?, ?>) AppTree.schema()
            .get("button");

        assertEquals(seq("on"), button.get("required"));
        assertEquals(
            seq("plain", "go", "warn", "danger", "on", "flat", "key"),
            ((Map<?, ?>) button.get("fields")).get("style"));
        assertEquals("message", ((Map<?, ?>) button.get("fields")).get("on"));
    }

    @Test
    void flattened_widgets_that_take_clicks_are_named_by_view_and_address() {
        AppTree.Node page = page(
            seq(w("row", w("button", "text", "A", "on", "x.a"), w("button", "text", "B", "on", "x.b", "key", "b"))));

        List<FlatTree.Widget> flat = FlatTree.flatten(page, 7);

        assertEquals(
            List.of("", "7:1.1", "7:b"),
            flat.stream()
                .map(FlatTree.Widget::id)
                .toList());
    }
}
