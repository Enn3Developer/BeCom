package com.enn3developer.becom.gui.phone.widget;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.logic.app.AppTree;

/** An item's icon, its name and its count on the right (docs/app-api.md §8.3). */
final class ItemPainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        PhoneStyle s = m.style();
        return new Size(max, 2 * (s.textPad + s.itemPad) + s.itemIcon);
    }

    @Override
    public boolean stretches(AppTree.Node node) {
        return true;
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        PhoneStyle s = look.style;
        String item = node.text("item");
        c.item(item, box.x() + s.itemPad, box.y() + (box.h() - s.itemIcon) / 2, s.itemIcon);
        float x = box.x() + s.itemIcon + 2 * s.itemPad + s.gap;
        float ty = s.capitals(box.y(), box.h(), s.body);
        String value = ValuePainter.text(node.get("value"));
        float vw = c.width(value, s.body);
        String name = node.text("text")
            .isEmpty() ? item : node.text("text");
        c.text(Paint.fit(c, name, s.body, box.right() - vw - s.gap - x), x, ty, s.body, s.text);
        Paint.right(c, value, box.right(), ty, s.body, s.grey);
    }
}
