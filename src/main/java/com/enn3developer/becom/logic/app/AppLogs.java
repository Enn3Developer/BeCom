package com.enn3developer.becom.logic.app;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * One phone's app logs (docs/app-api.md §6.3): each app's last lines, kept by the host, so they outlive the cold
 * starts and crashes they're needed for. The host adds its own: a dropped message, an eviction, a crash's traceback.
 * Pure, so the rules are tested without a world.
 */
public final class AppLogs {

    public enum Level {

        DEBUG,
        INFO,
        WARN,
        ERROR;

        public String word() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** The level {@code word} names; info for anything else. */
        public static Level of(String word) {
            for (Level level : values()) if (level.word()
                .equals(word)) return level;
            return INFO;
        }
    }

    /** One line: {@code time} is the world's total time it was logged at. */
    public record Line(long time, Level level, String text) {}

    /** How long a line may be; past it, it's cut with an ellipsis. */
    public static final int MAX_LINE = 128;

    private final Map<String, Deque<Line>> byApp = new LinkedHashMap<>();
    private int lines = 100;

    /** Each app keeps this many lines; older ones go. */
    public void setLines(int lines) {
        this.lines = Math.max(1, lines);
    }

    public void add(String app, long time, Level level, String text) {
        Deque<Line> log = byApp.computeIfAbsent(app, a -> new ArrayDeque<>());
        log.addLast(new Line(time, level, AppTree.clip(text, MAX_LINE)));
        while (log.size() > lines) log.removeFirst();
    }

    /** An app's lines, oldest first. */
    public List<Line> of(String app) {
        Deque<Line> log = byApp.get(app);
        return log == null ? List.of() : List.copyOf(log);
    }

    /** An app's last {@code n} lines, oldest first. */
    public List<Line> last(String app, int n) {
        List<Line> all = of(app);
        return all.subList(Math.max(0, all.size() - n), all.size());
    }

    /** A line as it was saved, after the app's others. */
    public void restore(String app, Line line) {
        Deque<Line> log = byApp.computeIfAbsent(app, a -> new ArrayDeque<>());
        log.addLast(line);
        while (log.size() > lines) log.removeFirst();
    }

    /** Forgets an app's log: it was uninstalled. */
    public boolean forget(String app) {
        return byApp.remove(app) != null;
    }

    /** Every app's log, for saving. */
    public Map<String, List<Line>> all() {
        Map<String, List<Line>> out = new LinkedHashMap<>();
        for (Map.Entry<String, Deque<Line>> e : byApp.entrySet()) out.put(e.getKey(), new ArrayList<>(e.getValue()));
        return out;
    }

    public boolean isEmpty() {
        return byApp.isEmpty();
    }
}
