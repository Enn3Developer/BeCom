package com.enn3developer.becom.gui.phone.widget;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.logic.app.AppTree;

/** A key cap showing the key the player bound, theirs, not the default (docs/app-api.md §8.6). */
final class KeycapPainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        PhoneStyle s = m.style();
        String key = m.client()
            .key(node.text("bind"));
        return new Size(Math.min(max, Paint.keyCapWidth(m.font(), key, s.tiny)), Paint.KEY_CAP);
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        Paint.keyCap(c, box.x(), box.y(), look.key(node.text("bind")), look.style.tiny);
    }
}
