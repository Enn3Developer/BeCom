package com.enn3developer.becom.gui.phone.widget;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.logic.app.AppTree;

/** A line across (docs/app-api.md §8.2). */
final class DividerPainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        return new Size(max, 2 * m.style().dividerPad + 1);
    }

    @Override
    public boolean stretches(AppTree.Node node) {
        return true;
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        c.rect(box.x(), box.y() + look.style.dividerPad, box.w(), 1, look.style.line);
    }
}
