package com.enn3developer.becom.gui.phone.widget;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.logic.app.AppTree;

/** A player's head, and a text after it (docs/app-api.md §8.3). */
final class FacePainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        PhoneStyle s = m.style();
        String text = node.text("text");
        float w = s.lead + (text.isEmpty() ? 0
            : s.gap + m.font()
                .width(text, s.body));
        return new Size(Math.min(max, w), s.lead + 2 * s.textPad);
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        PhoneStyle s = look.style;
        c.face(node.text("player"), box.x(), box.y() + (box.h() - s.lead) / 2, s.lead);
        String text = node.text("text");
        if (text.isEmpty()) return;
        float x = box.x() + s.lead + s.gap;
        c.text(Paint.fit(c, text, s.body, box.right() - x), x, s.capitals(box.y(), box.h(), s.body), s.body, s.white);
    }
}
