package com.enn3developer.becom.logic.app;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The flat list of widgets today's phone screen draws for an app (the phone app kit), until the widget renderer draws
 * {@link AppTree}'s trees itself. Lua apps send it as a table, read here from what OpenComputers hands Java: a table of
 * widget tables, each with a {@code type}. A {@code list} widget's rows join the list in its place; the phone pages a
 * long list itself. Anything malformed is left out rather than failing the app, and every string and the widget count
 * are capped, since a phone draws what any app sends.
 */
public final class FlatTree {

    public static final int MAX_WIDGETS = 128;
    public static final int MAX_TEXT = 64;
    public static final int MAX_ID = 32;

    private FlatTree() {}

    /** How a value or a bar is coloured: plain, or a signal level's colour. */
    public enum Level {

        PLAIN,
        LOW,
        MEDIUM,
        HIGH,
        MAX;

        private static final Level[] VALUES = values();

        public static Level byOrdinal(int ordinal) {
            return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : PLAIN;
        }

        static Level of(Object o) {
            if (!(o instanceof String s)) return PLAIN;
            for (Level level : VALUES) if (level.name()
                .equalsIgnoreCase(s)) return level;
            return PLAIN;
        }
    }

    /** A button's look. */
    public enum Style {

        PLAIN,
        GO,
        DANGER;

        private static final Style[] VALUES = values();

        public static Style byOrdinal(int ordinal) {
            return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : PLAIN;
        }

        static Style of(Object o) {
            if (!(o instanceof String s)) return PLAIN;
            for (Style style : VALUES) if (style.name()
                .equalsIgnoreCase(s)) return style;
            return PLAIN;
        }
    }

    /** Ordinals go on the wire, so constants are only ever appended. */
    public enum Kind {

        HEADING,
        TEXT,
        VALUE,
        PROGRESS,
        TOGGLE,
        BUTTON,
        ITEM,
        INPUT;

        private static final Kind[] VALUES = values();

        public static Kind byOrdinal(int ordinal) {
            return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : TEXT;
        }
    }

    /**
     * One widget, flat: {@code id} names what it sends back (toggles, buttons and inputs), {@code label} is its text,
     * {@code value} a value's text, a toggle's "true" or "false", an item's name or an input's hint, {@code fraction}
     * a progress bar's fill, and {@code extra} an item's count or value.
     */
    public record Widget(Kind kind, String id, String label, String value, double fraction, Level level, Style style,
        String extra) {

        public static Widget text(Kind kind, String label) {
            return new Widget(kind, "", label, "", 0, Level.PLAIN, Style.PLAIN, "");
        }
    }

    // region Flattening a tree

    /**
     * {@code page} as today's painter draws it, top to bottom: layouts give way to their children, and what it can't
     * draw is left out. A widget that takes clicks is named as {@link Clicks#id} says, with a part for one of its
     * parts (a choice's option, a stepper's - and +), so a click says which view it was made on.
     */
    public static List<Widget> flatten(AppTree.Node page, long rev) {
        List<Widget> out = new ArrayList<>();
        String title = page.text("title");
        if (!title.isEmpty()) out.add(Widget.text(Kind.HEADING, title));
        flatten(out, page.children(), "", rev);
        if (page.get("foot") instanceof List<?>foot) {
            List<AppTree.Node> nodes = new ArrayList<>();
            for (Object node : foot) nodes.add((AppTree.Node) node);
            flatten(out, nodes, "foot", rev);
        }
        return out.size() > MAX_WIDGETS ? List.copyOf(out.subList(0, MAX_WIDGETS)) : List.copyOf(out);
    }

    private static void flatten(List<Widget> out, List<AppTree.Node> nodes, String parent, long rev) {
        int i = 0;
        for (AppTree.Node node : nodes) {
            String at = parent.isEmpty() ? Integer.toString(++i) : parent + "." + ++i;
            flatten(out, node, at, rev);
        }
    }

