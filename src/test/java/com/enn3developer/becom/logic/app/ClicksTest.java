package com.enn3developer.becom.logic.app;

import static com.enn3developer.becom.logic.app.Trees.seq;
import static com.enn3developer.becom.logic.app.Trees.w;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.EnumSet;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.enn3developer.becom.api.Use;

/**
 * What a click sends (docs/app-api.md §4.3), and which clicks survive a redraw (§10.1): one by key does, one by place
 * on an older view is dropped.
 */
class ClicksTest {

    private static AppTree.Node page(Object... widgets) {
        return AppTree.page(seq(widgets), "Notes", EnumSet.noneOf(Use.class));
    }

    private static Map<Object, Object> msg(Object... pairs) {
        Map<Object, Object> m = new java.util.LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) m.put(pairs[i], pairs[i + 1]);
        return m;
    }

    @Test
    void a_button_sends_its_message_as_given() {
        AppTree.Node view = page(w("button", "text", "Add", "on", "notes.add"));

        assertEquals(msg("type", "notes.add"), Clicks.message(view, 3, "3:p1", ""));
    }

    @Test
    void a_message_given_as_a_table_keeps_its_data() {
        AppTree.Node view = page(w("button", "text", "Pick", "on", msg("type", "list.pick", "n", 3L)));

        assertEquals(msg("type", "list.pick", "n", 3L), Clicks.message(view, 3, "3:p1", ""));
    }

    @Test
    void a_click_by_place_on_an_older_view_is_dropped() {
        AppTree.Node view = page(w("button", "text", "Add", "on", "notes.add"));

        assertNull(Clicks.message(view, 4, "3:p1", ""));
    }

    @Test
    void a_click_by_key_on_an_older_view_still_finds_its_widget_where_it_went() {
        AppTree.Node redrawn = page(
            w("text", "text", "new line"),
            w("button", "text", "Add", "on", "notes.add", "key", "add"));

        assertEquals(msg("type", "notes.add"), Clicks.message(redrawn, 4, "3:kadd", ""));
    }

    @Test
    void a_click_on_a_key_thats_gone_sends_nothing() {
        AppTree.Node redrawn = page(w("button", "text", "Other", "on", "notes.other", "key", "other"));

        assertNull(Clicks.message(redrawn, 4, "3:kadd", ""));
    }

    @Test
    void a_switched_off_widget_sends_nothing() {
        AppTree.Node view = page(w("button", "text", "Add", "on", "notes.add", "enabled", false));

        assertNull(Clicks.message(view, 3, "3:p1", ""));
    }

    @Test
    void a_widget_inside_a_row_is_found_by_its_place() {
        AppTree.Node view = page(
            w("text", "text", "hi"),
            w("row", w("button", "text", "A", "on", "x.a"), w("button", "text", "B", "on", "x.b")));

        assertEquals(msg("type", "x.b"), Clicks.message(view, 3, "3:p2.2", ""));
    }

    @Test
    void a_widget_in_the_pages_foot_is_found_by_its_place() {
        Map<Object, Object> table = w("page", "title", "Notes", "foot", seq(w("button", "text", "Rm", "on", "x.rm")));
        AppTree.Node view = AppTree.page(table, "Notes", EnumSet.noneOf(Use.class));

        assertEquals(msg("type", "x.rm"), Clicks.message(view, 3, "3:pfoot.1", ""));
    }

    @Test
    void a_toggle_sends_what_it_was_switched_to() {
        AppTree.Node view = page(w("toggle", "text", "Net", "value", true, "on", "x.net"));

        assertEquals(msg("type", "x.net", "value", false), Clicks.message(view, 3, "3:p1", "false"));
    }

    @Test
    void an_input_sends_its_text() {
        AppTree.Node view = page(w("input", "hint", "Write a note", "on", "notes.edit"));

        assertEquals(msg("type", "notes.edit", "value", "buy milk"), Clicks.message(view, 3, "3:p1", "buy milk"));
    }

    @Test
    void a_number_input_sends_an_integer_for_a_whole_number() {
        AppTree.Node view = page(w("input", "kind", "number", "on", "chat.to"));

        assertEquals(msg("type", "chat.to", "value", 1234L), Clicks.message(view, 3, "3:p1", "1234"));
    }

    @Test
    void a_number_input_sends_nothing_for_text_that_isnt_a_number() {
        AppTree.Node view = page(w("input", "kind", "number", "on", "chat.to"));

        assertNull(Clicks.message(view, 3, "3:p1", "twelve"));
    }

    @Test
    void a_steppers_plus_adds_its_step() {
        AppTree.Node view = page(w("stepper", "value", 2L, "min", 0L, "max", 10L, "step", 2L, "on", "x.vol"));

        assertEquals(msg("type", "x.vol", "value", 4L), Clicks.message(view, 3, "3:p1|+", ""));
    }

    @Test
    void a_steppers_minus_stops_at_its_min() {
        AppTree.Node view = page(w("stepper", "value", 1L, "min", 0L, "max", 10L, "step", 2L, "on", "x.vol"));

        assertEquals(msg("type", "x.vol", "value", 0L), Clicks.message(view, 3, "3:p1|-", ""));
    }

    @Test
    void a_half_step_sends_a_float() {
        AppTree.Node view = page(w("stepper", "value", 1L, "min", 0L, "max", 10L, "step", 0.5, "on", "x.vol"));

        assertEquals(msg("type", "x.vol", "value", 1.5), Clicks.message(view, 3, "3:p1|+", ""));
    }

    @Test
    void a_choice_sends_the_key_of_the_option_clicked() {
        Object options = seq(msg("key", "tl", "text", "Top left"), msg("key", "br", "text", "Bottom right"));
        AppTree.Node view = page(w("choice", "value", "tl", "options", options, "on", "x.corner"));

        assertEquals(msg("type", "x.corner", "value", "br"), Clicks.message(view, 3, "3:p1|br", ""));
    }

    @Test
    void a_choice_sends_nothing_for_an_option_it_doesnt_have() {
        Object options = seq(msg("key", "tl", "text", "Top left"));
        AppTree.Node view = page(w("choice", "value", "tl", "options", options, "on", "x.corner"));

        assertNull(Clicks.message(view, 3, "3:p1|zz", ""));
    }

    @Test
    void a_pagers_next_stops_at_the_last_page() {
        AppTree.Node view = page(w("pager", "page", 3L, "pages", 3L, "on", "x.page"));

        assertEquals(msg("type", "x.page", "value", 3L), Clicks.message(view, 3, "3:p1|next", ""));
    }

    @Test
    void an_entrys_action_sends_the_actions_message() {
        Object action = msg("glyph", "phone", "on", "x.call");
        AppTree.Node view = page(
            w("list", w("entry", "text", "Alex", "on", "x.open", "action", action, "key", "alex")));

        assertEquals(msg("type", "x.call"), Clicks.message(view, 3, "3:kalex|action", ""));
    }

    @Test
    void an_entrys_menu_item_sends_that_items_message() {
        Object menu = seq(msg("text", "Call", "on", "x.call"), msg("text", "Block", "on", "x.block"));
        AppTree.Node view = page(w("list", w("entry", "text", "Alex", "menu", menu, "key", "alex")));

        assertEquals(msg("type", "x.block"), Clicks.message(view, 3, "3:kalex|menu.2", ""));
    }

    @Test
    void a_key_holding_the_names_own_marks_is_found_again() {
        AppTree.Node view = page(w("button", "text", "Odd", "on", "x.odd", "key", "a|b%c"));
        AppTree.Node button = view.children()
            .get(0);

        String id = Clicks.id(3, button, "1", null);

        assertEquals(msg("type", "x.odd"), Clicks.message(view, 9, id, ""));
    }

    @Test
    void text_shown_but_not_clickable_sends_nothing() {
        AppTree.Node view = page(w("text", "text", "hi", "key", "hi"));

        assertNull(Clicks.message(view, 3, "3:khi", ""));
    }

    @Test
    void a_name_that_isnt_one_sends_nothing() {
        AppTree.Node view = page(w("button", "text", "Add", "on", "notes.add"));

        assertNull(Clicks.message(view, 3, "garbage", ""));
    }
}
