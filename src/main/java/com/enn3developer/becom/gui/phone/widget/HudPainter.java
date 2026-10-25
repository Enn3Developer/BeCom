package com.enn3developer.becom.gui.phone.widget;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.logic.app.AppTree;

/**
 * A HUD panel (docs/app-api.md §8.6): its widgets one under another in a dark box edged in its border's tone; with
 * {@code border = "none"}, no box at all, as the OS's hotbar bars are drawn.
 */
final class HudPainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        PhoneStyle s = m.style();
        float pad = pad(s);
        Size inside = Stack.measure(node.children(), max - 2 * pad, s.panelGap, m);
        return new Size(Math.min(max, inside.w() + 2 * pad), inside.h() + 2 * (s.panelPadY + s.panelEdge));
    }

    private static float pad(PhoneStyle s) {
        return s.panelPadX + s.panelEdge;
    }

    @Override
    public void place(AppTree.Node node, String at, Box box, Layout.Place p) {
        PhoneStyle s = p.style();
        float pad = pad(s);
        Stack.place(
            node.children(),
            at,
            box.x() + pad,
            box.y() + s.panelPadY + s.panelEdge,
            box.w() - 2 * pad,
            s.panelGap,
            p);
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        PhoneStyle s = look.style;
        String border = node.text("border");
        if ("none".equals(border)) return;
        c.rect(box.x(), box.y(), box.w(), box.h(), s.panel);
        Paint.border(c, box.x(), box.y(), box.w(), box.h(), s.panelEdge, s.tone(border, look.accent, s.grey));
    }
}
