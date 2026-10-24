package com.enn3developer.becom.api;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.enn3developer.becom.logic.app.AppTree;

/**
 * BeCom's widgets (docs/app-api.md §8), as builders that make the very tree a Lua app's {@code ui} constructors make.
 * A widget takes the message type it sends, so sending the wrong one doesn't compile:
 *
 * <pre>
 * Ui.page(
 *     "Notes",
 *     Ui.input()
 *         .value(state.get(NOTE))
 *         .hint("Write a note")
 *         .on(EDIT), // EDIT: Msg&lt;String&gt;
 *     Ui.value("Counter", state.get(COUNT)),
 *     Ui.row(
 *         Ui.button("Add one")
 *             .on(ADD)
 *             .style(Style.GO), // ADD: Msg&lt;Void&gt;
 *         Ui.button("Clear")
 *             .on(ASK_CLEAR)
 *             .style(Style.DANGER)));
 * </pre>
 *
 * A value a field doesn't take throws {@code IllegalArgumentException} where it's set; a required field left out, as a
 * button's {@code on}, crashes the app when it first draws, as an unhandled message does. {@code AppTree} decides
 * both, for Lua apps too.
 */
public final class Ui {

    private Ui() {}

    // region The widgets' parts

    /** Anything in a tree: its kind, its fields as plain data, and its children in order. */
    abstract static class Node<W extends Node<W>> {

        private final String type;
        private final Map<String, Object> fields = new LinkedHashMap<>();
        private final List<Widget<?>> children = new ArrayList<>();

        Node(String type) {
            this.type = type;
        }

        @SuppressWarnings("unchecked")
        final W self() {
            return (W) this;
        }

        /** Sets a field to a plain value, checked as the tree's check will. */
        final W set(String field, Object plain) {
            AppTree.field(type, field, plain);
            fields.put(field, plain);
            return self();
        }

        final W adding(Widget<?>[] widgets) {
            for (Widget<?> w : widgets) children.add(widget(w));
            return self();
        }

        final W adding(List<? extends Widget<?>> widgets) {
            for (Widget<?> w : widgets) children.add(widget(w));
            return self();
        }

        /** Names it across redraws (docs/app-api.md §10.1): required on what's clickable in a list. */
        public final W key(String key) {
            return set("key", key);
        }

        /** It as plain data: the table a Lua app's constructor would make. */
        public final Value toValue() {
            return Value.of(plain());
        }

        Map<Object, Object> plain() {
            Map<Object, Object> t = new LinkedHashMap<>();
            t.put("type", type);
            t.putAll(fields);
            long i = 0;
            for (Widget<?> child : children) t.put(++i, child.plain());
            return t;
        }

        // A message field: the app's own message, carrying nothing, by its name, as a Lua app writes it.
        final W message(String field, Msg<Void> msg) {
            own(field, msg);
            return set(field, msg.type());
        }

        final <T> W message(String field, Msg<T> msg, T data) {
            own(field, msg);
            return set(
                field,
                msg.message(data)
                    .plain());
        }

        // A value widget's: the click adds what the holder chose as the message's value.
        final W chosen(String field, Msg<?> msg) {
            own(field, msg);
            return set(field, msg.type());
        }

        final W keyed(String field, Msg<?> msg, String key) {
            own(field, msg);
            return set(
                field,
                msg.keyed(key)
                    .plain());
        }

        private void own(String field, Msg<?> msg) {
            if (msg == null) throw new IllegalArgumentException("ui." + type + "." + field + " needs a message");
            msg.requireOwn("ui." + type + "." + field);
        }

        private static Widget<?> widget(Widget<?> w) {
            if (w == null) throw new IllegalArgumentException("null isn't a widget");
            return w;
        }
    }

    /** A widget: what goes in a page, a layout or a HUD panel. */
    public abstract static class Widget<W extends Widget<W>> extends Node<W> {

        Widget(String type) {
            super(type);
        }
    }

    /** A widget that takes clicks: it can be switched off. */
    public abstract static class Interactive<W extends Interactive<W>> extends Widget<W> {

