package com.enn3developer.becom.logic.app;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import com.enn3developer.becom.api.Use;

/**
 * What an app shows (how phone apps work): a tree of BeCom's widgets, never pixels. Both runtimes build it as plain
 * data, one table per widget with its {@code type}, its fields, and its children in order, and this is the one place
 * that decides whether it's a tree a phone draws. Unknown widgets, unknown fields, wrong types and unknown values are
 * refused, naming the widget by where it is. BeCom OS checks an app's widgets against {@link #schema()} as the app
 * makes them, so a mistake points at the app's own line; this check is the one that counts.
 * <p>
 * A widget is addressed by its {@code key} when it has one, else by its place: {@code 3.2} is the second child of the
 * body's third, and {@code foot.1} the foot's first.
 */
public final class AppTree {

    /** How many characters of text a widget shows; past it, the text is cut with a visible ellipsis. */
    public static final int MAX_TEXT = 256;
    public static final int MAX_ID = 32;
    /** Widgets in one view, all of them counted. */
    public static final int MAX_WIDGETS = 512;
    /** How deep rows, columns, grids and sections nest. */
    public static final int MAX_NESTING = 4;
    public static final String ELLIPSIS = "…";

    // Messages: dotted names of [a-z0-9_] segments, at least two of them, the first naming whose they are.
    private static final Pattern MESSAGE = Pattern.compile("[a-z0-9_]+(\\.[a-z0-9_]+)+");
    private static final int MAX_MESSAGE = 64;
    /**
     * The system's messages by namespace (docs/app-api.md §4.2): what an app may handle in a namespace of the
     * system's. {@code mod} has none of its own; a service's answer comes as the app's own result message.
     */
    public static final Map<String, List<String>> SYSTEM = Map.of(
        "app",
        List.of("start", "open", "close", "back", "key", "failed", "allowed"),
        "phone",
        List.of("signal"),
        "me",
        List.of("connected", "disconnected", "job"),
        "mod",
        List.of(),
        "calls",
        List.of("incoming", "changed", "key"),
        "contacts",
        List.of("changed"),
        "history",
        List.of("changed"),
        "settings",
        List.of("changed"),
        "apps",
        List.of("changed"),
        "store",
        List.of("changed"));
    /** The namespaces of system messages, which no app sends to: an app's own messages go elsewhere. */
    public static final Set<String> RESERVED = SYSTEM.keySet();
    private static final Pattern ITEM = Pattern.compile("[^:\\s]+:[^:\\s]+(:\\d+)?");
    private static final Pattern PLAYER = Pattern.compile("[A-Za-z0-9_]{1,16}");
    private static final Pattern APP = Pattern.compile("[a-z0-9_]{1,32}");
    private static final Pattern PIXELS = Pattern.compile("[0-9a-f.#]*");
    private static final int MAX_PIXELS = 32;
    private static final int MAX_OPTIONS = 16;
    private static final int MAX_MENU = 8;
    private static final int MAX_KEYS = 3;
    private static final int MAX_VALUES = 64;
    private static final int MAX_SHORT = 32;
    // A fraction a sum of floats left a hair past 0 or 1 is that end, not a mistake.
    private static final double SLACK = 1e-9;

    private AppTree() {}

    // region The widgets

    /** What a field holds. */
    enum Type {

        TEXT,
        SHORT,
        MESSAGE,
        BOOL,
        FRACTION,
        NUMBER,
        COUNT,
        LEVEL,
        CHOICE,
        ITEM,
        PLAYER,
        APP,
        KEY,
        OPTIONS,
        MENU,
        BADGE,
        ACTION,
        KEYS,
        ROWS,
        VALUES,
        WIDGETS;

        String word() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    record Field(Type type, List<String> values, boolean required) {}

    /**
     * One kind of widget: its fields, whether it holds children, whether it takes clicks, and where it may be: on the
     * screen, on the HUD, or both.
     */
    record Kind(String name, Map<String, Field> fields, boolean children, boolean interactive, boolean screen,
        boolean hud) {}

    private static final List<String> TONES = List.of("plain", "dim", "good", "info", "warn", "bad", "accent");
    private static final List<String> STYLES = List.of("plain", "go", "warn", "danger", "on", "flat", "key");
    private static final List<String> GLYPHS = List.of(
        "phone",
        "contacts",
        "recent",
        "signal",
        "settings",
        "store",
        "app",
        "add",
        "camera",
        "rear",
        "cross",
        "back",
        "network",
        "notify",
        "missed",
        "incoming",
        "outgoing",
        "block");
    private static final List<String> BORDERS = List
        .of("plain", "dim", "good", "info", "warn", "bad", "accent", "none");
    private static final List<String> ANCHORS = List
        .of("top_left", "top_right", "bottom_left", "bottom_right", "corner", "hotbar_right", "hotbar_above");

