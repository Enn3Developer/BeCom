package com.enn3developer.becom.gui.phone.widget;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.logic.app.AppTree;

/** The call's video tiles, four by three (docs/app-api.md §8.3); dark while there's no call to show. */
final class VideoPainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        return new Size(max, Math.round(max * 3 / 4));
    }

    @Override
    public boolean stretches(AppTree.Node node) {
        return true;
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        c.rect(box.x(), box.y(), box.w(), box.h(), look.style.fieldFace);
        if (look.video() != null) c.drawable(look.video(), box.x(), box.y(), box.w(), box.h());
    }
}