        Interactive(String type) {
            super(type);
        }

        /** {@code false} dims it and makes it still. */
        public final W enabled(boolean enabled) {
            return set("enabled", enabled);
        }
    }

    /** A widget that holds widgets, in order. */
    public abstract static class Container<W extends Container<W>> extends Widget<W> {

        Container(String type) {
            super(type);
        }

        public final W add(Widget<?>... widgets) {
            return adding(widgets);
        }

        public final W add(List<? extends Widget<?>> widgets) {
            return adding(widgets);
        }
    }

    static Object word(Enum<?> e) {
        if (e == null) throw new IllegalArgumentException("null isn't one of the choices");
        return e.name()
            .toLowerCase(Locale.ROOT);
    }

    // endregion

    // region The page

    /** A page titled {@code title}, its body {@code body}, a column (docs/app-api.md §8.1). */
    public static Page page(String title, Widget<?>... body) {
        return new Page(title).add(body);
    }

    /** A page titled with the app's name. */
    public static Page page(Widget<?>... body) {
        return new Page(null).add(body);
    }

    // endregion

    // region Layout

    public static final class Row extends Container<Row> {

        Row() {
            super("row");
        }

        public Row gap(int gap) {
            return set("gap", (long) gap);
        }
    }

    public static final class Column extends Container<Column> {

        Column() {
            super("column");
        }
    }

    public static final class Grid extends Container<Grid> {

        Grid() {
            super("grid");
        }

        public Grid columns(int columns) {
            return set("columns", (long) columns);
        }
    }

    public static final class Section extends Container<Section> {

        Section(String text) {
            super("section");
            set("text", text);
        }
    }

    public static final class ListWidget extends Container<ListWidget> {

        ListWidget() {
            super("list");
        }

        /** How many rows show at once. */
        public ListWidget rows(int rows) {
            return set("rows", (long) rows);
        }

        /** Turns pages, with a "1 / 3" count at its foot, instead of scrolling. */
        public ListWidget paged(boolean paged) {
            return set("paged", paged);
        }
    }

    public static final class Divider extends Widget<Divider> {

        Divider() {
            super("divider");
        }
    }

    public static final class Space extends Widget<Space> {

        Space() {
            super("space");
        }

        public Space size(int size) {
            return set("size", (long) size);
        }
    }

    /** Children side by side, sharing the width. */
    public static Row row(Widget<?>... children) {
        return new Row().add(children);
    }

    /** Children stacked, for columns inside a row. */
    public static Column column(Widget<?>... children) {
        return new Column().add(children);
    }

    /** Children in a grid, row by row. */
    public static Grid grid(Widget<?>... children) {
        return new Grid().add(children);
    }

    /** The boards' small-capitals heading, and the rows under it. */
    public static Section section(String text, Widget<?>... children) {
        return new Section(text).add(children);
    }

    /** Rows that scroll, or turn pages. */
    public static ListWidget list(Widget<?>... rows) {
        return new ListWidget().add(rows);
    }

    public static ListWidget list(List<? extends Widget<?>> rows) {
        return new ListWidget().add(rows);
    }

    public static Divider divider() {
        return new Divider();
    }

    public static Space space() {
        return new Space();
    }

    // endregion

    // region Display

    public static final class Heading extends Widget<Heading> {

        Heading(String text) {
            super("heading");
            set("text", text);
        }
    }

    public enum Align {
        LEFT,
        CENTER,
        RIGHT
    }

    public static final class Text extends Widget<Text> {

        Text(String text) {
            super("text");
            set("text", text);
        }

        public Text tone(Tone tone) {
            return set("tone", word(tone));
        }

        public Text small(boolean small) {
            return set("small", small);
        }

        public Text align(Align align) {
            return set("align", word(align));
        }
    }

    public static final class Big extends Widget<Big> {

        Big(String text) {
            super("big");
            set("text", text);
        }

        /** Small text on its baseline: "of 744k EU". */
        public Big sub(String sub) {
            return set("sub", sub);
        }

        public Big tone(Tone tone) {
            return set("tone", word(tone));
        }
    }

