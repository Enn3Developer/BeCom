package com.enn3developer.becom.gui.phone.widget;

import java.util.List;

import com.enn3developer.becom.logic.app.AppTree;

/** Children one under another, each as wide as the stack: a column's, a section's, a page's body and a panel's. */
final class Stack {

    private Stack() {}

    /** How tall {@code children} are stacked {@code w} wide, {@code gap} apart; and as wide as the widest. */
    static Size measure(List<AppTree.Node> children, float w, float gap, Layout.Measure m) {
        float h = 0;
        float widest = 0;
        for (AppTree.Node child : children) {
            Size size = m.size(child, w);
            h += size.h();
            widest = Math.max(widest, size.w());
        }
        return new Size(widest, h + gap * Math.max(0, children.size() - 1));
    }

    /** Places {@code children} from {@code y} down, at {@code x} and {@code w} wide; returns where the stack ends. */
    static float place(List<AppTree.Node> children, String at, float x, float y, float w, float gap, Layout.Place p) {
        int n = 0;
        for (AppTree.Node child : children) {
            float h = p.size(child, w)
                .h();
            p.child(child, Layout.child(at, ++n), new Box(x, y, w, h));
            y += h + gap;
        }
        return y - (children.isEmpty() ? 0 : gap);
    }
}
