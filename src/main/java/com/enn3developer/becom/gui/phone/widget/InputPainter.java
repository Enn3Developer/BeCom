package com.enn3developer.becom.gui.phone.widget;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.logic.app.AppTree;

/**
 * A text field (docs/app-api.md §8.4): a click takes the keyboard, and what's typed stays on the client until Enter
 * sends it; its hint shows while it's empty. A search field draws as the store's box, a lens before its text.
 */
final class InputPainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        PhoneStyle s = m.style();
        return new Size(max, 2 * s.textPad + s.fieldHeight);
    }

    @Override
    public boolean stretches(AppTree.Node node) {
        return true;
    }

    @Override
    public void place(AppTree.Node node, String at, Box box, Layout.Place p) {
        p.target(node, at, field(box, p.style()), null, Layout.Kind.FOCUS);
    }

    private static Box field(Box box, PhoneStyle s) {
        return new Box(box.x(), box.y() + s.textPad, box.w(), s.fieldHeight);
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        PhoneStyle s = look.style;
        Box f = field(box, s);
        boolean focused = View.name(node, look.at(node))
            .equals(look.view.focus());
        c.rect(f.x(), f.y(), f.w(), f.h(), focused ? s.focus : s.fieldEdge);
        c.rect(f.x() + 1, f.y() + 1, f.w() - 2, f.h() - 2, s.fieldFace);
        float tx = f.x() + 1 + s.fieldPad;
        if ("search".equals(node.text("kind"))) {
            // The lens: a ring and a handle off its corner.
            float ly = f.y() + (f.h() - s.lens) / 2;
            Paint.border(c, tx, ly, s.lens - 1, s.lens - 1, 1, s.grey);
            c.rect(tx + s.lens - 1, ly + s.lens - 1, 2, 2, s.grey);
            tx += s.lens + s.fieldPad;
        }
        float room = f.right() - 1 - s.fieldPad - tx;
        float ty = s.capitals(f.y() + 1, f.h() - 2, s.field);
        String text = focused ? look.view.typed()
            .toString() : node.text("value");
        if (text.isEmpty() && !focused) {
            c.text(Paint.fit(c, node.text("hint"), s.field, room), tx, ty, s.field, s.dark);
            return;
        }
        // The end of what's typed stays in sight, as it's where the cursor is.
        String shown = text;
        while (!shown.isEmpty() && c.width(shown + "_", s.field) > room) shown = shown.substring(1);
        c.text(shown, tx, ty, s.field, s.white);
        if (focused && look.now / s.blinkMillis % 2 == 0)
            c.text("_", tx + c.width(shown, s.field), ty, s.field, s.cursor);
    }
}
