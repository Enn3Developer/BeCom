package com.enn3developer.becom.gui.phone.widget;

import java.util.List;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.logic.app.AppTree;

/** A sparkline or bars of {@code values}, from {@code min} at the bottom to {@code max} (docs/app-api.md §8.3). */
final class ChartPainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        PhoneStyle s = m.style();
        return new Size(max, 2 * s.textPad + s.chartHeight);
    }

    @Override
    public boolean stretches(AppTree.Node node) {
        return true;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        PhoneStyle s = look.style;
        List<Double> values = node.get("values") instanceof List<?>l ? (List<Double>) l : List.of();
        float top = box.y() + s.textPad;
        float h = s.chartHeight;
        c.rect(box.x(), top + h - 1, box.w(), 1, s.line);
        if (values.isEmpty()) return;
        double lo = node.number("min", min(values));
        double hi = node.number("max", max(values));
        if (hi <= lo) hi = lo + 1;
        int colour = s.tone(node.text("tone"), look.accent, Paint.CYAN);
        int n = values.size();
        if ("bar".equals(node.text("kind"))) {
            float w = box.w() / n;
            for (int i = 0; i < n; i++) {
                float bh = (float) ((h - 1) * clamp((values.get(i) - lo) / (hi - lo)));
                c.rect(box.x() + i * w, top + h - 1 - bh, Math.max(1, w - 1), bh, colour);
            }
            return;
        }
        // A line: each step drawn as a run of dots, so it reads at any slope.
        float step = n == 1 ? 0 : box.w() / (n - 1);
        for (int i = 0; i + 1 < n; i++) {
            float x0 = box.x() + i * step;
            float y0 = (float) (top + (h - s.chartDot) * (1 - clamp((values.get(i) - lo) / (hi - lo))));
            float y1 = (float) (top + (h - s.chartDot) * (1 - clamp((values.get(i + 1) - lo) / (hi - lo))));
            int dots = (int) Math.max(1, Math.ceil(Math.max(step, Math.abs(y1 - y0))));
            for (int d = 0; d <= dots; d++) {
                float t = d / (float) dots;
                c.rect(x0 + step * t, y0 + (y1 - y0) * t, s.chartDot, s.chartDot, colour);
            }
        }
    }

    private static double clamp(double v) {
        return Math.max(0, Math.min(1, v));
    }

    private static double min(List<Double> values) {
        double m = Double.POSITIVE_INFINITY;
        for (double v : values) m = Math.min(m, v);
        return m;
    }

    private static double max(List<Double> values) {
        double m = Double.NEGATIVE_INFINITY;
        for (double v : values) m = Math.max(m, v);
        return m;
    }
}
