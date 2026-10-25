package com.enn3developer.becom.gui.phone.widget;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.enn3developer.becom.gui.paint.Font;
import com.enn3developer.becom.logic.app.AppTree;

/**
 * Where the HUD's panels go (docs/app-api.md §8.6), in HUD board pixels: panels at the same anchor stack away from
 * it in the order they came, at most {@code hudPanels} of them, and one shown only while its phone is held waits
 * while it isn't. Pure, as the layout is: the client tells it where its screen's anchors are.
 */
public final class HudLayout {

    /**
     * The screen, {@code w} by {@code h}: which corner {@code "corner"} is, where the hotbar's right side ends past
     * the signal bars, where the rows over the hotbar start, and the video window's box, or null while it's hidden.
     */
    public record Screen(float w, float h, String corner, float hotbarRight, float hotbarTop, Box video) {}

    /** A panel an app returned, with its app's accent. */
    public record Panel(AppTree.Node node, int accent) {}

    /** A panel where it's drawn. */
    public record Shown(AppTree.Node node, int accent, Box box) {}

    private HudLayout() {}

    /** Where {@code panels} go on {@code screen}, at most {@code limit} at each anchor; {@code held}: the phone is. */
    public static List<Shown> place(List<Panel> panels, Screen screen, int limit, boolean held, Font font, long now,
        Client client) {
        PhoneStyle s = PhoneStyle.HUD;
        Map<String, List<Panel>> stacks = new LinkedHashMap<>();
        for (Panel panel : panels) {
            if ("held".equals(
                panel.node()
                    .text("when"))
                && !held) continue;
            String anchor = panel.node()
                .text("anchor");
            if (anchor == null || "corner".equals(anchor)) anchor = screen.corner();
            List<Panel> stack = stacks.computeIfAbsent(anchor, k -> new ArrayList<>());
            if (stack.size() < limit) stack.add(panel);
        }
        float max = Math.min(s.panelWidth, screen.w() - 2 * s.margin);
        List<Shown> shown = new ArrayList<>();
        for (Map.Entry<String, List<Panel>> stack : stacks.entrySet()) {
            Stacking at = start(stack.getKey(), screen, s);
            for (Panel panel : stack.getValue()) {
                Size size = Layout.measure(panel.node(), max, s, font, now, client);
                shown.add(new Shown(panel.node(), panel.accent(), at.next(size, s.panelGap)));
            }
        }
        return shown;
    }

    /**
     * Where a stack starts and which way it grows: {@code x, y} is its corner's point, {@code right} and
     * {@code down} whether panels grow from it right and down, and {@code across} whether the stack grows sideways.
     */
    private static final class Stacking {

        float x;
        float y;
        final boolean right;
        final boolean down;
        final boolean across;
        // Centred on x, for over the hotbar.
        final boolean centred;

        Stacking(float x, float y, boolean right, boolean down, boolean across, boolean centred) {
            this.x = x;
            this.y = y;
            this.right = right;
            this.down = down;
            this.across = across;
            this.centred = centred;
        }

        Box next(Size size, float gap) {
            float left = centred ? x - size.w() / 2 : right ? x : x - size.w();
            float top = down ? y : y - size.h();
            if (across) x += right ? size.w() + gap : -size.w() - gap;
            else y += down ? size.h() + gap : -size.h() - gap;
            return new Box(left, top, size.w(), size.h());
        }
    }

    private static Stacking start(String anchor, Screen screen, PhoneStyle s) {
        float m = s.margin;
        return switch (anchor) {
            case "hotbar_right" -> new Stacking(screen.hotbarRight() + m, screen.h() - m, true, false, true, false);
            case "hotbar_above" -> new Stacking(screen.w() / 2, screen.hotbarTop() - m, true, false, false, true);
            default -> corner(anchor, screen, m);
        };
    }

    /** A corner's stack, grown away from it: under the video window, and along its edge, when it's there. */
    private static Stacking corner(String anchor, Screen screen, float m) {
        boolean right = anchor.endsWith("right");
        boolean bottom = anchor.startsWith("bottom");
        float x = right ? screen.w() - m : m;
        float y = bottom ? screen.h() - m : m;
        Box video = screen.video();
        if (video != null && anchor.equals(screen.corner())) {
            x = right ? video.right() : video.x();
            y = bottom ? video.y() - m : video.bottom() + m;
        }
        return new Stacking(x, y, !right, !bottom, false, false);
    }
}
