package com.enn3developer.becom.gui.phone.widget;

import java.util.List;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.logic.app.AppTree;

/** Wrapped text, in its tone, to the left, the middle or the right (docs/app-api.md §8.3). */
final class TextPainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        PhoneStyle s = m.style();
        float size = size(node, s);
        List<String> lines = Paint.wrap(m.font(), node.text("text"), size, max);
        float widest = 0;
        for (String line : lines) widest = Math.max(
            widest,
            m.font()
                .width(line, size));
        return new Size(stretches(node) ? max : Math.min(max, widest), 2 * s.textPad + lines.size() * s.line(size));
    }

    @Override
    public boolean stretches(AppTree.Node node) {
        return !"left".equals(align(node));
    }

    private static String align(AppTree.Node node) {
        return node.get("align") instanceof String a ? a : "left";
    }

    private static float size(AppTree.Node node, PhoneStyle s) {
        return node.bool("small", false) ? s.small : s.body;
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        PhoneStyle s = look.style;
        float size = size(node, s);
        int colour = s.tone(node.text("tone"), look.accent, s.text);
        float y = box.y() + s.textPad;
        for (String line : Paint.wrap(c, node.text("text"), size, box.w())) {
            float ty = s.capitals(y, s.line(size), size);
            switch (align(node)) {
                case "center" -> Paint.centered(c, line, box.x() + box.w() / 2, ty, size, colour);
                case "right" -> Paint.right(c, line, box.right(), ty, size, colour);
                default -> c.text(line, box.x(), ty, size, colour);
            }
            y += s.line(size);
        }
    }
}
