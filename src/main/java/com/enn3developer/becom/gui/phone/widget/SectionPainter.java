package com.enn3developer.becom.gui.phone.widget;

import java.util.Locale;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.logic.app.AppTree;

/** The boards' small-capitals heading, and the rows under it (docs/app-api.md §8.2). */
final class SectionPainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        return new Size(
            max,
            heading(m.style()) + Stack.measure(node.children(), max, 0, m)
                .h());
    }

    @Override
    public boolean stretches(AppTree.Node node) {
        return true;
    }

    @Override
    public void place(AppTree.Node node, String at, Box box, Layout.Place p) {
        Stack.place(node.children(), at, box.x(), box.y() + heading(p.style()), box.w(), 0, p);
    }

    private static float heading(PhoneStyle s) {
        return s.sectionAbove + s.line(s.tiny) + s.sectionBelow;
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        PhoneStyle s = look.style;
        c.text(
            node.text("text")
                .toUpperCase(Locale.ROOT),
            box.x(),
            s.capitals(box.y() + s.sectionAbove, s.line(s.tiny), s.tiny),
            s.tiny,
            s.sectionColour);
    }
}
