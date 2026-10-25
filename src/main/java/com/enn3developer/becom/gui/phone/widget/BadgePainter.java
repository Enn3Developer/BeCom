package com.enn3developer.becom.gui.phone.widget;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.Font;
import com.enn3developer.becom.gui.paint.Glyphs;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.logic.app.AppTree;

/** A small chip filled with its tone, a glyph before its text (docs/app-api.md §8.3). */
final class BadgePainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        PhoneStyle s = m.style();
        return new Size(Math.min(max, width(node, s, m.font())), s.line(s.tiny) + 2 * s.badgePadY);
    }

    static float width(AppTree.Node node, PhoneStyle s, Font font) {
        float w = 2 * s.badgePadX + font.width(node.text("text"), s.tiny);
        if (node.get("glyph") instanceof String glyph) w += Glyphs.named(glyph)
            .cells() * s.badgeCell
            + (node.text("text")
                .isEmpty() ? 0 : s.badgeGlyphGap);
        return w;
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        paint(c, box, node.text("text"), node.get("glyph") instanceof String g ? g : null, node.text("tone"), look);
    }

    /** A chip of {@code text} in {@code tone}'s colour: a badge's, and an entry's at its end. */
    static void paint(Canvas c, Box box, String text, String glyph, String tone, Look look) {
        PhoneStyle s = look.style;
        boolean plain = tone.isEmpty() || "plain".equals(tone);
        int face = plain ? s.chip : s.tone(tone, look.accent, s.chip);
        int ink = plain ? Paint.LIGHT : s.background;
        c.rect(box.x(), box.y(), box.w(), box.h(), face);
        float x = box.x() + s.badgePadX;
        if (glyph != null) {
            Glyphs.Glyph g = Glyphs.named(glyph);
            float size = g.cells() * s.badgeCell;
            Paint.glyph(c, x, box.y() + (box.h() - size) / 2, s.badgeCell, g.rects(), ink, face);
            x += size + s.badgeGlyphGap;
        }
        c.text(text, x, s.capitals(box.y(), box.h(), s.tiny), s.tiny, ink);
    }
}
