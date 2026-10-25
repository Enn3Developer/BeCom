package com.enn3developer.becom.gui.phone.widget;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.logic.app.AppTree;

/** A bar, its label on the left and its percent on the right over it (docs/app-api.md §8.3). */
final class ProgressPainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        PhoneStyle s = m.style();
        return new Size(max, s.barPad + s.line(s.field) + s.barGap + s.barHeight + s.barPad);
    }

    @Override
    public boolean stretches(AppTree.Node node) {
        return true;
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        PhoneStyle s = look.style;
        double value = node.number("value", 0);
        int colour = s.tone(node.text("tone"), look.accent, s.barColour);
        float ty = s.capitals(box.y() + s.barPad, s.line(s.field), s.field);
        c.text(node.text("text"), box.x(), ty, s.field, s.grey);
        Paint.right(c, Math.round(value * 100) + "%", box.right(), ty, s.field, colour);
        bar(c, box.x(), box.y() + s.barPad + s.line(s.field) + s.barGap, box.w(), s.barHeight, value, s.track, colour);
    }

    /** A bar {@code value} full, 0 to 1: a progress's, a share's. */
    static void bar(Canvas c, float x, float y, float w, float h, double value, int track, int colour) {
        c.rect(x, y, w, h, track);
        c.rect(x, y, (float) (w * Math.max(0, Math.min(1, value))), h, colour);
    }
}
