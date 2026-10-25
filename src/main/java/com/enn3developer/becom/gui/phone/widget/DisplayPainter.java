package com.enn3developer.becom.gui.phone.widget;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.logic.app.AppTree;

/** The dialer's typed number: big digits in the middle, and a blinking cursor after them (docs/app-api.md §8.3). */
final class DisplayPainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        return new Size(max, m.style().displayHeight);
    }

    @Override
    public boolean stretches(AppTree.Node node) {
        return true;
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        PhoneStyle s = look.style;
        String text = node.text("text");
        float w = c.width(text, s.display);
        float x = box.x() + (box.w() - w) / 2;
        float ty = s.capitals(box.y(), box.h(), s.display);
        c.text(text, x, ty, s.display, s.white);
        if (node.bool("cursor", false) && look.now / s.blinkMillis % 2 == 0)
            c.rect(x + w + s.caret, box.y() + (box.h() - s.line(s.display)) / 2, s.caret, s.line(s.display), s.cursor);
    }
}
