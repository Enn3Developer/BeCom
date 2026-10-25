package com.enn3developer.becom.gui.phone.widget;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.Glyphs;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.logic.app.AppTree;

/** An app's icon on its accent square, as its home tile has it (docs/app-api.md §8.3). */
final class AppIconPainter implements WidgetPainter {

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        float size = size(node, m.style());
        return new Size(Math.min(max, size), size);
    }

    static float size(AppTree.Node node, PhoneStyle s) {
        return switch (node.text("size")) {
            case "small" -> s.appIconSmall;
            case "large" -> s.appIconLarge;
            default -> s.appIconMedium;
        };
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        icon(c, box.x(), box.y(), size(node, look.style), look.app(node.text("app")), look.style);
    }

    /** {@code app}'s icon, {@code size} square: its 8 by 8 cells in the middle of its accent. */
    static void icon(Canvas c, float x, float y, float size, Look.App app, PhoneStyle s) {
        int accent = app == null ? Paint.DARK : app.accent() & 0xffffff;
        c.rect(x, y, size, size, accent);
        float cell = size * s.iconGlyph / 8;
        float at = (size - cell * 8) / 2;
        if (app == null || !Paint.appIcon(c, x + at, y + at, cell, app.icon()))
            Paint.glyph(c, x + at, y + at, cell, Glyphs.APP, Paint.WHITE, accent);
    }
}
