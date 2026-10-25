package com.enn3developer.becom.gui.phone.widget;

import java.util.List;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.Glyphs;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.logic.app.AppTree;

/**
 * A square with a glyph and its name under it, lit while it's on: the call's controls (docs/app-api.md §8.4). A large
 * one is the incoming screen's Answer and Decline, with the keys that do the same as key caps under its name.
 */
final class ControlPainter implements WidgetPainter {

    @Override
    @SuppressWarnings("unchecked")
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        PhoneStyle s = m.style();
        float size = size(node, s);
        float w = Math.max(
            size,
            m.font()
                .width(node.text("text"), s.tiny));
        float h = size + s.controlGap + s.line(s.tiny);
        if (keys(node) != null) h += s.controlGap + Paint.KEY_CAP;
        return new Size(Math.min(max, w), h);
    }

    private static float size(AppTree.Node node, PhoneStyle s) {
        return node.bool("large", false) ? s.controlLarge : s.control;
    }

    @SuppressWarnings("unchecked")
    private static List<String> keys(AppTree.Node node) {
        return node.bool("large", false) && node.get("keys") instanceof List<?>keys ? (List<String>) keys : null;
    }

    private static Box square(AppTree.Node node, Box box, PhoneStyle s) {
        float size = size(node, s);
        return new Box(box.x() + (box.w() - size) / 2, box.y(), size, size);
    }

    @Override
    public void place(AppTree.Node node, String at, Box box, Layout.Place p) {
        p.target(node, at, square(node, box, p.style()), null, Layout.Kind.SEND);
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        PhoneStyle s = look.style;
        Box q = square(node, box, s);
        boolean on = node.bool("value", false);
        Paint.Style style = on ? Paint.Style.ON : s.buttonStyle(node.text("style"));
        int face = look.hovered(node) ? Paint.brighter(style.face) : style.face;
        Paint.box(c, q.x(), q.y(), q.w(), q.h(), s.bevel, face, style.light, style.dark);
        Glyphs.Glyph g = Glyphs.named(node.text("glyph"));
        float size = q.w() * s.controlGlyph;
        Paint.glyph(
            c,
            q.x() + (q.w() - size) / 2,
            q.y() + (q.h() - size) / 2,
            size / g.cells(),
            g.rects(),
            on ? 0x1c2229 : s.white,
            face);
        float cx = box.x() + box.w() / 2;
        float y = q.bottom() + s.controlGap;
        Paint.centered(c, node.text("text"), cx, s.capitals(y, s.line(s.tiny), s.tiny), s.tiny, Paint.LIGHT);
        List<String> keys = keys(node);
        if (keys == null) return;
        y += s.line(s.tiny) + s.controlGap;
        float w = 0;
        for (String key : keys) w += Paint.keyCapWidth(c, key, s.tiny) + s.controlGap;
        float x = cx - (w - s.controlGap) / 2;
        for (String key : keys) x += Paint.keyCap(c, x, y, key, s.tiny) + s.controlGap;
    }
}
