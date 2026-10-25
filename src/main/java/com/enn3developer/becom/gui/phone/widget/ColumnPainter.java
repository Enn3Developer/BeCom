package com.enn3developer.becom.gui.phone.widget;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.logic.app.AppTree;

/** Children one under another, for columns inside a row (docs/app-api.md §8.2). */
final class ColumnPainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        return new Size(
            max,
            Stack.measure(node.children(), max, 0, m)
                .h());
    }

    @Override
    public boolean stretches(AppTree.Node node) {
        return true;
    }

    @Override
    public void place(AppTree.Node node, String at, Box box, Layout.Place p) {
        Stack.place(node.children(), at, box.x(), box.y(), box.w(), 0, p);
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas canvas, Look look) {}
}