    public static final class ValueRow extends Widget<ValueRow> {

        ValueRow(String text, Object value) {
            super("value");
            set("text", text);
            set("value", value);
        }

        public ValueRow tone(Tone tone) {
            return set("tone", word(tone));
        }
    }

    public static final class Badge extends Widget<Badge> {

        Badge() {
            super("badge");
        }

        public Badge text(String text) {
            return set("text", text);
        }

        public Badge tone(Tone tone) {
            return set("tone", word(tone));
        }

        public Badge glyph(Glyph glyph) {
            return set("glyph", word(glyph));
        }
    }

    public static final class Progress extends Widget<Progress> {

        Progress(double value) {
            super("progress");
            set("value", value);
        }

        public Progress text(String text) {
            return set("text", text);
        }

        public Progress tone(Tone tone) {
            return set("tone", word(tone));
        }
    }

    public static final class Share extends Widget<Share> {

        Share(String text, double value) {
            super("share");
            set("text", text);
            set("value", value);
        }

        /** The icon before the name: pixel rows, as {@link Ui#image}'s. */
        public Share image(String... rows) {
            return set("image", rows(rows));
        }

        /** The value on the right. */
        public Share label(String label) {
            return set("label", label);
        }

        public Share tone(Tone tone) {
            return set("tone", word(tone));
        }
    }

    public static final class Meter extends Widget<Meter> {

        Meter(double value) {
            super("meter");
            set("value", value);
        }

        public Meter text(String text) {
            return set("text", text);
        }

        public Meter tone(Tone tone) {
            return set("tone", word(tone));
        }
    }

    public static final class Bars extends Widget<Bars> {

        Bars(int level) {
            super("bars");
            set("level", (long) level);
        }

        public Bars big(boolean big) {
            return set("big", big);
        }

        /** The level's name over the bars, on the HUD. */
        public Bars word(boolean word) {
            return set("word", word);
        }
    }

    public enum ChartKind {
        LINE,
        BAR
    }

    public static final class Chart extends Widget<Chart> {

        Chart(List<? extends Number> values) {
            super("chart");
            List<Object> plain = new ArrayList<>();
            for (Number n : values) plain.add(n.doubleValue());
            set(
                "values",
                Value.of(plain)
                    .plain());
        }

        public Chart kind(ChartKind kind) {
            return set("kind", word(kind));
        }

        public Chart min(double min) {
            return set("min", min);
        }

        public Chart max(double max) {
            return set("max", max);
        }

        public Chart tone(Tone tone) {
            return set("tone", word(tone));
        }
    }

    public static final class Item extends Widget<Item> {

        Item(String item) {
            super("item");
            set("item", item);
        }

        public Item text(String text) {
            return set("text", text);
        }

        /** The count on the right. */
        public Item value(String value) {
            return set("value", value);
        }

        public Item value(long value) {
            return set("value", value);
        }
    }

    public static final class Face extends Widget<Face> {

        Face(String player) {
            super("face");
            set("player", player);
        }

        public Face text(String text) {
            return set("text", text);
        }
    }

    public static final class Image extends Widget<Image> {

        Image(String[] rows) {
            super("image");
            set("rows", rows(rows));
        }

        public Image scale(int scale) {
            return set("scale", (long) scale);
        }

        /** The colour of its {@code #} cells. */
        public Image tone(Tone tone) {
            return set("tone", word(tone));
        }
    }

    public enum IconSize {
        SMALL,
        MEDIUM,
        LARGE
    }

    public static final class AppIcon extends Widget<AppIcon> {

        AppIcon(String app) {
            super("appicon");
            set("app", app);
        }

        public AppIcon size(IconSize size) {
            return set("size", word(size));
        }
    }

    public enum TimeStyle {
        /** "now", "5 min ago". */
        AGO,
        /** A clock time. */
        CLOCK
    }

    public static final class Time extends Widget<Time> {

        Time(long at) {
            super("time");
            set("at", at);
        }

        public Time style(TimeStyle style) {
            return set("style", word(style));
        }
    }

