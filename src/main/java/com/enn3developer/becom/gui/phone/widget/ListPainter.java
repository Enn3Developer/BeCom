package com.enn3developer.becom.gui.phone.widget;

import java.util.List;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.logic.app.AppTree;

/**
 * Rows that scroll, {@code rows} of them in sight, or turn pages of that many with a "1 / 3" count at the foot
 * (docs/app-api.md §8.2). Scrolling and paging are the client's: the wheel moves the list with no round trip.
 */
final class ListPainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        // As tall as its tallest page, so turning one doesn't move what's under it.
        List<AppTree.Node> children = node.children();
        int rows = rows(node);
        float tallest = 0;
        for (int first = 0; first < children.size(); first += paged(node) ? rows : 1) {
            tallest = Math.max(
                tallest,
                Stack.measure(children.subList(first, Math.min(children.size(), first + rows)), max, 0, m)
                    .h());
            if (!paged(node) && first + rows >= children.size()) break;
        }
        return new Size(max, tallest + (pages(node) > 1 ? m.style().listFoot : 0));
    }

    @Override
    public boolean stretches(AppTree.Node node) {
        return true;
    }

    @Override
    public void place(AppTree.Node node, String at, Box box, Layout.Place p) {
        List<AppTree.Node> children = node.children();
        int rows = rows(node);
        String name = View.name(node, at);
        int max = paged(node) ? pages(node) - 1 : Math.max(0, children.size() - rows);
        int offset = Math.min(
            p.view()
                .offset(name),
            max);
        int first = paged(node) ? offset * rows : offset;
        float foot = pages(node) > 1 ? p.style().listFoot : 0;
        p.scrolls(name, box, max, paged(node));
        float y = box.y();
        for (int i = first; i < Math.min(children.size(), first + rows); i++) {
            AppTree.Node child = children.get(i);
            float h = p.size(child, box.w())
                .h();
            p.child(child, Layout.child(at, i + 1), new Box(box.x(), y, box.w(), h));
            y += h;
        }
        if (foot > 0) p.target(node, at, new Box(box.x(), box.bottom() - foot, box.w(), foot), null, Layout.Kind.TURN);
    }

    private static int rows(AppTree.Node node) {
        long rows = (long) node.number("rows", 0);
        return rows <= 0 ? Integer.MAX_VALUE : (int) Math.min(rows, Integer.MAX_VALUE);
    }

    private static boolean paged(AppTree.Node node) {
        return node.bool("paged", false) && rows(node) < Integer.MAX_VALUE;
    }

    private static int pages(AppTree.Node node) {
        if (!paged(node)) return 1;
        return Math.max(
            1,
            (node.children()
                .size() + rows(node)
                - 1) / rows(node));
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        int pages = pages(node);
        if (pages <= 1) return;
        PhoneStyle s = look.style;
        // The page shown, as the layout placed it: the view's offset, kept inside the pages there are.
        int page = Math.min(look.view.offset(View.name(node, look.at(node))), pages - 1);
        String label = (page + 1) + " / " + pages;
        float y = box.bottom() - s.listFoot;
        Paint.right(
            c,
            label,
            box.right(),
            s.capitals(y, s.listFoot, s.small),
            s.small,
            look.hovered(node) ? s.white : Paint.LIGHT);
    }
}
