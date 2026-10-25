package com.enn3developer.becom.gui.phone.widget;

import java.util.List;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.logic.app.AppTree;

/**
 * A bar row (docs/app-api.md §8.3): an icon, a name, a bar of its share and a value on the right, as Battery's uses
 * and Signal's losses have them.
 */
final class SharePainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        return new Size(max, m.style().shareRow);
    }

    @Override
    public boolean stretches(AppTree.Node node) {
        return true;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        PhoneStyle s = look.style;
        int colour = s.tone(node.text("tone"), look.accent, s.barColour);
        float x = box.x();
        if (node.get("image") instanceof List<?>rows) {
            float h = rows.size() * s.shareCell;
            ImagePainter.pixels(c, (List<String>) rows, x, box.y() + (box.h() - h) / 2, s.shareCell, colour);
            x += s.shareIcon;
        }
        float ty = s.capitals(box.y(), box.h(), s.field);
        c.text(Paint.fit(c, node.text("text"), s.field, s.shareName), x, ty, s.field, s.text);
        float bx = x + s.shareName + s.gap;
        float bw = box.right() - s.shareLabel - s.gap - bx;
        ProgressPainter
            .bar(c, bx, box.y() + (box.h() - s.shareBar) / 2, bw, s.shareBar, node.number("value", 0), s.track, colour);
        Paint.right(c, node.text("label"), box.right(), ty, s.field, s.text);
    }
}