    private static final Map<String, Kind> KINDS = new LinkedHashMap<>();

    private static final class Builder {

        private final String name;
        private final Map<String, Field> fields = new LinkedHashMap<>();
        private boolean children, interactive, screen = true, hud;

        Builder(String name) {
            this.name = name;
            fields.put("key", new Field(Type.KEY, List.of(), false));
        }

        Builder field(String field, Type type) {
            fields.put(field, new Field(type, List.of(), false));
            return this;
        }

        Builder required(String field, Type type) {
            fields.put(field, new Field(type, List.of(), true));
            return this;
        }

        Builder choice(String field, List<String> values) {
            fields.put(field, new Field(Type.CHOICE, values, false));
            return this;
        }

        Builder requiredChoice(String field, List<String> values) {
            fields.put(field, new Field(Type.CHOICE, values, true));
            return this;
        }

        Builder children() {
            children = true;
            return this;
        }

        /** It takes clicks, so it may be switched off. */
        Builder interactive() {
            interactive = true;
            return field("enabled", Type.BOOL);
        }

        Builder hudToo() {
            hud = true;
            return this;
        }

        Builder hudOnly() {
            screen = false;
            hud = true;
            return this;
        }

        void add() {
            KINDS.put(name, new Kind(name, Collections.unmodifiableMap(fields), children, interactive, screen, hud));
        }
    }

    private static Builder kind(String name) {
        return new Builder(name);
    }

