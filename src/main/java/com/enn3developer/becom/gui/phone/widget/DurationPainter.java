package com.enn3developer.becom.gui.phone.widget;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.logic.app.AppTree;

/** How long, in plain English: "2 h 35 min", "39 min", "for ever" (docs/app-api.md §8.3). */
final class DurationPainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        PhoneStyle s = m.style();
        return new Size(
            Math.min(
                max,
                m.font()
                    .width(text(node.number("minutes", 0)), s.body)),
            2 * s.textPad + s.line(s.body));
    }

    /** {@code minutes} as it reads; a negative or endless time is for ever. */
    static String text(double minutes) {
        if (minutes < 0 || Double.isInfinite(minutes) || Double.isNaN(minutes)) return "for ever";
        long whole = Math.round(minutes);
        long h = whole / 60;
        long min = whole % 60;
        if (h == 0) return min + " min";
        return min == 0 ? h + " h" : h + " h " + min + " min";
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        PhoneStyle s = look.style;
        c.text(text(node.number("minutes", 0)), box.x(), s.capitals(box.y(), box.h(), s.body), s.body, s.text);
    }
}