    public static final class Duration extends Widget<Duration> {

        Duration(long minutes) {
            super("duration");
            set("minutes", minutes);
        }
    }

    public static final class Display extends Widget<Display> {

        Display(String text) {
            super("display");
            set("text", text);
        }

        public Display cursor(boolean cursor) {
            return set("cursor", cursor);
        }
    }

    public static final class Video extends Widget<Video> {

        Video() {
            super("video");
        }
    }

    public static Heading heading(String text) {
        return new Heading(text);
    }

    /** Wrapped text. */
    public static Text text(String text) {
        return new Text(text);
    }

    /** Big text, with small text on its baseline. */
    public static Big big(String text) {
        return new Big(text);
    }

    /** The boards' row with a grey value on the right: "14 times". */
    public static ValueRow value(String text, String value) {
        return new ValueRow(text, value);
    }

    public static ValueRow value(String text, long value) {
        return new ValueRow(text, value);
    }

    public static ValueRow value(String text, double value) {
        return new ValueRow(text, value);
    }

    /** A small coloured chip. */
    public static Badge badge(String text) {
        return new Badge().text(text);
    }

    public static Badge badge() {
        return new Badge();
    }

    /** A bar, {@code value} 0 to 1 full. */
    public static Progress progress(double value) {
        return new Progress(value);
    }

    /** A bar row: icon, name, bar, value on the right. */
    public static Share share(String text, double value) {
        return new Share(text, value);
    }

    /** A vertical gauge, {@code value} 0 to 1 full. */
    public static Meter meter(double value) {
        return new Meter(value);
    }

    /** Signal bars, {@code level} 0 to 4, in the level's colour. */
    public static Bars bars(int level) {
        return new Bars(level);
    }

    /** A sparkline, or bars. */
    public static Chart chart(double... values) {
        List<Double> list = new ArrayList<>(values.length);
        for (double v : values) list.add(v);
        return new Chart(list);
    }

    public static Chart chart(List<? extends Number> values) {
        return new Chart(values);
    }

    /** An item's icon, name and count: {@code "modid:name"} or {@code "modid:name:meta"}. */
    public static Item item(String item) {
        return new Item(item);
    }

    /** A player's head. */
    public static Face face(String player) {
        return new Face(player);
    }

    /** Pixel art, up to 32 by 32: a palette digit a pixel, {@code .} for none, {@code #} for its tone. */
    public static Image image(String... rows) {
        return new Image(rows);
    }

    /** An app's icon on its accent square. */
    public static AppIcon appicon(String app) {
        return new AppIcon(app);
    }

    /** A moment, {@code at} in milliseconds since the epoch, kept current on the client. */
    public static Time time(long at) {
        return new Time(at);
    }

    /** "2 h 35 min". */
    public static Duration duration(long minutes) {
        return new Duration(minutes);
    }

    /** The dialer's typed number: big digits and a cursor. */
    public static Display display(String text) {
        return new Display(text);
    }

    /** The call's video tiles; it needs {@code calls}. */
    public static Video video() {
        return new Video();
    }

    private static Object rows(String[] rows) {
        return Value.of(List.of(rows))
            .plain();
    }

    // endregion

    // region Interactive

    public static final class Button extends Interactive<Button> {

        Button() {
            super("button");
        }

        public Button text(String text) {
            return set("text", text);
        }

        public Button on(Msg<Void> msg) {
            return message("on", msg);
        }

        /** Sends {@code msg} carrying {@code data}, as a list's row binds its own. */
        public <T> Button on(Msg<T> msg, T data) {
            return message("on", msg, data);
        }

        public Button style(Style style) {
            return set("style", word(style));
        }

        public Button glyph(Glyph glyph) {
            return set("glyph", word(glyph));
        }

        /** Fills it as a bar, 0 to 1: a download. */
        public Button progress(double progress) {
            return set("progress", progress);
        }
    }

    public static final class Link extends Interactive<Link> {

        Link(String text) {
            super("link");
            set("text", text);
        }

        public Link on(Msg<Void> msg) {
            return message("on", msg);
        }