    static {
        // The page, and layout.
        kind("page").children()
            .field("title", Type.TEXT)
            .field("bar", Type.BOOL)
            .choice("tone", TONES)
            .field("foot", Type.WIDGETS)
            .add();
        kind("row").children()
            .field("gap", Type.COUNT)
            .hudToo()
            .add();
        kind("column").children()
            .hudToo()
            .add();
        kind("grid").children()
            .field("columns", Type.COUNT)
            .add();
        kind("section").children()
            .field("text", Type.TEXT)
            .add();
        kind("list").children()
            .field("rows", Type.COUNT)
            .field("paged", Type.BOOL)
            .add();
        kind("divider").add();
        kind("space").field("size", Type.COUNT)
            .add();
        // Display.
        kind("heading").required("text", Type.TEXT)
            .add();
        kind("text").required("text", Type.TEXT)
            .choice("tone", TONES)
            .field("small", Type.BOOL)
            .choice("align", List.of("left", "center", "right"))
            .hudToo()
            .add();
        kind("big").required("text", Type.TEXT)
            .field("sub", Type.TEXT)
            .choice("tone", TONES)
            .add();
        kind("value").required("text", Type.TEXT)
            .field("value", Type.TEXT)
            .choice("tone", TONES)
            .hudToo()
            .add();
        kind("badge").field("text", Type.TEXT)
            .choice("tone", TONES)
            .choice("glyph", GLYPHS)
            .hudToo()
            .add();
        kind("progress").field("text", Type.TEXT)
            .field("value", Type.FRACTION)
            .choice("tone", TONES)
            .hudToo()
            .add();
        kind("share").field("image", Type.ROWS)
            .required("text", Type.TEXT)
            .field("value", Type.FRACTION)
            .field("label", Type.TEXT)
            .choice("tone", TONES)
            .add();
        kind("meter").field("text", Type.TEXT)
            .field("value", Type.FRACTION)
            .choice("tone", TONES)
            .add();
        kind("bars").required("level", Type.LEVEL)
            .field("big", Type.BOOL)
            .field("word", Type.BOOL)
            .hudToo()
            .add();
        kind("chart").required("values", Type.VALUES)
            .choice("kind", List.of("line", "bar"))
            .field("min", Type.NUMBER)
            .field("max", Type.NUMBER)
            .choice("tone", TONES)
            .add();
        kind("item").required("item", Type.ITEM)
            .field("text", Type.TEXT)
            .field("value", Type.TEXT)
            .hudToo()
            .add();
        kind("face").required("player", Type.PLAYER)
            .field("text", Type.TEXT)
            .hudToo()
            .add();
        kind("image").required("rows", Type.ROWS)
            .field("scale", Type.COUNT)
            .choice("tone", TONES)
            .hudToo()
            .add();
        kind("appicon").required("app", Type.APP)
            .choice("size", List.of("small", "medium", "large"))
            .add();
        kind("time").required("at", Type.NUMBER)
            .choice("style", List.of("ago", "clock"))
            .add();
        kind("duration").required("minutes", Type.NUMBER)
            .add();
        kind("display").field("text", Type.TEXT)
            .field("cursor", Type.BOOL)
            .add();
        kind("video").hudToo()
            .add();
        // Interactive.
        kind("button").interactive()
            .field("text", Type.TEXT)
            .required("on", Type.MESSAGE)
            .choice("style", STYLES)
            .choice("glyph", GLYPHS)
            .field("progress", Type.FRACTION)
            .add();
        kind("link").interactive()
            .required("text", Type.TEXT)
            .required("on", Type.MESSAGE)
            .add();
        kind("entry").field("player", Type.PLAYER)
            .field("chip", Type.SHORT)
            .field("item", Type.ITEM)
            .field("app", Type.APP)
            .choice("glyph", GLYPHS)
            .field("bars", Type.LEVEL)
            .required("text", Type.TEXT)
            .field("inline", Type.TEXT)
            .field("sub", Type.TEXT)
            .choice("sub_tone", TONES)
            .field("chevron", Type.BOOL)
            .field("count", Type.COUNT)
            .field("badge", Type.BADGE)
            .field("action", Type.ACTION)
            .field("on", Type.MESSAGE)
            .field("menu", Type.MENU)
            .field("padded", Type.BOOL)
            .field("enabled", Type.BOOL)
            .add();
        kind("toggle").interactive()
            .required("text", Type.TEXT)
            .field("sub", Type.TEXT)
            .field("value", Type.BOOL)
            .required("on", Type.MESSAGE)
            .field("padded", Type.BOOL)
            .add();
        kind("control").interactive()
            .requiredChoice("glyph", GLYPHS)
            .field("text", Type.TEXT)
            .field("value", Type.BOOL)
            .choice("style", STYLES)
            .required("on", Type.MESSAGE)
            .field("large", Type.BOOL)
            .field("keys", Type.KEYS)
            .add();
        kind("input").interactive()
            .field("value", Type.TEXT)
            .field("hint", Type.TEXT)
            .choice("kind", List.of("text", "number", "search"))
            .required("on", Type.MESSAGE)
            .add();
        for (String slider : List.of("slider", "stepper")) {
            kind(slider).interactive()
                .field("text", Type.TEXT)
                .field("value", Type.NUMBER)
                .required("min", Type.NUMBER)
                .required("max", Type.NUMBER)
                .field("step", Type.NUMBER)
                .required("on", Type.MESSAGE)
                .add();
        }
        kind("choice").interactive()
            .field("value", Type.SHORT)
            .required("options", Type.OPTIONS)
            .field("columns", Type.COUNT)
            .required("on", Type.MESSAGE)
            .add();
        kind("tabs").interactive()
            .field("value", Type.SHORT)
            .required("options", Type.OPTIONS)
            .required("on", Type.MESSAGE)
            .add();
        kind("pager").interactive()
            .field("page", Type.COUNT)
            .required("pages", Type.COUNT)
            .required("on", Type.MESSAGE)
            .add();
        // The HUD's own.
        kind("hud").hudOnly()
            .children()
            .choice("anchor", ANCHORS)
            .choice("when", List.of("carried", "held"))
            .choice("border", BORDERS)
            .add();
        kind("keycap").hudOnly()
            .requiredChoice("bind", List.of("phone", "sneak"))
            .add();
    }

    // endregion

    // region The tree

    /**
     * One widget, checked: its kind, its fields as the phone draws them (text cut to {@link #MAX_TEXT}, numbers as
     * {@code Long} or {@code Double}, a message as a table with its {@code type}), and its children in order.
     */
    public record Node(String type, Map<String, Object> fields, List<Node> children) {

        public Object get(String field) {
            return fields.get(field);
        }

        public String text(String field) {
            Object v = fields.get(field);
            return v instanceof String s ? s : "";
        }

        public boolean bool(String field, boolean otherwise) {
            return fields.get(field) instanceof Boolean b ? b : otherwise;
        }

        public double number(String field, double otherwise) {
            return fields.get(field) instanceof Number n ? n.doubleValue() : otherwise;
        }

        /** The message it sends, as a table with its {@code type}; null for none. */
        @SuppressWarnings("unchecked")
        public Map<Object, Object> message(String field) {
            return fields.get(field) instanceof Map<?, ?>m ? (Map<Object, Object>) m : null;
        }