    private static void flatten(List<Widget> out, AppTree.Node n, String at, long rev) {
        String id = Clicks.id(rev, n, at, null);
        Level level = level(n.text("tone"));
        switch (n.type()) {
            case "row", "column", "grid", "list" -> flatten(out, n.children(), at, rev);
            case "section" -> {
                if (!n.text("text")
                    .isEmpty()) out.add(Widget.text(Kind.HEADING, n.text("text")));
                flatten(out, n.children(), at, rev);
            }
            case "heading", "display" -> out.add(Widget.text(Kind.HEADING, n.text("text")));
            case "text", "badge" -> out.add(new Widget(Kind.TEXT, "", n.text("text"), "", 0, level, Style.PLAIN, ""));
            case "face" -> out.add(
                Widget.text(
                    Kind.TEXT,
                    n.text("text")
                        .isEmpty() ? n.text("player") : n.text("text")));
            case "big" -> out.add(new Widget(Kind.VALUE, "", n.text("text"), n.text("sub"), 0, level, Style.PLAIN, ""));
            case "value" -> out
                .add(new Widget(Kind.VALUE, "", n.text("text"), n.text("value"), 0, level, Style.PLAIN, ""));
            case "progress", "meter", "share" -> out
                .add(new Widget(Kind.PROGRESS, "", n.text("text"), "", n.number("value", 0), level, Style.PLAIN, ""));
            case "bars" -> out.add(
                new Widget(
                    Kind.VALUE,
                    "",
                    "",
                    LEVELS[(int) n.number("level", 0)],
                    0,
                    Level.byOrdinal((int) n.number("level", 0)),
                    Style.PLAIN,
                    ""));
            case "item" -> out.add(
                new Widget(
                    Kind.ITEM,
                    "",
                    n.text("text"),
                    n.text("item"),
                    0,
                    Level.PLAIN,
                    Style.PLAIN,
                    n.text("value")));
            case "duration" -> out.add(Widget.text(Kind.TEXT, minutes((long) n.number("minutes", 0))));
            case "button", "link", "control" -> out.add(
                new Widget(
                    Kind.BUTTON,
                    id,
                    n.text("text")
                        .isEmpty() ? n.text("glyph") : n.text("text"),
                    "",
                    0,
                    Level.PLAIN,
                    style(n.text("style")),
                    ""));
            case "entry" -> entry(out, n, rev, at);
            case "toggle" -> out.add(
                new Widget(
                    Kind.TOGGLE,
                    id,
                    n.text("text"),
                    String.valueOf(n.bool("value", false)),
                    0,
                    Level.PLAIN,
                    Style.PLAIN,
                    ""));
            case "input" -> out.add(new Widget(Kind.INPUT, id, "", n.text("hint"), 0, Level.PLAIN, Style.PLAIN, ""));
            case "slider", "stepper" -> {
                out.add(
                    new Widget(
                        Kind.VALUE,
                        "",
                        n.text("text"),
                        number(n.number("value", 0)),
                        0,
                        Level.PLAIN,
                        Style.PLAIN,
                        ""));
                out.add(new Widget(Kind.BUTTON, Clicks.id(rev, n, at, "-"), "-", "", 0, Level.PLAIN, Style.PLAIN, ""));
                out.add(new Widget(Kind.BUTTON, Clicks.id(rev, n, at, "+"), "+", "", 0, Level.PLAIN, Style.PLAIN, ""));
            }
            case "choice", "tabs" -> {
                for (Object o : (List<?>) n.get("options")) {
                    Map<?, ?> option = (Map<?, ?>) o;
                    boolean chosen = option.get("key")
                        .equals(n.get("value"));
                    out.add(
                        new Widget(
                            Kind.BUTTON,
                            Clicks.id(rev, n, at, (String) option.get("key")),
                            (String) option.get("text"),
                            "",
                            0,
                            Level.PLAIN,
                            chosen ? Style.GO : Style.PLAIN,
                            ""));
                }
            }
            case "pager" -> {
                out.add(
                    new Widget(
                        Kind.VALUE,
                        "",
                        "",
                        number(n.number("page", 1)) + " / " + number(n.number("pages", 1)),
                        0,
                        Level.PLAIN,
                        Style.PLAIN,
                        ""));
                out.add(
                    new Widget(Kind.BUTTON, Clicks.id(rev, n, at, "prev"), "<", "", 0, Level.PLAIN, Style.PLAIN, ""));
                out.add(
                    new Widget(Kind.BUTTON, Clicks.id(rev, n, at, "next"), ">", "", 0, Level.PLAIN, Style.PLAIN, ""));
            }
            default -> {}
        }
    }

    private static void entry(List<Widget> out, AppTree.Node n, long rev, String at) {
        String label = n.text("inline")
            .isEmpty() ? n.text("text") : n.text("text") + " " + n.text("inline");
        if (n.get("on") != null)
            out.add(new Widget(Kind.BUTTON, Clicks.id(rev, n, at, null), label, "", 0, Level.PLAIN, Style.PLAIN, ""));
        else out.add(new Widget(Kind.VALUE, "", label, n.text("sub"), 0, Level.PLAIN, Style.PLAIN, ""));
        if (n.get("action") instanceof Map<?, ?>action) out.add(
            new Widget(
                Kind.BUTTON,
                Clicks.id(rev, n, at, "action"),
                (String) action.get("glyph"),
                "",
                0,
                Level.PLAIN,
                Style.GO,
                ""));
        if (n.get("menu") instanceof List<?>menu) {
            int i = 0;
            for (Object o : menu) {
                Map<?, ?> item = (Map<?, ?>) o;
                out.add(
                    new Widget(
                        Kind.BUTTON,
                        Clicks.id(rev, n, at, "menu." + ++i),
                        (String) item.get("text"),
                        "",
                        0,
                        Level.PLAIN,
                        Style.PLAIN,
                        ""));
            }
        }
    }

    private static final String[] LEVELS = { "none", "low", "medium", "high", "max" };

