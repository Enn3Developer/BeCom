package com.enn3developer.becom.gui.phone.widget;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.logic.app.AppTree;

/** A moment, kept current on the client: "now", "5 min ago", or a clock time (docs/app-api.md §8.3). */
final class TimePainter implements WidgetPainter {

    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("H:mm");

    @Override
    public Size measure(AppTree.Node node, float max, Layout.Measure m) {
        PhoneStyle s = m.style();
        return new Size(
            Math.min(
                max,
                m.font()
                    .width(text(node, m.now()), s.body)),
            2 * s.textPad + s.line(s.body));
    }

    /** {@code node}'s moment as it reads at {@code now}, both in milliseconds. */
    static String text(AppTree.Node node, long now) {
        long at = (long) node.number("at", 0);
        if ("clock".equals(node.text("style"))) return CLOCK.format(
            Instant.ofEpochMilli(at)
                .atZone(ZoneId.systemDefault()));
        return ago(now - at);
    }

    /** How long ago {@code millis} was, in plain English. */
    static String ago(long millis) {
        long minutes = millis / 60_000;
        if (minutes < 1) return "now";
        if (minutes < 60) return minutes + " min ago";
        long hours = minutes / 60;
        if (hours < 24) return hours + " h ago";
        long days = hours / 24;
        return days == 1 ? "a day ago" : days + " days ago";
    }

    @Override
    public void paint(AppTree.Node node, Box box, Canvas c, Look look) {
        PhoneStyle s = look.style;
        c.text(text(node, look.now), box.x(), s.capitals(box.y(), box.h(), s.body), s.body, s.grey);
    }
}