        /** Whether it takes clicks: an interactive kind, or an entry with something to tap. */
        public boolean interactive() {
            Kind kind = KINDS.get(type);
            if (kind != null && kind.interactive()) return true;
            return "entry".equals(type)
                && (fields.containsKey("on") || fields.containsKey("menu") || fields.containsKey("action"));
        }
    }

    /** A tree that isn't one the phone draws, saying which widget and why. */
    public static final class Invalid extends IllegalArgumentException {

        public Invalid(String message) {
            super(message);
        }
    }

    /**
     * The page {@code view} returned, checked. A plain list of widgets is a page titled with the app's name.
     *
     * @param uses what the app may use: {@code video} needs {@code calls}
     * @throws Invalid naming the first widget that's wrong, and why
     */
    public static Node page(Object view, String appName, Set<Use> uses) {
        if (!(view instanceof Map<?, ?>table)) throw new Invalid("view returned " + kindOf(view) + ", not a page");
        Checker checker = new Checker(false, uses);
        Object type = table.get("type");
        Node page;
        if (type == null) {
            Map<Object, Object> shorthand = new LinkedHashMap<>(table);
            shorthand.put("type", "page");
            shorthand.putIfAbsent("title", appName);
            page = checker.node(shorthand, "", 0, false, true);
        } else {
            page = checker.node(table, "", 0, false, true);
            if (!"page".equals(page.type())) throw new Invalid("view returned a " + page.type() + ", not a page");
        }
        return page;
    }

    /**
     * The panels {@code hud} returned, checked; empty for nil.
     *
     * @throws Invalid naming the first widget that's wrong, and why
     */
    public static List<Node> hud(Object panels, Set<Use> uses) {
        if (panels == null) return List.of();
        if (!(panels instanceof Map<?, ?>table)) throw new Invalid("hud returned " + kindOf(panels) + ", not panels");
        Checker checker = new Checker(true, uses);
        List<Node> out = new ArrayList<>();
        for (Object panel : sequence(table, "hud", "panel")) {
            Node node = checker.node(panel, "panel " + (out.size() + 1), 0, false, true);
            if (!"hud".equals(node.type()))
                throw new Invalid("panel " + (out.size() + 1) + " is a " + node.type() + ", not a ui.hud");
            out.add(node);
        }
        return out;
    }

    /**
     * {@code node} as plain data, a table as an app hands it over: what the wire carries to the client, where
     * {@link #page} and {@link #hud} check it again into the same tree.
     */
    public static Map<Object, Object> plain(Node node) {
        Map<Object, Object> out = new LinkedHashMap<>();
        out.put("type", node.type());
        for (Map.Entry<String, Object> field : node.fields()
            .entrySet()) out.put(field.getKey(), plainValue(field.getValue()));
        long i = 0;
        for (Node child : node.children()) out.put(++i, plain(child));
        return out;
    }

    /** Panels as plain data, as {@code hud} returns them. */
    public static Map<Object, Object> plain(List<Node> panels) {
        Map<Object, Object> out = new LinkedHashMap<>();
        long i = 0;
        for (Node panel : panels) out.put(++i, plain(panel));
        return out;
    }

    private static Object plainValue(Object v) {
        if (v instanceof Node node) return plain(node);
        if (v instanceof List<?>list) {
            Map<Object, Object> out = new LinkedHashMap<>();
            long i = 0;
            for (Object item : list) out.put(++i, plainValue(item));
            return out;
        }
        if (v instanceof Map<?, ?>table) {
            Map<Object, Object> out = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : table.entrySet()) out.put(e.getKey(), plainValue(e.getValue()));
            return out;
        }
        return v;
    }

    /**
     * Checks one field of a widget of kind {@code kind} as the tree's check does, for a builder that refuses a bad
     * value where it's set, at the app's own line. Text past the limit isn't a mistake: the tree's check cuts it.
     *
     * @throws Invalid for a kind or a field that doesn't exist, or a value the field doesn't take
     */
    public static void field(String kind, String field, Object value) {
        Kind k = KINDS.get(kind);
        if (k == null) throw new Invalid("there's no widget ui." + kind);
        Field f = k.fields()
            .get(field);
        if (f == null) throw new Invalid("ui." + kind + " has no field '" + field + "'");
        if (f.type() == Type.WIDGETS)
            throw new Invalid("ui." + kind + "." + field + " holds widgets, checked with them");
        new Checker(false, EnumSet.allOf(Use.class)).value(f, value, "ui." + kind + "." + field, 0, false);
    }

