package com.enn3developer.becom.gui.phone.widget;

import static com.enn3developer.becom.logic.app.Trees.seq;
import static com.enn3developer.becom.logic.app.Trees.w;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.enn3developer.becom.api.Use;
import com.enn3developer.becom.logic.app.AppTree;

/** Where the HUD's panels go (docs/app-api.md §8.6). */
class HudLayoutTest {

    private static final float MARGIN = PhoneStyle.HUD.margin;
    private static final float GAP = PhoneStyle.HUD.panelGap;

    private static HudLayout.Panel panel(String anchor, String text) {
        AppTree.Node node = AppTree
            .hud(seq(w("hud", "anchor", anchor, w("text", "text", text))), EnumSet.allOf(Use.class))
            .get(0);
        return new HudLayout.Panel(node, 0x55ff55);
    }

    private static List<HudLayout.Shown> place(HudLayout.Screen screen, int limit, HudLayout.Panel... panels) {
        return HudLayout.place(List.of(panels), screen, limit, false, LayoutTest.FONT, 0, LayoutTest.CLIENT);
    }

    @Test
    void panels_at_an_anchor_stack_away_from_it_and_those_past_the_limit_wait() {
        HudLayout.Screen screen = new HudLayout.Screen(800, 600, "top_right", 500, 520, null);

        List<HudLayout.Shown> shown = place(
            screen,
            2,
            panel("top_right", "first"),
            panel("top_right", "second"),
            panel("top_right", "third"));

        assertEquals(2, shown.size(), "panels shown");
        Box first = shown.get(0)
            .box();
        Box second = shown.get(1)
            .box();
        assertEquals(List.of(800 - MARGIN, MARGIN), List.of(first.right(), first.y()), "the first, in the corner");
        assertEquals(
            List.of(800 - MARGIN, first.bottom() + GAP),
            List.of(second.right(), second.y()),
            "the second, under it");
    }

    @Test
    void the_corner_is_the_video_corner_and_its_panels_stack_past_the_video_window() {
        Box video = new Box(5, 300, 100, 75);
        HudLayout.Screen screen = new HudLayout.Screen(800, 400, "bottom_left", 500, 320, video);

        Box ring = place(screen, 3, panel("corner", "Ann is calling")).get(0)
            .box();

        assertEquals(List.of(5f, 300 - MARGIN), List.of(ring.x(), ring.bottom()));
    }
}
