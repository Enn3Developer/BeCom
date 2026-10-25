package com.enn3developer.becom.gui.phone.widget;

import java.util.List;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.logic.app.AppTree;

/**
 * Pixel art, as an app's icon is drawn (docs/app-api.md §8.3): each cell a digit of Minecraft's text colours, {@code .}
 * or {@code 0} for none, and {@code #} in the image's tone; {@code scale} pixels a cell.
 */
final class ImagePainter implements WidgetPainter {

    @Override
    @SuppressWarnings("unchecked")
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        List<String> rows = (List<String>) node.get("rows");
        float cell = cell(node, m.style());
        return new Size(
            Math.min(
                max,
                rows.get(0)
                    .length() * cell),
            rows.size() * cell);
    }

    private static float cell(AppTree.Node node, PhoneStyle s) {
        return (float) Math.max(1, node.number("scale", s.imageCell));
    }

    @Override
    @SuppressWarnings("unchecked")
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        PhoneStyle s = look.style;
        pixels(
            c,
            (List<String>) node.get("rows"),
            box.x(),
            box.y(),
            cell(node, s),
            s.tone(node.text("tone"), look.accent, s.text));
    }

    /** Draws {@code rows} of pixel art at {@code x, y}, {@code cell} a cell, {@code #} in {@code tone}. */
    static void pixels(Canvas c, List<String> rows, float x, float y, float cell, int tone) {
        for (int r = 0; r < rows.size(); r++) {
            String row = rows.get(r);
            for (int col = 0; col < row.length(); col++) {
                char ch = row.charAt(col);
                if (ch == '.' || ch == '0') continue;
                int colour = ch == '#' ? tone : Paint.textColour(Character.digit(ch, 16));
                c.rect(x + col * cell, y + r * cell, cell, cell, colour);
            }
        }
    }
}