    private static final class Checker {

        final boolean hud;
        final Set<Use> uses;
        final Set<String> keys = new HashSet<>();
        int count;

        Checker(boolean hud, Set<Use> uses) {
            this.hud = hud;
            this.uses = uses;
        }

        /**
         * {@code at} is its address, and names it in errors; {@code nesting} counts the layouts it's in, {@code inList}
         * a list, and {@code top} is whether it's what view or hud returned.
         */
        Node node(Object o, String at, int nesting, boolean inList, boolean top) {
            if (!(o instanceof Map<?, ?>table)) throw new Invalid(name(at) + " is " + kindOf(o) + ", not a widget");
            if (++count > MAX_WIDGETS) throw new Invalid("more than " + MAX_WIDGETS + " widgets");
            Object typeName = table.get("type");
            if (!(typeName instanceof String type)) throw new Invalid(name(at) + " has no type");
            Kind kind = KINDS.get(type);
            String where = name(at) + " (ui." + type + ")";
            if (kind == null) throw new Invalid(name(at) + ": there's no widget ui." + type);
            if (hud ? !kind.hud() : !kind.screen())
                throw new Invalid(where + (hud ? ": it can't be on the HUD" : ": it goes only on the HUD"));
            if (("page".equals(type) || "hud".equals(type)) && !top)
                throw new Invalid(where + ": it can't be inside another widget");
            if ("video".equals(type) && !uses.contains(Use.CALLS))
                throw new Invalid(where + ": it needs the calls use");
            boolean layout = Set.of("row", "column", "grid", "section")
                .contains(type);
            int depth = nesting + (layout ? 1 : 0);
            if (depth > MAX_NESTING) throw new Invalid(where + ": layouts nest only " + MAX_NESTING + " deep");
            if ("list".equals(type) && inList) throw new Invalid(where + ": a list can't be inside another list");
            Map<String, Object> fields = new LinkedHashMap<>();
            List<Node> children = new ArrayList<>();
            int sequence = 0;
            for (Object k : table.keySet()) if (isIndex(k)) sequence++;
            for (Map.Entry<?, ?> e : table.entrySet()) {
                Object k = e.getKey();
                if ("type".equals(k) || isIndex(k)) continue;
                if (!(k instanceof String name)) throw new Invalid(where + ": a field named " + kindOf(k));
                Field field = kind.fields()
                    .get(name);
                if (field == null) throw new Invalid(where + ": ui." + type + " has no field '" + name + "'");
                fields.put(name, value(field, e.getValue(), where + "." + name, depth, inList));
            }
            for (Map.Entry<String, Field> f : kind.fields()
                .entrySet()) {
                if (f.getValue()
                    .required() && !fields.containsKey(f.getKey()))
                    throw new Invalid(where + ": ui." + type + " needs '" + f.getKey() + "'");
            }
            if (sequence > 0 && !kind.children()) throw new Invalid(where + ": ui." + type + " holds no widgets");
            boolean list = inList || "list".equals(type);
            int i = 0;
            for (Object child : sequence(table, where, "widget"))
                children.add(node(child, child(at, ++i), depth, list, false));
            Node node = new Node(type, Collections.unmodifiableMap(fields), Collections.unmodifiableList(children));
            Object key = fields.get("key");
            if (key != null && !keys.add((String) key)) throw new Invalid(where + ": key '" + key + "' is used twice");
            if (list && !"list".equals(type) && node.interactive() && key == null)
                throw new Invalid(where + ": a widget you can click in a list needs a key");
            return node;
        }

