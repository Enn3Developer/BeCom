package com.enn3developer.becom.gui.phone.widget;

import java.util.List;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.logic.app.AppTree;

/**
 * The page (docs/app-api.md §8.1), in the screen under the status bar: its app bar on the app's accent, its body,
 * which scrolls when it's longer than the screen, and its foot, pinned to the bottom.
 */
final class PagePainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        return new Size(max, 0);
    }

    @Override
    public void place(AppTree.Node node, String at, Box box, Layout.Place p) {
        PhoneStyle s = p.style();
        float top = box.y() + (node.bool("bar", true) ? s.bar : 0);
        float w = box.w() - 2 * s.inset;
        List<AppTree.Node> foot = foot(node);
        float footH = Stack.measure(foot, w, 0, p)
            .h();
        float bottom = box.bottom() - (foot.isEmpty() ? 0 : footH + s.inset);
        Box body = new Box(box.x(), top, box.w(), bottom - top);
        float content = Stack.measure(node.children(), w, 0, p)
            .h() + s.inset;
        String name = View.name(node, at);
        int max = (int) Math.max(0, Math.ceil(content - body.h()));
        int scroll = Math.min(
            p.view()
                .offset(name),
            max);
        p.scrolls(name, body, max, false);
        p.clipped(body, () -> Stack.place(node.children(), at, box.x() + s.inset, top - scroll, w, 0, p));
        float y = bottom;
        int n = 0;
        for (AppTree.Node child : foot) {
            float h = p.size(child, w)
                .h();
            p.child(child, "foot." + ++n, new Box(box.x() + s.inset, y, w, h));
            y += h;
        }
    }

    @SuppressWarnings("unchecked")
    private static List<AppTree.Node> foot(AppTree.Node page) {
        return page.get("foot") instanceof List<?>foot ? (List<AppTree.Node>) foot : List.of();
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        PhoneStyle s = look.style;
        c.rect(box.x(), box.y(), box.w(), box.h(), s.page(node.text("tone")));
        if (!node.bool("bar", true)) return;
        c.rect(box.x(), box.y(), box.w(), s.bar, look.bar);
        String title = Paint.fit(c, node.text("title"), s.title, box.w() - 2 * s.titleInset - s.chipRoom);
        Paint.shadowed(
            c,
            title,
            box.x() + s.titleInset,
            s.capitals(box.y(), s.bar, s.title),
            s.title,
            s.white,
            Paint.darker(look.bar, 0.55f));
    }
}
