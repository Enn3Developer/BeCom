package com.enn3developer.becom.gui.phone.widget;

import java.util.List;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.logic.app.AppTree;

/** The boards' row with an on and off pill on the right; a tap sends the other value (docs/app-api.md §8.4). */
final class TogglePainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        PhoneStyle s = m.style();
        float pad = s.rowPad + (node.bool("padded", false) ? s.padded : 0);
        float text = s.line(s.body) + sub(node, m.font(), s, max).size() * (s.rowGap + s.line(s.tiny));
        return new Size(max, Math.max(s.row, 2 * pad + text) + 1);
    }

    @Override
    public boolean stretches(AppTree.Node node) {
        return true;
    }

    @Override
    public void place(AppTree.Node node, String at, Box box, Layout.Place p) {
        p.target(node, at, box, null, Layout.Kind.TOGGLE);
    }

    private static List<String> sub(AppTree.Node node, com.enn3developer.becom.gui.paint.Font font, PhoneStyle s,
        float w) {
        String sub = node.text("sub");
        return sub.isEmpty() ? List.of() : Paint.wrap(font, sub, s.tiny, w - s.pillWidth - s.gap);
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        PhoneStyle s = look.style;
        if (look.hovered(node)) c.rect(box.x(), box.y(), box.w(), box.h() - 1, s.hover);
        List<String> sub = sub(node, c, s, box.w());
        float textH = s.line(s.body) + sub.size() * (s.rowGap + s.line(s.tiny));
        float top = Math.round(box.y() + (box.h() - 1 - textH) / 2);
        c.text(
            Paint.fit(c, node.text("text"), s.body, box.w() - s.pillWidth - s.gap),
            box.x(),
            s.capitals(top, s.line(s.body), s.body),
            s.body,
            s.white);
        float y = top + s.line(s.body);
        for (String line : sub) {
            y += s.rowGap;
            c.text(line, box.x(), s.capitals(y, s.line(s.tiny), s.tiny), s.tiny, s.grey);
            y += s.line(s.tiny);
        }
        Paint.pill(
            c,
            box.right() - s.pillWidth,
            Math.round(box.y() + (box.h() - 1 - s.pillHeight) / 2),
            node.bool("value", false));
        c.rect(box.x(), box.bottom() - 1, box.w(), 1, s.line);
    }
}