        Object value(Field field, Object v, String at, int depth, boolean inList) {
            return switch (field.type()) {
                case TEXT -> clip(text(v, at), MAX_TEXT);
                case SHORT -> clip(text(v, at), MAX_SHORT);
                case KEY -> {
                    String key = text(v, at);
                    if (key.isEmpty() || key.length() > MAX_ID) throw new Invalid(at + ": a key is 1 to 32 characters");
                    yield key;
                }
                case MESSAGE -> message(v, at);
                case BOOL -> {
                    if (!(v instanceof Boolean b)) throw new Invalid(at + " is " + kindOf(v) + ", not a boolean");
                    yield b;
                }
                case FRACTION -> {
                    double d = number(v, at);
                    if (d < -SLACK || d > 1 + SLACK) throw new Invalid(at + " is " + d + ", not 0 to 1");
                    yield Math.max(0, Math.min(1, d));
                }
                case NUMBER -> number(v, at);
                case COUNT -> {
                    long n = whole(v, at);
                    if (n < 0 || n > 1_000_000) throw new Invalid(at + " is " + n + ", not a count");
                    yield n;
                }
                case LEVEL -> {
                    long n = whole(v, at);
                    if (n < 0 || n > 4) throw new Invalid(at + " is " + n + ", not a level from 0 to 4");
                    yield n;
                }
                case CHOICE -> {
                    String s = text(v, at);
                    if (!field.values()
                        .contains(s)) throw new Invalid(at + " is '" + s + "', not one of " + field.values());
                    yield s;
                }
                case ITEM -> matching(ITEM, v, at, "an item, as modid:name or modid:name:meta");
                case PLAYER -> matching(PLAYER, v, at, "a player's name");
                case APP -> matching(APP, v, at, "an app's id");
                case OPTIONS -> options(v, at);
                case MENU -> menu(v, at);
                case BADGE -> {
                    Map<?, ?> t = table(v, at);
                    Map<String, Object> badge = new LinkedHashMap<>();
                    for (Map.Entry<?, ?> e : t.entrySet()) {
                        if ("text".equals(e.getKey()))
                            badge.put("text", clip(text(e.getValue(), at + ".text"), MAX_SHORT));
                        else if ("tone".equals(e.getKey()))
                            badge.put("tone", choice(TONES, e.getValue(), at + ".tone"));
                        else throw new Invalid(at + ": a badge has no field " + e.getKey());
                    }
                    if (!badge.containsKey("text")) throw new Invalid(at + ": a badge needs a text");
                    yield Collections.unmodifiableMap(badge);
                }
                case ACTION -> {
                    Map<?, ?> t = table(v, at);
                    Map<String, Object> action = new LinkedHashMap<>();
                    for (Map.Entry<?, ?> e : t.entrySet()) {
                        if ("glyph".equals(e.getKey()))
                            action.put("glyph", choice(GLYPHS, e.getValue(), at + ".glyph"));
                        else if ("on".equals(e.getKey())) action.put("on", message(e.getValue(), at + ".on"));
                        else throw new Invalid(at + ": an action has no field " + e.getKey());
                    }
                    if (!action.containsKey("glyph") || !action.containsKey("on"))
                        throw new Invalid(at + ": an action needs a glyph and an on");
                    yield Collections.unmodifiableMap(action);
                }
                case KEYS -> {
                    List<Object> items = sequence(table(v, at), at, "key");
                    if (items.size() > MAX_KEYS) throw new Invalid(at + ": at most " + MAX_KEYS + " keys");
                    List<String> out = new ArrayList<>();
                    for (Object item : items) out.add(clip(text(item, at), MAX_SHORT));
                    yield Collections.unmodifiableList(out);
                }
                case ROWS -> {
                    List<Object> rows = sequence(table(v, at), at, "row");
                    if (rows.isEmpty() || rows.size() > MAX_PIXELS)
                        throw new Invalid(at + ": 1 to " + MAX_PIXELS + " rows of pixels");
                    List<String> out = new ArrayList<>();
                    for (Object row : rows) {
                        String r = text(row, at);
                        if (r.length() > MAX_PIXELS || !PIXELS.matcher(r)
                            .matches())
                            throw new Invalid(
                                at + ": a row is up to " + MAX_PIXELS + " of 0-9, a-f, . and #, not '" + r + "'");
                        if (!out.isEmpty() && r.length() != out.get(0)
                            .length()) throw new Invalid(at + ": every row is as long as the first");
                        out.add(r);
                    }
                    yield Collections.unmodifiableList(out);
                }
                case VALUES -> {
                    List<Object> items = sequence(table(v, at), at, "value");
                    if (items.size() > MAX_VALUES) throw new Invalid(at + ": at most " + MAX_VALUES + " values");
                    List<Double> out = new ArrayList<>();
                    for (Object item : items) out.add(number(item, at));
                    yield Collections.unmodifiableList(out);
                }
                case WIDGETS -> {
                    List<Node> out = new ArrayList<>();
                    int i = 0;
                    for (Object child : sequence(table(v, at), at, "widget"))
                        out.add(node(child, child("foot", ++i), depth, inList, false));
                    yield Collections.unmodifiableList(out);
                }
            };
        }

