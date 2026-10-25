package com.enn3developer.becom.gui.phone.widget;

import static com.enn3developer.becom.logic.app.Trees.seq;
import static com.enn3developer.becom.logic.app.Trees.w;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.enn3developer.becom.api.Use;
import com.enn3developer.becom.gui.paint.Font;
import com.enn3developer.becom.gui.paint.Glyphs;
import com.enn3developer.becom.logic.app.AppTree;

/** The widget renderer's layout pass (docs/app-api.md §8.5), with no client: boxes from trees. */
class LayoutTest {

    // Every character 6 board pixels wide, at any size.
    static final Font FONT = (text, size) -> 6 * text.length();
    static final Client CLIENT = new Client() {

        @Override
        public Look.App app(String id) {
            return null;
        }

        @Override
        public String key(String bind) {
            return "N";
        }

        @Override
        public IDrawable video() {
            return null;
        }
    };

    /** The one widget of a checked page. */
    static AppTree.Node widget(Map<Object, Object> widget) {
        return AppTree.page(seq(widget), "Notes", EnumSet.allOf(Use.class))
            .children()
            .get(0);
    }

    private static Layout laidOut(AppTree.Node node, Box box, View view) {
        return Layout.of(node, box, PhoneStyle.SCREEN, FONT, 0, view, CLIENT);
    }

    private static Box boxAt(Layout layout, String at) {
        for (Layout.Placed p : layout.placed()) if (p.at()
            .equals(at)) return p.box();
        return null;
    }

    @Test
    void a_row_gives_text_its_own_width_and_shares_what_is_left_among_its_buttons() {
        AppTree.Node row = widget(
            w(
                "row",
                "gap",
                4L,
                w("text", "text", "ab"),
                w("button", "text", "Add", "on", "notes.add"),
                w("button", "text", "Clear", "on", "notes.clear")));

        Layout layout = laidOut(row, new Box(0, 0, 200, 60), new View());

        // 200 less two gaps of 4 and the text's 12: 180, 90 each.
        assertEquals(List.of(0f, 12f), List.of(boxAt(layout, "1").x(), boxAt(layout, "1").w()), "the text");
        assertEquals(List.of(16f, 90f), List.of(boxAt(layout, "2").x(), boxAt(layout, "2").w()), "the first button");
        assertEquals(List.of(110f, 90f), List.of(boxAt(layout, "3").x(), boxAt(layout, "3").w()), "the second button");
    }

    @Test
    void a_list_turned_to_its_second_page_places_its_rows_by_where_they_are_in_the_list() {
        AppTree.Node list = widget(
            w(
                "list",
                "key",
                "calls",
                "rows",
                2L,
                "paged",
                true,
                w("text", "text", "a"),
                w("text", "text", "b"),
                w("text", "text", "c"),
                w("text", "text", "d"),
                w("text", "text", "e")));
        View view = new View();
        view.setOffset("kcalls", 1);

        Layout layout = laidOut(list, new Box(0, 0, 200, 300), view);

        List<String> placed = new ArrayList<>();
        for (Layout.Placed p : layout.placed()) placed.add(p.at());
        assertEquals(List.of("", "3", "4"), placed);
    }

    @Test
    void every_kind_of_widget_the_check_lets_through_has_a_painter() {
        assertEquals(
            Set.of(),
            Painters.missing(
                AppTree.schema()
                    .keySet()));
    }

    @Test
    void every_glyph_the_check_lets_through_is_drawn() {
        List<String> glyphs = new ArrayList<>();
        for (Object rules : AppTree.schema()
            .values()) {
            Object choices = ((Map<?, ?>) ((Map<?, ?>) rules).get("fields")).get("glyph");
            if (choices instanceof Map<?, ?>names) for (Object name : names.values()) glyphs.add((String) name);
        }

        assertDoesNotThrow(() -> glyphs.forEach(Glyphs::named));
    }
}
