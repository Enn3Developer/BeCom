package com.enn3developer.becom.gui.phone.widget;

import java.util.List;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.logic.app.AppTree;

/**
 * Children side by side, {@code gap} apart, in the middle of the row's height (docs/app-api.md §8.2). What has a
 * width of its own (text, a badge, a key cap) takes it, left to right; what stretches (buttons, fields, rows) shares
 * what's left; and with nothing to stretch, they sit to the left.
 */
final class RowPainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        float[] widths = widths(node, max, m);
        float h = 0;
        float w = gap(node, m) * Math.max(0, widths.length - 1);
        List<AppTree.Node> children = node.children();
        for (int i = 0; i < widths.length; i++) {
            h = Math.max(
                h,
                m.size(children.get(i), widths[i])
                    .h());
            w += widths[i];
        }
        return new Size(stretches(node) ? max : w, h);
    }

    @Override
    public boolean stretches(AppTree.Node node) {
        for (AppTree.Node child : node.children()) if (Painters.of(child.type())
            .stretches(child)) return true;
        return false;
    }

    @Override
    public void place(AppTree.Node node, String at, Box box, Layout.Place p) {
        float[] widths = widths(node, box.w(), p);
        List<AppTree.Node> children = node.children();
        float x = box.x();
        for (int i = 0; i < widths.length; i++) {
            AppTree.Node child = children.get(i);
            float h = p.size(child, widths[i])
                .h();
            p.child(child, Layout.child(at, i + 1), new Box(x, box.y() + (box.h() - h) / 2, widths[i], h));
            x += widths[i] + gap(node, p);
        }
    }

    private static float gap(AppTree.Node node, Layout.Measure m) {
        return (float) node.number("gap", m.style().gap);
    }

    /** Each child's width: what it needs, left to right, then a share of what's left for each one that stretches. */
    private static float[] widths(AppTree.Node node, float max, Layout.Measure m) {
        List<AppTree.Node> children = node.children();
        float[] widths = new float[children.size()];
        float room = max - gap(node, m) * Math.max(0, children.size() - 1);
        float used = 0;
        int stretching = 0;
        for (int i = 0; i < widths.length; i++) {
            AppTree.Node child = children.get(i);
            if (Painters.of(child.type())
                .stretches(child)) {
                stretching++;
                continue;
            }
            float left = Math.max(0, room - used);
            widths[i] = Math.min(
                left,
                m.size(child, left)
                    .w());
            used += widths[i];
        }
        float share = stretching == 0 ? 0 : Math.max(0, room - used) / stretching;
        for (int i = 0; i < widths.length; i++) {
            AppTree.Node child = children.get(i);
            if (Painters.of(child.type())
                .stretches(child)) widths[i] = share;
        }
        return widths;
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas canvas, Look look) {}
}