        private List<Map<String, Object>> options(Object v, String at) {
            List<Object> items = sequence(table(v, at), at, "option");
            if (items.isEmpty() || items.size() > MAX_OPTIONS)
                throw new Invalid(at + ": 1 to " + MAX_OPTIONS + " options");
            List<Map<String, Object>> out = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (Object item : items) {
                Map<?, ?> t = table(item, at);
                Object key = t.get("key");
                Object text = t.get("text");
                if (t.size() != 2 || key == null || text == null)
                    throw new Invalid(at + ": an option is {key = ..., text = ...}");
                String k = clip(text(key, at + ".key"), MAX_SHORT);
                if (!seen.add(k)) throw new Invalid(at + ": option '" + k + "' is there twice");
                out.add(Map.of("key", k, "text", clip(text(text, at + ".text"), MAX_TEXT)));
            }
            return Collections.unmodifiableList(out);
        }

        private List<Map<String, Object>> menu(Object v, String at) {
            List<Object> items = sequence(table(v, at), at, "item");
            if (items.isEmpty() || items.size() > MAX_MENU) throw new Invalid(at + ": 1 to " + MAX_MENU + " items");
            List<Map<String, Object>> out = new ArrayList<>();
            for (Object item : items) {
                Map<?, ?> t = table(item, at);
                Map<String, Object> entry = new LinkedHashMap<>();
                for (Map.Entry<?, ?> e : t.entrySet()) {
                    if ("text".equals(e.getKey())) entry.put("text", clip(text(e.getValue(), at + ".text"), MAX_TEXT));
                    else if ("on".equals(e.getKey())) entry.put("on", message(e.getValue(), at + ".on"));
                    else if ("tone".equals(e.getKey())) entry.put("tone", choice(TONES, e.getValue(), at + ".tone"));
                    else throw new Invalid(at + ": a menu item has no field " + e.getKey());
                }
                if (!entry.containsKey("text") || !entry.containsKey("on"))
                    throw new Invalid(at + ": a menu item needs a text and an on");
                out.add(Collections.unmodifiableMap(entry));
            }
            return Collections.unmodifiableList(out);
        }
    }

    /**
     * A widget's message: a name, or a table with a {@code type} and plain data, copied as given.
     *
     * @throws Invalid for a malformed name, a system namespace, or data that isn't plain
     */
    public static Map<Object, Object> message(Object v, String at) {
        Map<Object, Object> out = new LinkedHashMap<>();
        Object name;
        if (v instanceof Map<?, ?>t) {
            name = t.get("type");
            for (Map.Entry<?, ?> e : t.entrySet()) out.put(e.getKey(), e.getValue());
        } else {
            name = v;
        }
        if (!(name instanceof String type)) throw new Invalid(at + " is " + kindOf(v) + ", not a message");
        String bad = badMessage(type);
        if (bad != null) throw new Invalid(at + ": " + bad);
        out.put("type", type);
        try {
            Values.encode(out);
        } catch (Values.Malformed e) {
            throw new Invalid(at + ": " + e.getMessage());
        }
        return Collections.unmodifiableMap(out);
    }

    /** Null when an app may send itself a message named {@code type}, else why not. */
    public static String badMessage(String type) {
        if (type.length() > MAX_MESSAGE || !MESSAGE.matcher(type)
            .matches()) return "'" + type + "' isn't a message name: dotted words, like notes.add";
        String namespace = type.substring(0, type.indexOf('.'));
        if (RESERVED.contains(namespace)) return "'" + type + "' is in the system's " + namespace + " namespace";
        return null;
    }

    // endregion

    // region Reading plain data

    /** The address of {@code parent}'s {@code i}th child: the page's children are 1, 2, 3...; theirs 1.1, 1.2... */
    private static String child(String parent, int i) {
        return parent.isEmpty() ? Integer.toString(i) : parent + "." + i;
    }

    /** How errors name a widget at {@code at}: the page is "the page". */
    private static String name(String at) {
        return at.isEmpty() ? "the page" : at;
    }

    private static boolean isIndex(Object k) {
        return k instanceof Long || k instanceof Double d && d == Math.rint(d);
    }

    /** A table's widgets 1, 2, 3...: none missing, and nothing but them under number keys. */
    private static List<Object> sequence(Map<?, ?> t, String at, String what) {
        List<Object> out = new ArrayList<>();
        for (long i = 1;; i++) {
            Object v = t.get(i);
            if (v == null) break;
            out.add(v);
        }
        for (Object k : t.keySet()) {
            if (isIndex(k) && (((Number) k).longValue() < 1 || ((Number) k).longValue() > out.size()))
                throw new Invalid(at + ": a gap before " + what + " " + ((Number) k).longValue());
        }
        return out;
    }

