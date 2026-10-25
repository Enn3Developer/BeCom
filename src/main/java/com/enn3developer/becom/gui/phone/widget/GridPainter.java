package com.enn3developer.becom.gui.phone.widget;

import java.util.List;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.logic.app.AppTree;

/** Children in {@code columns} equal cells, row by row, each row as tall as its tallest (docs/app-api.md §8.2). */
final class GridPainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        float h = 0;
        float[] rows = rows(node, max, m);
        for (float row : rows) h += row;
        return new Size(max, h + m.style().gap * Math.max(0, rows.length - 1));
    }

    @Override
    public boolean stretches(AppTree.Node node) {
        return true;
    }

    @Override
    public void place(AppTree.Node node, String at, Box box, Layout.Place p) {
        int columns = columns(node);
        float gap = p.style().gap;
        float cell = cell(box.w(), columns, gap);
        float[] rows = rows(node, box.w(), p);
        List<AppTree.Node> children = node.children();
        float y = box.y();
        for (int i = 0; i < children.size(); i++) {
            int row = i / columns;
            if (i > 0 && i % columns == 0) y += rows[row - 1] + gap;
            float x = box.x() + (i % columns) * (cell + gap);
            p.child(children.get(i), Layout.child(at, i + 1), new Box(x, y, cell, rows[row]));
        }
    }

    private static int columns(AppTree.Node node) {
        return (int) Math.max(1, node.number("columns", 2));
    }

    private static float cell(float w, int columns, float gap) {
        return (w - gap * (columns - 1)) / columns;
    }

    private static float[] rows(AppTree.Node node, float w, Layout.Measure m) {
        int columns = columns(node);
        float cell = cell(w, columns, m.style().gap);
        List<AppTree.Node> children = node.children();
        float[] rows = new float[(children.size() + columns - 1) / columns];
        for (int i = 0; i < children.size(); i++) rows[i / columns] = Math.max(
            rows[i / columns],
            m.size(children.get(i), cell)
                .h());
        return rows;
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas canvas, Look look) {}
}