    private static Level level(String tone) {
        return switch (tone) {
            case "bad" -> Level.LOW;
            case "warn" -> Level.MEDIUM;
            case "good" -> Level.MAX;
            default -> Level.PLAIN;
        };
    }

    private static Style style(String style) {
        return switch (style) {
            case "go", "on" -> Style.GO;
            case "danger", "warn" -> Style.DANGER;
            default -> Style.PLAIN;
        };
    }

    private static String number(double d) {
        return d == Math.rint(d) && Math.abs(d) < 1e15 ? Long.toString((long) d) : Double.toString(d);
    }

    private static String minutes(long minutes) {
        if (minutes < 0) return "for ever";
        return minutes >= 60 ? minutes / 60 + " h " + minutes % 60 + " min" : minutes + " min";
    }

    // endregion

    /** The widgets in a Lua table of widget tables, in order, with lists flattened. */
    public static List<Widget> parse(Object tree) {
        List<Widget> widgets = new ArrayList<>();
        if (tree instanceof Map<?, ?>map) add(widgets, map, 0, 0);
        return Collections.unmodifiableList(widgets);
    }

    // How deep sequences of sequences go before the rest is dropped: a table holding itself would never end.
    private static final int MAX_NESTING = 4;

    private static void add(List<Widget> widgets, Map<?, ?> table, int depth, int nesting) {
        if (nesting > MAX_NESTING) return;
        // A widget table has a type; anything else is a sequence of them, keyed 1, 2, 3... as Lua sends arrays.
        if (table.get("type") instanceof String) {
            addWidget(widgets, table, depth);
            return;
        }
        for (int i = 1; i <= Math.min(table.size(), MAX_WIDGETS * 4) && widgets.size() < MAX_WIDGETS; i++) {
            Object child = at(table, i);
            if (child instanceof Map<?, ?>map) add(widgets, map, depth, nesting + 1);
        }
    }

    private static void addWidget(List<Widget> widgets, Map<?, ?> t, int depth) {
        if (widgets.size() >= MAX_WIDGETS) return;
        String type = ((String) t.get("type")).toLowerCase(Locale.ROOT);
        switch (type) {
            case "heading" -> widgets.add(Widget.text(Kind.HEADING, str(t.get("text"))));
            case "text" -> widgets.add(Widget.text(Kind.TEXT, str(t.get("text"))));
            case "value" -> widgets.add(
                new Widget(
                    Kind.VALUE,
                    "",
                    str(t.get("label")),
                    str(t.get("value")),
                    0,
                    Level.of(t.get("level")),
                    Style.PLAIN,
                    ""));
            case "progress" -> widgets.add(
                new Widget(
                    Kind.PROGRESS,
                    "",
                    str(t.get("label")),
                    "",
                    clamp(num(t.get("value"))),
                    Level.of(t.get("level")),
                    Style.PLAIN,
                    ""));
            case "toggle" -> widgets.add(
                new Widget(
                    Kind.TOGGLE,
                    id(t.get("id")),
                    str(t.get("label")),
                    String.valueOf(Boolean.TRUE.equals(t.get("on"))),
                    0,
                    Level.PLAIN,
                    Style.PLAIN,
                    ""));
            case "button" -> widgets.add(
                new Widget(
                    Kind.BUTTON,
                    id(t.get("id")),
                    str(t.get("label")),
                    "",
                    0,
                    Level.PLAIN,
                    Style.of(t.get("style")),
                    ""));
            case "item" -> widgets.add(
                new Widget(
                    Kind.ITEM,
                    "",
                    str(t.get("label")),
                    str(t.get("item")),
                    0,
                    Level.PLAIN,
                    Style.PLAIN,
                    str(t.get("value"))));
            case "input" -> widgets
                .add(new Widget(Kind.INPUT, id(t.get("id")), "", str(t.get("hint")), 0, Level.PLAIN, Style.PLAIN, ""));
            case "list" -> {
                // Lists don't nest: a list's rows are widgets, not more lists.
                if (depth == 0 && t.get("rows") instanceof Map<?, ?>rows) add(widgets, rows, depth + 1, 0);
            }
            default -> {}
        }
    }

    /** Lua arrays come through keyed by doubles or integers, whichever the architecture uses. */
    private static Object at(Map<?, ?> table, int i) {
        Object v = table.get(i);
        if (v == null) v = table.get((double) i);
        if (v == null) v = table.get((long) i);
        return v;
    }

    static String str(Object o) {
        if (o == null) return "";
        String s;
        if (o instanceof byte[]bytes) s = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
        else if (o instanceof Double d && d == Math.rint(d) && Math.abs(d) < 1e15) s = String.valueOf(d.longValue());
        else s = String.valueOf(o);
        return AppTree.cap(s, MAX_TEXT);
    }

    private static String id(Object o) {
        return AppTree.cap(str(o), MAX_ID);
    }

    private static double num(Object o) {
        return o instanceof Number n ? n.doubleValue() : 0;
    }

    private static double clamp(double d) {
        return Double.isNaN(d) ? 0 : Math.max(0, Math.min(1, d));
    }

}