    private static Map<?, ?> table(Object v, String at) {
        if (!(v instanceof Map<?, ?>t)) throw new Invalid(at + " is " + kindOf(v) + ", not a table");
        return t;
    }

    private static String text(Object v, String at) {
        return switch (v) {
            case String s -> s;
            case Values.Bytes b -> b.toString();
            case Long l -> Long.toString(l);
            case Double d when d == Math.rint(d) && Math.abs(d) < 1e15 -> Long.toString((long) (double) d);
            case Double d -> Double.toString(d);
            default -> throw new Invalid(at + " is " + kindOf(v) + ", not text");
        };
    }

    private static String choice(List<String> values, Object v, String at) {
        String s = text(v, at);
        if (!values.contains(s)) throw new Invalid(at + " is '" + s + "', not one of " + values);
        return s;
    }

    private static String matching(Pattern pattern, Object v, String at, String what) {
        String s = text(v, at);
        if (!pattern.matcher(s)
            .matches()) throw new Invalid(at + " is '" + s + "', not " + what);
        return s;
    }

    private static double number(Object v, String at) {
        if (!(v instanceof Number n)) throw new Invalid(at + " is " + kindOf(v) + ", not a number");
        double d = n.doubleValue();
        if (!Double.isFinite(d)) throw new Invalid(at + " is " + d + ", not a number");
        return d;
    }

    private static long whole(Object v, String at) {
        double d = number(v, at);
        if (d != Math.rint(d)) throw new Invalid(at + " is " + d + ", not a whole number");
        return (long) d;
    }

    private static String kindOf(Object v) {
        return switch (v) {
            case null -> "nil";
            case Boolean b -> "a boolean";
            case Number n -> "a number";
            case String s -> "text";
            case Values.Bytes b -> "text";
            case Map<?, ?> m -> "a table";
            default -> "a " + v.getClass()
                .getSimpleName();
        };
    }

    // endregion

    // region Text

    /**
     * {@code s} cut to {@code max} characters with an ellipsis when it's longer, and nothing the font would misread.
     */
    public static String clip(String s, int max) {
        String clean = cap(s, Integer.MAX_VALUE);
        return clean.length() <= max ? clean : clean.substring(0, max - 1) + ELLIPSIS;
    }

    /** {@code s} cut to {@code max} characters, without control characters: the font draws section signs as colours. */
    public static String cap(String s, int max) {
        StringBuilder out = new StringBuilder(Math.min(s.length(), max));
        for (int i = 0; i < s.length() && out.length() < max; i++) {
            char c = s.charAt(i);
            if (c >= ' ' && c != '§') out.append(c);
        }
        return out.toString();
    }

    // endregion

    // region The schema BeCom OS checks against

    /** The system's messages as plain data, for BeCom OS's handler checks: {@code {[namespace] = {names...}}}. */
    public static Map<Object, Object> system() {
        Map<Object, Object> out = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> namespace : SYSTEM.entrySet()) {
            Map<Object, Object> names = new LinkedHashMap<>();
            for (String name : namespace.getValue()) names.put((long) names.size() + 1, name);
            out.put(namespace.getKey(), names);
        }
        return out;
    }

    /**
     * Every widget's rules as plain data, for BeCom OS's {@code ui} constructors to check an app's widgets as it makes
     * them: {@code {[kind] = {fields = {[name] = type or {values...}}, required = {names...}, children = bool,
     * screen = bool, hud = bool}}}.
     */
    public static Map<Object, Object> schema() {
        Map<Object, Object> out = new LinkedHashMap<>();
        for (Kind kind : KINDS.values()) {
            Map<Object, Object> fields = new LinkedHashMap<>();
            Map<Object, Object> required = new LinkedHashMap<>();
            long r = 0;
            for (Map.Entry<String, Field> f : kind.fields()
                .entrySet()) {
                Field field = f.getValue();
                if (field.type() == Type.CHOICE) {
                    Map<Object, Object> values = new LinkedHashMap<>();
                    long i = 0;
                    for (String value : field.values()) values.put(++i, value);
                    fields.put(f.getKey(), values);
                } else {
                    fields.put(
                        f.getKey(),
                        field.type()
                            .word());
                }
                if (field.required()) required.put(++r, f.getKey());
            }
            Map<Object, Object> rules = new LinkedHashMap<>();
            rules.put("fields", fields);
            rules.put("required", required);
            rules.put("children", kind.children());
            rules.put("screen", kind.screen());
            rules.put("hud", kind.hud());
            out.put(kind.name(), rules);
        }
        return out;
    }

    // endregion
}
