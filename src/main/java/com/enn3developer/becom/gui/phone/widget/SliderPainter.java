package com.enn3developer.becom.gui.phone.widget;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.logic.app.AppTree;

/** A number in a range: its name and value over a track, the knob where the value is (docs/app-api.md §8.4). */
final class SliderPainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        PhoneStyle s = m.style();
        return new Size(max, s.barPad + s.line(s.field) + s.barGap + s.knobHeight + s.barPad);
    }

    @Override
    public boolean stretches(AppTree.Node node) {
        return true;
    }

    @Override
    public void place(AppTree.Node node, String at, Box box, Layout.Place p) {
        p.target(node, at, track(box, p.style()), null, Layout.Kind.SLIDE);
    }

    /** Where the value runs, the knob's height: a click on it picks the value under the mouse. */
    static Box track(Box box, PhoneStyle s) {
        return new Box(box.x(), box.y() + s.barPad + s.line(s.field) + s.barGap, box.w(), s.knobHeight);
    }

    /** The value at {@code x} on {@code track}: from {@code min} to {@code max}, on a {@code step}. */
    static double valueAt(AppTree.Node node, Box track, float x) {
        double min = node.number("min", 0);
        double max = node.number("max", min);
        double step = node.number("step", 0);
        double t = Math.max(0, Math.min(1, (x - track.x()) / track.w()));
        double v = min + t * (max - min);
        if (step > 0) v = min + Math.round((v - min) / step) * step;
        return Math.max(min, Math.min(max, v));
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        PhoneStyle s = look.style;
        double min = node.number("min", 0);
        double max = node.number("max", min);
        double value = node.number("value", min);
        float ty = s.capitals(box.y() + s.barPad, s.line(s.field), s.field);
        c.text(node.text("text"), box.x(), ty, s.field, s.grey);
        Paint.right(c, ValuePainter.text(node.get("value")), box.right(), ty, s.field, s.text);
        Box t = track(box, s);
        double fraction = max > min ? (value - min) / (max - min) : 0;
        ProgressPainter
            .bar(c, t.x(), t.y() + (s.knobHeight - s.shareBar) / 2, t.w(), s.shareBar, fraction, s.track, look.accent);
        // The knob, over a track as thick as a share's bar.
        float kx = (float) (t.x() + (t.w() - s.knobWidth) * Math.max(0, Math.min(1, fraction)));
        c.rect(kx, t.y(), s.knobWidth, s.knobHeight, look.hovered(node) ? s.white : s.text);
    }
}