        public <T> Link on(Msg<T> msg, T data) {
            return message("on", msg, data);
        }
    }

    /** An entry's right-click menu item. */
    public static final class MenuItem {

        private final Map<String, Object> fields = new LinkedHashMap<>();

        MenuItem(String text, Object on) {
            fields.put("text", text);
            fields.put("on", on);
        }

        public MenuItem tone(Tone tone) {
            fields.put("tone", word(tone));
            return this;
        }
    }

    /**
     * The boards' row (docs/app-api.md §8.4): a lead, the text with {@code inline} after it and {@code sub} under it,
     * a trail, a tap and a menu. Every part but the text is optional.
     */
    public static final class Entry extends Widget<Entry> {

        Entry(String text) {
            super("entry");
            set("text", text);
        }

        // The lead: one of these.

        public Entry player(String player) {
            return set("player", player);
        }

        /** A short label, as the TEL chip. */
        public Entry chip(String chip) {
            return set("chip", chip);
        }

        public Entry item(String item) {
            return set("item", item);
        }

        /** An app's icon. */
        public Entry app(String app) {
            return set("app", app);
        }

        public Entry glyph(Glyph glyph) {
            return set("glyph", word(glyph));
        }

        public Entry bars(int level) {
            return set("bars", (long) level);
        }

        /** Smaller grey text after the text: a contact's number. */
        public Entry inline(String inline) {
            return set("inline", inline);
        }

        /** A grey line under it, which wraps twice. */
        public Entry sub(String sub) {
            return set("sub", sub);
        }

        public Entry subTone(Tone tone) {
            return set("sub_tone", word(tone));
        }

        // The trail.

        public Entry chevron(boolean chevron) {
            return set("chevron", chevron);
        }

        /** A count before the chevron. */
        public Entry count(int count) {
            return set("count", (long) count);
        }

        public Entry badge(String text, Tone tone) {
            Map<String, Object> badge = new LinkedHashMap<>();
            badge.put("text", text);
            badge.put("tone", word(tone));
            return set(
                "badge",
                Value.of(badge)
                    .plain());
        }

        /** The round button on the right, as the call button. */
        public Entry action(Glyph glyph, Msg<Void> msg) {
            return action(glyph, own(msg).type());
        }

        public <T> Entry action(Glyph glyph, Msg<T> msg, T data) {
            return action(
                glyph,
                own(msg).message(data)
                    .plain());
        }

        private Entry action(Glyph glyph, Object on) {
            Map<String, Object> action = new LinkedHashMap<>();
            action.put("glyph", word(glyph));
            action.put("on", on);
            return set(
                "action",
                Value.of(action)
                    .plain());
        }

        // What it does.

        public Entry on(Msg<Void> msg) {
            return message("on", msg);
        }

        public <T> Entry on(Msg<T> msg, T data) {
            return message("on", msg, data);
        }

        /** Its right-click menu. */
        public Entry menu(MenuItem... items) {
            List<Object> menu = new ArrayList<>();
            for (MenuItem item : items) menu.add(item.fields);
            return set(
                "menu",
                Value.of(menu)
                    .plain());
        }

        /** The Battery and app-settings boards' taller row. */
        public Entry padded(boolean padded) {
            return set("padded", padded);
        }

        public Entry enabled(boolean enabled) {
            return set("enabled", enabled);
        }

        private static <M extends Msg<?>> M own(M msg) {
            if (msg == null) throw new IllegalArgumentException("ui.entry.action needs a message");
            msg.requireOwn("ui.entry.action");
            return msg;
        }
    }

    /** The boards' row with a pill on the right; it sends its new value. */
    public static final class Toggle extends Interactive<Toggle> {

        Toggle(String text) {
            super("toggle");
            set("text", text);
        }

        public Toggle sub(String sub) {
            return set("sub", sub);
        }

        public Toggle value(boolean value) {
            return set("value", value);
        }

        public Toggle on(Msg<Boolean> msg) {
            return chosen("on", msg);
        }

