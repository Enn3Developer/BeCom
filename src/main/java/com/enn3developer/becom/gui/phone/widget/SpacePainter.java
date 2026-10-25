package com.enn3developer.becom.gui.phone.widget;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.logic.app.AppTree;

/** Empty space, {@code size} each way: down in a column, across in a row (docs/app-api.md §8.2). */
final class SpacePainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        float size = (float) node.number("size", m.style().space);
        return new Size(Math.min(max, size), size);
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {}
}
