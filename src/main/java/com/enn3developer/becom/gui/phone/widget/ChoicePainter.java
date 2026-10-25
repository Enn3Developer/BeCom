package com.enn3developer.becom.gui.phone.widget;

import java.util.List;
import java.util.Map;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.logic.app.AppTree;

/**
 * One of a few (docs/app-api.md §8.4): a choice's options as buttons, in {@code columns} when it says, the chosen one
 * lit; or a tab strip, the chosen tab underlined in the app's accent.
 */
final class ChoicePainter implements WidgetPainter {

    private final boolean tabs;

    ChoicePainter(boolean tabs) {
        this.tabs = tabs;
    }

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        PhoneStyle s = m.style();
        if (tabs) return new Size(max, s.tabHeight + 1);
        int rows = (options(node).size() + columns(node) - 1) / columns(node);
        return new Size(max, rows * s.optionHeight + (rows - 1) * s.gap + 2 * s.textPad);
    }

    @Override
    public boolean stretches(AppTree.Node node) {
        return true;
    }

    @Override
    public void place(AppTree.Node node, String at, Box box, Layout.Place p) {
        List<Map<String, Object>> options = options(node);
        for (int i = 0; i < options.size(); i++) p.target(
            node,
            at,
            cell(node, box, i, p.style()),
            String.valueOf(
                options.get(i)
                    .get("key")),
            Layout.Kind.SEND);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> options(AppTree.Node node) {
        return (List<Map<String, Object>>) node.get("options");
    }

    private int columns(AppTree.Node node) {
        int all = options(node).size();
        return tabs ? all : (int) Math.max(1, Math.min(all, node.number("columns", all)));
    }

    private Box cell(AppTree.Node node, Box box, int i, PhoneStyle s) {
        int columns = columns(node);
        float gap = tabs ? 0 : s.gap;
        float w = (box.w() - gap * (columns - 1)) / columns;
        float h = tabs ? s.tabHeight : s.optionHeight;
        float top = box.y() + (tabs ? 0 : s.textPad);
        return new Box(box.x() + (i % columns) * (w + gap), top + (i / columns) * (h + gap), w, h);
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        PhoneStyle s = look.style;
        List<Map<String, Object>> options = options(node);
        String chosen = node.text("value");
        if (tabs) c.rect(box.x(), box.bottom() - 1, box.w(), 1, s.line);
        for (int i = 0; i < options.size(); i++) {
            String key = String.valueOf(
                options.get(i)
                    .get("key"));
            String text = String.valueOf(
                options.get(i)
                    .get("text"));
            Box b = cell(node, box, i, s);
            boolean on = key.equals(chosen);
            boolean hovered = look.hovered(node, key);
            if (tabs) {
                if (hovered && !on) c.rect(b.x(), b.y(), b.w(), b.h(), s.hover);
                Paint.centered(
                    c,
                    Paint.fit(c, text, s.field, b.w() - 2 * s.tabPad),
                    b.x() + b.w() / 2,
                    s.capitals(b.y(), b.h(), s.field),
                    s.field,
                    on ? s.white : s.grey);
                if (on) c.rect(b.x(), b.bottom() - s.tabLine, b.w(), s.tabLine, look.bar);
                continue;
            }
            Paint.Style style = on ? Paint.Style.ON : Paint.Style.PLAIN;
            Paint.box(
                c,
                b.x(),
                b.y(),
                b.w(),
                b.h(),
                s.bevel,
                hovered && !on ? Paint.brighter(style.face) : style.face,
                style.light,
                style.dark);
            Paint.centered(
                c,
                Paint.fit(c, text, s.field, b.w() - 2 * (s.bevel + s.tabPad)),
                b.x() + b.w() / 2,
                s.capitals(b.y(), b.h(), s.field),
                s.field,
                on ? s.background : s.white);
        }
    }
}