        /** Sends {@code msg} with {@code key}, so one message serves a list of toggles. */
        public Toggle on(Msg<Keyed<Boolean>> msg, String key) {
            return keyed("on", msg, key);
        }

        public Toggle padded(boolean padded) {
            return set("padded", padded);
        }
    }

    /** A square with a glyph and its name under it, lit when on: the call's controls. */
    public static final class Control extends Interactive<Control> {

        Control(Glyph glyph) {
            super("control");
            set("glyph", word(glyph));
        }

        public Control text(String text) {
            return set("text", text);
        }

        /** Lit. */
        public Control value(boolean value) {
            return set("value", value);
        }

        public Control style(Style style) {
            return set("style", word(style));
        }

        public Control on(Msg<Void> msg) {
            return message("on", msg);
        }

        public <T> Control on(Msg<T> msg, T data) {
            return message("on", msg, data);
        }

        /** The incoming screen's big Answer and Decline. */
        public Control large(boolean large) {
            return set("large", large);
        }

        /** The keys that do the same, drawn as key caps under the name: {@code "Shift", "N"}. */
        public Control keys(String... keys) {
            return set("keys", rows(keys));
        }
    }

    /** A text field; it sends its text on Enter. */
    public static final class Input extends Interactive<Input> {

        Input(String kind) {
            super("input");
            // A text field is the default, as Lua's ui.input{} leaves kind out.
            if (kind != null) set("kind", kind);
        }

        public Input value(String value) {
            return set("value", value);
        }

        public Input hint(String hint) {
            return set("hint", hint);
        }

        public Input on(Msg<String> msg) {
            return chosen("on", msg);
        }

        public Input on(Msg<Keyed<String>> msg, String key) {
            return keyed("on", msg, key);
        }
    }

    /** A field for a whole number; it sends it on Enter, and nothing for what isn't one. */
    public static final class NumberInput extends Interactive<NumberInput> {

        NumberInput() {
            super("input");
            set("kind", "number");
        }

        public NumberInput value(long value) {
            return set("value", value);
        }

        public NumberInput hint(String hint) {
            return set("hint", hint);
        }

        public NumberInput on(Msg<Long> msg) {
            return chosen("on", msg);
        }

        public NumberInput on(Msg<Keyed<Long>> msg, String key) {
            return keyed("on", msg, key);
        }
    }

    /** A number in a range: a slider, or − value +. */
    public static final class Slider extends Interactive<Slider> {

        Slider(String type, double min, double max) {
            super(type);
            set("min", min);
            set("max", max);
        }

        public Slider text(String text) {
            return set("text", text);
        }

        public Slider value(double value) {
            return set("value", value);
        }

        public Slider step(double step) {
            return set("step", step);
        }

        public Slider on(Msg<Double> msg) {
            return chosen("on", msg);
        }

        public Slider on(Msg<Keyed<Double>> msg, String key) {
            return keyed("on", msg, key);
        }
    }

    /** One of a choice's or a tab strip's options. */
    public record Option(String key, String text) {}

    /** One of a few, or a tab strip; it sends the chosen option's key. */
    public static final class Choice extends Interactive<Choice> {

        Choice(String type, Option[] options) {
            super(type);
            List<Object> plain = new ArrayList<>();
            for (Option o : options) {
                if (o == null) throw new IllegalArgumentException("null isn't an option");
                Map<String, Object> option = new LinkedHashMap<>();
                option.put("key", o.key());
                option.put("text", o.text());
                plain.add(option);
            }
            set(
                "options",
                Value.of(plain)
                    .plain());
        }

        /** The chosen option's key. */
        public Choice value(String key) {
            return set("value", key);
        }

        /** Lays the options out as a grid: the video-corner picker is a 2 by 2 choice. */
        public Choice columns(int columns) {
            return set("columns", (long) columns);
        }

        public Choice on(Msg<String> msg) {
            return chosen("on", msg);
        }

        public Choice on(Msg<Keyed<String>> msg, String key) {
            return keyed("on", msg, key);
        }
    }

