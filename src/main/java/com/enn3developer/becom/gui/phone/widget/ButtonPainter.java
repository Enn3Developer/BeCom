package com.enn3developer.becom.gui.phone.widget;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.Glyphs;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.logic.app.AppTree;

/**
 * A button, bevelled in its style, a glyph before its label; with {@code progress} it fills as a bar, as a download
 * does (docs/app-api.md §8.4).
 */
final class ButtonPainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        PhoneStyle s = m.style();
        return new Size(max, 2 * s.buttonPad + s.buttonHeight);
    }

    @Override
    public boolean stretches(AppTree.Node node) {
        return true;
    }

    @Override
    public void place(AppTree.Node node, String at, Box box, Layout.Place p) {
        p.target(node, at, face(box, p.style()), null, Layout.Kind.SEND);
    }

    private static Box face(Box box, PhoneStyle s) {
        return new Box(box.x(), box.y() + s.buttonPad, box.w(), s.buttonHeight);
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        PhoneStyle s = look.style;
        Box f = face(box, s);
        String named = node.text("style");
        boolean hovered = look.hovered(node);
        int ink = s.white;
        if ("flat".equals(named)) {
            if (hovered) c.rect(f.x(), f.y(), f.w(), f.h(), s.hover);
        } else {
            Paint.Style style = s.buttonStyle(named);
            int face = hovered ? Paint.brighter(style.face) : style.face;
            Paint.box(c, f.x(), f.y(), f.w(), f.h(), s.bevel, face, style.light, style.dark);
            if (node.get("progress") instanceof Number progress) c.rect(
                f.x() + s.bevel,
                f.y() + s.bevel,
                (float) ((f.w() - 2 * s.bevel) * Math.max(0, Math.min(1, progress.doubleValue()))),
                f.h() - 2 * s.bevel,
                Paint.brighter(Paint.brighter(face)));
            if (style == Paint.Style.ON) ink = s.background;
            else if ("key".equals(named)) ink = Paint.LIGHT;
        }
        label(c, f, node.text("text"), node.get("glyph") instanceof String g ? g : null, s.button, ink, s);
    }

    /** A label and its glyph before it, in the middle of {@code f}. */
    static void label(Canvas c, Box f, String text, String glyph, float size, int ink, PhoneStyle s) {
        float gw = 0;
        Glyphs.Glyph g = glyph == null ? null : Glyphs.named(glyph);
        if (g != null) gw = g.cells() * s.glyphCell + (text.isEmpty() ? 0 : s.gap / 2);
        String shown = Paint.fit(c, text, size, f.w() - 2 * s.bevel - gw);
        float x = f.x() + (f.w() - gw - c.width(shown, size)) / 2;
        if (g != null) {
            float gs = g.cells() * s.glyphCell;
            Paint.glyph(c, x, f.y() + (f.h() - gs) / 2, s.glyphCell, g.rects(), ink, s.background);
        }
        c.text(shown, x + gw, s.capitals(f.y(), f.h(), size), size, ink);
    }
}
