package com.enn3developer.becom.gui.phone.widget;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.logic.app.AppTree;

/** The boards' row with a grey value on the right, "14 times", over its line (docs/app-api.md §8.3). */
final class ValuePainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        PhoneStyle s = m.style();
        return new Size(max, Math.max(s.row, 2 * s.rowPad + s.line(s.body)) + 1);
    }

    @Override
    public boolean stretches(AppTree.Node node) {
        return true;
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        PhoneStyle s = look.style;
        float ty = s.capitals(box.y(), box.h() - 1, s.body);
        String value = text(node.get("value"));
        float vw = c.width(value, s.body);
        c.text(Paint.fit(c, node.text("text"), s.body, box.w() - vw - s.gap), box.x(), ty, s.body, s.white);
        Paint.right(c, value, box.right(), ty, s.body, s.tone(node.text("tone"), look.accent, s.grey));
        c.rect(box.x(), box.bottom() - 1, box.w(), 1, s.line);
    }

    /** A value as it reads: a whole number without its ".0". */
    static String text(Object v) {
        if (v instanceof Double d && d == Math.rint(d) && !Double.isInfinite(d)) return String.valueOf(d.longValue());
        return v == null ? "" : String.valueOf(v);
    }
}
