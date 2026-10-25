package com.enn3developer.becom.gui.phone.widget;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.logic.app.AppTree;

/** "1 / 3" between a back and a forward button, for pages the app fetches: the store's results (§8.4). */
final class PagerPainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        return new Size(max, m.style().pagerHeight);
    }

    @Override
    public boolean stretches(AppTree.Node node) {
        return true;
    }

    @Override
    public void place(AppTree.Node node, String at, Box box, Layout.Place p) {
        PhoneStyle s = p.style();
        if (page(node) > 1) p.target(node, at, prev(box, s), "prev", Layout.Kind.SEND);
        if (page(node) < pages(node)) p.target(node, at, next(box, s), "next", Layout.Kind.SEND);
    }

    private static long page(AppTree.Node node) {
        return (long) node.number("page", 1);
    }

    private static long pages(AppTree.Node node) {
        return (long) node.number("pages", 1);
    }

    private static Box prev(Box box, PhoneStyle s) {
        return new Box(box.x(), box.y() + (box.h() - s.stepperButton) / 2, s.stepperButton, s.stepperButton);
    }

    private static Box next(Box box, PhoneStyle s) {
        Box prev = prev(box, s);
        return new Box(box.right() - prev.w(), prev.y(), prev.w(), prev.h());
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        PhoneStyle s = look.style;
        button(c, prev(box, s), "<", page(node) > 1, look.hovered(node, "prev"), s);
        button(c, next(box, s), ">", page(node) < pages(node), look.hovered(node, "next"), s);
        Paint.centered(
            c,
            page(node) + " / " + pages(node),
            box.x() + box.w() / 2,
            s.capitals(box.y(), box.h(), s.small),
            s.small,
            Paint.LIGHT);
    }

    private static void button(Canvas c, Box b, String label, boolean usable, boolean hovered, PhoneStyle s) {
        Paint.Style plain = Paint.Style.PLAIN;
        int face = usable && hovered ? Paint.brighter(plain.face) : plain.face;
        Paint.box(c, b.x(), b.y(), b.w(), b.h(), s.bevel, face, plain.light, plain.dark);
        Paint
            .centered(c, label, b.x() + b.w() / 2, s.capitals(b.y(), b.h(), s.body), s.body, usable ? s.white : s.dark);
    }
}
