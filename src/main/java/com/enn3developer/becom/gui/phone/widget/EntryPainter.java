package com.enn3developer.becom.gui.phone.widget;

import java.util.List;
import java.util.Map;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.Font;
import com.enn3developer.becom.gui.paint.Glyphs;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.logic.SignalLevel;
import com.enn3developer.becom.logic.app.AppTree;

/**
 * The boards' row (docs/app-api.md §8.4): a lead (a face, a chip, an item, an app's icon, a glyph or bars), its text
 * with an inline part after it, a grey line under it that wraps twice, and a trail: a chevron with a count, a badge,
 * or the round action button. A tap sends {@code on}, a right click opens its menu.
 */
final class EntryPainter implements WidgetPainter {

    private static final int SUB_LINES = 2;

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        PhoneStyle s = m.style();
        float pad = s.rowPad + (node.bool("padded", false) ? s.padded : 0);
        List<String> sub = sub(node, m.font(), s, textWidth(node, max, s, m.font()));
        float text = s.line(s.body) + sub.size() * (s.rowGap + s.line(s.tiny));
        float min = lead(node, s) > 0 ? s.leadRow : s.row;
        return new Size(max, Math.max(min, 2 * pad + text) + 1);
    }

    @Override
    public boolean stretches(AppTree.Node node) {
        return true;
    }

    @Override
    public void place(AppTree.Node node, String at, Box box, Layout.Place p) {
        if (node.get("on") != null) p.target(node, at, box, null, Layout.Kind.SEND);
        if (node.get("menu") != null) p.target(node, at, box, null, Layout.Kind.MENU);
        if (node.get("action") != null) p.target(node, at, action(box, p.style()), "action", Layout.Kind.SEND);
    }

    private static Box action(Box box, PhoneStyle s) {
        return new Box(box.right() - s.action, box.y() + (box.h() - 1 - s.action) / 2, s.action, s.action);
    }

    /** How big its lead is: 0 for none. */
    private static float lead(AppTree.Node node, PhoneStyle s) {
        if (node.get("player") != null || node.get("chip") != null || node.get("app") != null) return s.lead;
        if (node.get("item") != null) return s.itemIcon;
        if (node.get("glyph") instanceof String g) return Glyphs.named(g)
            .cells() * s.entryGlyphCell;
        if (node.get("bars") != null) return Paint.BARS_WIDTH;
        return 0;
    }

    private static float textX(AppTree.Node node, PhoneStyle s) {
        float lead = lead(node, s);
        return lead == 0 ? 0 : Math.max(lead, s.lead) + s.leadGap;
    }

    private static float trail(AppTree.Node node, PhoneStyle s, Font font) {
        if (node.get("action") != null) return s.action;
        if (node.get("badge") instanceof Map<?, ?>badge)
            return 2 * s.badgePadX + font.width(String.valueOf(badge.get("text")), s.tiny);
        if (node.bool("chevron", false)) {
            float w = s.chevronWidth + 1;
            if (node.get("count") != null) w += s.countGap + font.width(count(node), s.body);
            return w;
        }
        return 0;
    }

    private static float textWidth(AppTree.Node node, float w, PhoneStyle s, Font font) {
        float trail = trail(node, s, font);
        return w - textX(node, s) - (trail > 0 ? trail + s.gap : 0);
    }

    private static String count(AppTree.Node node) {
        return ValuePainter.text(node.get("count"));
    }

    private static List<String> sub(AppTree.Node node, Font font, PhoneStyle s, float w) {
        String sub = node.text("sub");
        if (sub.isEmpty()) return List.of();
        List<String> lines = Paint.wrap(font, sub, s.tiny, w);
        if (lines.size() <= SUB_LINES) return lines;
        return List.of(lines.get(0), Paint.fit(font, String.join(" ", lines.subList(1, lines.size())), s.tiny, w));
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        PhoneStyle s = look.style;
        boolean tappable = node.get("on") != null || node.get("menu") != null;
        if (tappable && look.hovered(node)) c.rect(box.x(), box.y(), box.w(), box.h() - 1, s.hover);
        float middle = box.y() + (box.h() - 1) / 2;
        paintLead(node, c, look, box.x(), middle);
        float x = box.x() + textX(node, s);
        float w = textWidth(node, box.w(), s, c);
        List<String> sub = sub(node, c, s, w);
        float textH = s.line(s.body) + sub.size() * (s.rowGap + s.line(s.tiny));
        float top = Math.round(middle - textH / 2);
        String inline = node.text("inline");
        float inlineW = inline.isEmpty() ? 0 : s.gap + c.width(inline, s.small);
        String text = Paint.fit(c, node.text("text"), s.body, w - inlineW);
        float ty = s.capitals(top, s.line(s.body), s.body);
        c.text(text, x, ty, s.body, s.white);
        if (!inline.isEmpty()) c.text(
            Paint.fit(c, inline, s.small, w - c.width(text, s.body) - s.gap),
            x + c.width(text, s.body) + s.gap,
            s.capitals(top, s.line(s.body), s.small) + 1,
            s.small,
            s.grey);
        float y = top + s.line(s.body);
        int subColour = s.tone(node.text("sub_tone"), look.accent, s.grey);
        for (String line : sub) {
            y += s.rowGap;
            c.text(line, x, s.capitals(y, s.line(s.tiny), s.tiny), s.tiny, subColour);
            y += s.line(s.tiny);
        }
        paintTrail(node, box, c, look, middle);
        c.rect(box.x(), box.bottom() - 1, box.w(), 1, s.line);
    }

    private static void paintLead(AppTree.Node node, Canvas c, Look look, float x, float middle) {
        PhoneStyle s = look.style;
        float size = lead(node, s);
        float y = middle - size / 2;
        if (node.get("player") instanceof String player) c.face(player, x, y, size);
        else if (node.get("chip") instanceof String chip) {
            c.rect(x, y, size, size, s.chip);
            Paint.centered(c, chip, x + size / 2, s.capitals(y, size, s.tiny), s.tiny, Paint.LIGHT);
        } else if (node.get("app") instanceof String app) AppIconPainter.icon(c, x, y, size, look.app(app), s);
        else if (node.get("item") instanceof String item) c.item(item, x, y, size);
        else if (node.get("glyph") instanceof String glyph) {
            Glyphs.Glyph g = Glyphs.named(glyph);
            Paint.glyph(c, x, y, s.entryGlyphCell, g.rects(), s.text, s.background);
        } else if (node.get("bars") instanceof Number level) {
            Paint.bars(c, x, middle - Paint.BARS_HEIGHT / 2, SignalLevel.byOrdinal(level.intValue()));
        }
    }

    private static void paintTrail(AppTree.Node node, Box box, Canvas c, Look look, float middle) {
        PhoneStyle s = look.style;
        if (node.get("action") instanceof Map<?, ?>action) {
            Box a = action(box, s);
            boolean hovered = look.hovered(node, "action");
            c.rect(a.x(), a.y(), a.w(), a.h(), s.actionEdge);
            c.rect(a.x() + 1, a.y() + 1, a.w() - 2, a.h() - 2, hovered ? s.actionHover : s.actionFace);
            Glyphs.Glyph g = Glyphs.named(String.valueOf(action.get("glyph")));
            float cell = s.actionGlyph / g.cells();
            Paint.glyph(
                c,
                a.x() + (a.w() - s.actionGlyph) / 2,
                a.y() + (a.h() - s.actionGlyph) / 2,
                cell,
                g.rects(),
                Paint.GREEN,
                s.actionFace);
        } else if (node.get("badge") instanceof Map<?, ?>badge) {
            String text = String.valueOf(badge.get("text"));
            float w = 2 * s.badgePadX + c.width(text, s.tiny);
            float h = s.line(s.tiny) + 2 * s.badgePadY;
            Object tone = badge.get("tone");
            BadgePainter.paint(
                c,
                new Box(box.right() - w, middle - h / 2, w, h),
                text,
                null,
                tone == null ? "" : String.valueOf(tone),
                look);
        } else if (node.bool("chevron", false)) {
            float x = box.right() - 1 - s.chevronWidth;
            float y = Math.round(middle - s.chevronHeight / 2);
            for (int i = 0; i < s.chevronWidth; i++) {
                c.rect(x + i, y + i, 1, 1, s.grey);
                c.rect(x + i, y + s.chevronHeight - 1 - i, 1, 1, s.grey);
            }
            if (node.get("count") != null) Paint.right(
                c,
                count(node),
                x - s.countGap,
                s.capitals(middle - s.line(s.body) / 2, s.line(s.body), s.body),
                s.body,
                s.grey);
        }
    }
}
