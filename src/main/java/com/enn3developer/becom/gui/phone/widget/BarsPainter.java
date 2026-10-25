package com.enn3developer.becom.gui.phone.widget;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.Paint;
import com.enn3developer.becom.logic.SignalLevel;
import com.enn3developer.becom.logic.app.AppTree;

/**
 * Signal bars in the level's colour, small or big, with the level's word over them for {@code word}
 * (docs/app-api.md §8.3).
 */
final class BarsPainter implements WidgetPainter {

    private static final String[] WORDS = { "None", "Low", "Medium", "High", "Max" };

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        PhoneStyle s = m.style();
        float scale = scale(node, s);
        float w = Paint.BARS_WIDTH * scale;
        float h = Paint.BARS_HEIGHT * scale;
        if (node.bool("word", false)) {
            w = Math.max(
                w,
                m.font()
                    .width(word(node), s.tiny));
            h += s.line(s.tiny) + s.textPad;
        }
        return new Size(Math.min(max, w), h);
    }

    private static float scale(AppTree.Node node, PhoneStyle s) {
        return node.bool("big", false) ? s.bigBars : 1;
    }

    private static SignalLevel level(AppTree.Node node) {
        return SignalLevel.byOrdinal((int) node.number("level", 0));
    }

    private static String word(AppTree.Node node) {
        return WORDS[level(node).ordinal()];
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        PhoneStyle s = look.style;
        SignalLevel level = level(node);
        float y = box.y();
        if (node.bool("word", false)) {
            c.text(word(node), box.x(), s.capitals(y, s.line(s.tiny), s.tiny), s.tiny, Paint.level(level));
            y += s.line(s.tiny) + s.textPad;
        }
        Paint.bars(c, box.x(), y, level, scale(node, s));
    }
}