    /** "1 / 3" for pages the app fetches; it sends the page asked for. */
    public static final class Pager extends Interactive<Pager> {

        Pager(long pages) {
            super("pager");
            set("pages", pages);
        }

        public Pager page(long page) {
            return set("page", page);
        }

        public Pager on(Msg<Long> msg) {
            return chosen("on", msg);
        }

        public Pager on(Msg<Keyed<Long>> msg, String key) {
            return keyed("on", msg, key);
        }
    }

    public static Button button(String text) {
        return new Button().text(text);
    }

    /** A button with no text: a glyph's. */
    public static Button button() {
        return new Button();
    }

    /** Text that lights on hover. */
    public static Link link(String text) {
        return new Link(text);
    }

    public static Entry entry(String text) {
        return new Entry(text);
    }

    public static MenuItem menuItem(String text, Msg<Void> msg) {
        return new MenuItem(text, menuMessage(msg).type());
    }

    public static <T> MenuItem menuItem(String text, Msg<T> msg, T data) {
        return new MenuItem(
            text,
            menuMessage(msg).message(data)
                .plain());
    }

    private static <M extends Msg<?>> M menuMessage(M msg) {
        if (msg == null) throw new IllegalArgumentException("a menu item needs a message");
        msg.requireOwn("a menu item");
        return msg;
    }

    public static Toggle toggle(String text) {
        return new Toggle(text);
    }

    public static Control control(Glyph glyph) {
        return new Control(glyph);
    }

    /** A text field. */
    public static Input input() {
        return new Input(null);
    }

    /** A text field drawn as the store's search box. */
    public static Input search() {
        return new Input("search");
    }

    public static NumberInput numberInput() {
        return new NumberInput();
    }

    public static Slider slider(double min, double max) {
        return new Slider("slider", min, max);
    }

    /** − value +. */
    public static Slider stepper(double min, double max) {
        return new Slider("stepper", min, max);
    }

    public static Option option(String key, String text) {
        return new Option(key, text);
    }

    public static Choice choice(Option... options) {
        return new Choice("choice", options);
    }

    /** A tab strip, underlined in the accent; the app draws the chosen tab's content under it. */
    public static Choice tabs(Option... options) {
        return new Choice("tabs", options);
    }

    public static Pager pager(long pages) {
        return new Pager(pages);
    }

    // endregion

    // region The HUD

    public enum Anchor {
        TOP_LEFT,
        TOP_RIGHT,
        BOTTOM_LEFT,
        BOTTOM_RIGHT,
        /** The phone's video corner setting, resolved on the client. */
        CORNER,
        /** Beside the hotbar, past the signal bars. */
        HOTBAR_RIGHT,
        /** Over the armour and health rows. */
        HOTBAR_ABOVE
    }

    public enum When {
        /** While the phone is anywhere on the player. */
        CARRIED,
        /** Only while it's in hand. */
        HELD
    }

    /** A HUD panel (docs/app-api.md §8.6): HUD widgets, at an anchor. */
    public static final class Panel extends Node<Panel> {

        Panel() {
            super("hud");
        }

        public Panel add(Widget<?>... widgets) {
            return adding(widgets);
        }

        public Panel anchor(Anchor anchor) {
            return set("anchor", word(anchor));
        }

        public Panel when(When when) {
            return set("when", word(when));
        }

        /** The panel's edge, in a tone. */
        public Panel border(Tone border) {
            return set("border", word(border));
        }

        /** No box at all, as the OS's hotbar bars are drawn. */
        public Panel borderless() {
            return set("border", "none");
        }
    }

    public enum Bind {
        /** BeCom's Phone key. */
        PHONE,
        SNEAK
    }

    /** A key cap showing the player's own binding, resolved on the client; only on the HUD. */
    public static final class Keycap extends Widget<Keycap> {

        Keycap(Bind bind) {
            super("keycap");
            set("bind", word(bind));
        }
    }

    public static Panel hud(Widget<?>... widgets) {
        return new Panel().add(widgets);
    }

    public static Keycap keycap(Bind bind) {
        return new Keycap(bind);
    }

    // endregion
}
