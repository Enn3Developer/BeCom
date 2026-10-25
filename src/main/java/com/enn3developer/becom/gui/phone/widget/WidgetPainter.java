package com.enn3developer.becom.gui.phone.widget;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.logic.app.AppTree;

/**
 * One kind of widget, measured, placed and drawn (docs/app-api.md §8.5). A painter knows its own widget and nothing
 * else: a container arranges its children's boxes and never draws their parts.
 */
public interface WidgetPainter {

    /** How big {@code node} is with at most {@code max} across: pure, with no GL and no state. */
    Size measure(AppTree.Node node, float max, Layout.Measure m);

    /** Whether it takes all the width it's given, sharing a row with the others that do; else just what it needs. */
    default boolean stretches(AppTree.Node node) {
        return false;
    }

    /**
     * Its parts, in the layout pass: a container places its children, and an interactive widget leaves what takes its
     * clicks. {@code at} is its address (docs/app-api.md §10.1).
     */
    default void place(AppTree.Node node, String at, Box box, Layout.Place p) {}

    /** Draws it in {@code box}, from the layout's boxes: painting changes no layout. */
    void paint(AppTree.Node node, Box box, Canvas canvas, Look look);
}
