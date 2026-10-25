package com.enn3developer.becom.gui.phone.widget;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.logic.app.AppTree;

/** Text that lights, underlined, when the mouse is over it (docs/app-api.md §8.4). */
final class LinkPainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        PhoneStyle s = m.style();
        return new Size(
            Math.min(
                max,
                m.font()
                    .width(node.text("text"), s.body)),
            2 * s.textPad + s.line(s.body));
    }

    @Override
    public void place(AppTree.Node node, String at, Box box, Layout.Place p) {
        p.target(node, at, box, null, Layout.Kind.SEND);
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        PhoneStyle s = look.style;
        boolean hovered = look.hovered(node);
        String text = Paint.fit(c, node.text("text"), s.body, box.w());
        float ty = s.capitals(box.y(), box.h(), s.body);
        c.text(text, box.x(), ty, s.body, hovered ? s.white : Paint.CYAN);
        if (hovered) c.rect(box.x(), box.bottom() - s.textPad, c.width(text, s.body), 1, s.white);
    }
}
