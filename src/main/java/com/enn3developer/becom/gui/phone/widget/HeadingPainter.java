package com.enn3developer.becom.gui.phone.widget;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.logic.app.AppTree;

/** A title, on one line (docs/app-api.md §8.3). */
final class HeadingPainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        PhoneStyle s = m.style();
        return new Size(
            Math.min(
                max,
                m.font()
                    .width(node.text("text"), s.heading)),
            s.headingAbove + s.line(s.heading) + s.headingBelow);
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        PhoneStyle s = look.style;
        c.text(
            Paint.fit(c, node.text("text"), s.heading, box.w()),
            box.x(),
            s.capitals(box.y() + s.headingAbove, s.line(s.heading), s.heading),
            s.heading,
            s.headingColour);
    }
}
