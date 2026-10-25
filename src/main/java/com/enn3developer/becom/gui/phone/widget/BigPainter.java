package com.enn3developer.becom.gui.phone.widget;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.logic.app.AppTree;

/** Big text, with small text on its baseline: {@code 85%} "of 744k EU" (docs/app-api.md §8.3). */
final class BigPainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        PhoneStyle s = m.style();
        float w = m.font()
            .width(node.text("text"), s.big);
        if (!node.text("sub")
            .isEmpty())
            w += s.subGap + m.font()
                .width(node.text("sub"), s.field);
        return new Size(Math.min(max, w), 2 * s.textPad + s.line(s.big));
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        PhoneStyle s = look.style;
        float top = box.y() + s.textPad;
        String text = node.text("text");
        c.text(
            text,
            box.x(),
            s.capitals(top, s.line(s.big), s.big),
            s.big,
            s.tone(node.text("tone"), look.accent, s.white));
        // On the big text's baseline: both lines end together.
        float subTop = top + s.line(s.big) - s.line(s.field);
        c.text(
            node.text("sub"),
            box.x() + c.width(text, s.big) + s.subGap,
            s.capitals(subTop, s.line(s.field), s.field),
            s.field,
            s.grey);
    }
}
