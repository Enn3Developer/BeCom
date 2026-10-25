package com.enn3developer.becom.gui.phone.widget;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.logic.app.AppTree;

/** A vertical gauge, as for energy or fluid, filling from the bottom, its name under it (docs/app-api.md §8.3). */
final class MeterPainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        PhoneStyle s = m.style();
        String text = node.text("text");
        float w = Math.max(
            s.meterWidth,
            m.font()
                .width(text, s.tiny));
        return new Size(Math.min(max, w), s.meterHeight + (text.isEmpty() ? 0 : s.controlGap + s.line(s.tiny)));
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        PhoneStyle s = look.style;
        float x = box.x() + (box.w() - s.meterWidth) / 2;
        double value = Math.max(0, Math.min(1, node.number("value", 0)));
        Paint.border(c, x, box.y(), s.meterWidth, s.meterHeight, 1, s.line);
        c.rect(x + 1, box.y() + 1, s.meterWidth - 2, s.meterHeight - 2, s.fieldFace);
        float fill = (float) ((s.meterHeight - 2) * value);
        c.rect(
            x + 1,
            box.y() + s.meterHeight - 1 - fill,
            s.meterWidth - 2,
            fill,
            s.tone(node.text("tone"), look.accent, s.barColour));
        float ty = box.y() + s.meterHeight + s.controlGap;
        Paint.centered(
            c,
            node.text("text"),
            box.x() + box.w() / 2,
            s.capitals(ty, s.line(s.tiny), s.tiny),
            s.tiny,
            s.grey);
    }
}
