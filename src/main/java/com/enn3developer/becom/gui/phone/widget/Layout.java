package com.enn3developer.becom.gui.phone.widget;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import com.enn3developer.becom.gui.paint.Canvas;
import com.enn3developer.becom.gui.paint.Font;
import com.enn3developer.becom.logic.app.AppTree;

/**
 * A tree laid out (docs/app-api.md §8.5): every widget's box, in the order they're drawn, and the boxes that take
 * clicks, with what each one does. The layout pass is pure, so it's tested without a client; the paint pass draws
 * the boxes and changes none of them, and a click is a lookup in the targets, as hover is.
 */
public final class Layout {

    /** A widget where the layout put it, at its address, drawn inside {@code clip} when there is one. */
    public record Placed(AppTree.Node node, String at, Box box, Box clip) {}

    /** What a click does on a target. */
    public enum Kind {
        /** Sends the widget's message, or its part's. */
        SEND,
        /** Sends a toggle's other value. */
        TOGGLE,
        /** Takes the keyboard: a text field. */
        FOCUS,
        /** Sends the value under the mouse, across the box: a slider. */
        SLIDE,
        /** Opens a row's menu, on a right click. */
        MENU,
        /** Turns a list's page, on the client. */
        TURN
    }

    /** A box that takes clicks: the widget, its address, and the part of it clicked, or null for all of it. */
    public record Target(AppTree.Node node, String at, Box box, String part, Kind kind, Box clip) {

        boolean hit(float x, float y) {
            return box.contains(x, y) && (clip == null || clip.contains(x, y));
        }
    }

    /** What scrolls: the page's body or a list, how far it may go, and whether it turns pages instead. */
    public record Scroll(String name, Box box, int max, boolean paged) {}

    /** What measuring has: the look, the font text is measured in, and the time for what shows it. */
    public interface Measure {

        PhoneStyle style();

        Font font();

        /** Now, in milliseconds, for a time shown as how long ago it was. */
        long now();

        /** What only the client knows: a key cap is as wide as its key's name. */
        Client client();

        /** How big {@code node} is with at most {@code max} across. */
        Size size(AppTree.Node node, float max);
    }

    /** What placing has besides: where children and targets go, and the client's state of the view. */
    public interface Place extends Measure {

        /** Puts {@code child} at {@code box}, as the widget at {@code at}. */
        void child(AppTree.Node child, String at, Box box);

        /** A box of {@code node} that takes clicks. */
        void target(AppTree.Node node, String at, Box box, String part, Kind kind);

        /** What's placed in {@code inside} is drawn and clicked only within {@code clip}. */
        void clipped(Box clip, Runnable inside);

        /** {@code box} scrolls, the wheel taking {@code name}'s offset from 0 to {@code max}. */
        void scrolls(String name, Box box, int max, boolean paged);

        View view();
    }

    private final List<Placed> placed = new ArrayList<>();
    private final List<Target> targets = new ArrayList<>();
    private final List<Scroll> scrolls = new ArrayList<>();
    private final Map<AppTree.Node, String> addresses = new IdentityHashMap<>();
    private final Map<AppTree.Node, Map<Float, Size>> sizes = new IdentityHashMap<>();
    private final PhoneStyle style;
    private final Font font;
    private final long now;
    private final View view;
    private final Client client;
    private Box clip;

    private Layout(PhoneStyle style, Font font, long now, View view, Client client) {
        this.style = style;
        this.font = font;
        this.now = now;
        this.view = view;
        this.client = client;
    }

    /** {@code node} laid out in {@code box}: a page in the screen under the status bar, or a HUD panel. */
    public static Layout of(AppTree.Node node, Box box, PhoneStyle style, Font font, long now, View view,
        Client client) {
        Layout layout = new Layout(style, font, now, view, client);
        layout.place(node, "", box);
        return layout;
    }

    /** How big {@code node} is with at most {@code max} across, measured alone: where a HUD panel goes needs it. */
    public static Size measure(AppTree.Node node, float max, PhoneStyle style, Font font, long now, Client client) {
        return new Layout(style, font, now, new View(), client).size(node, max);
    }

    /** The widgets, parents before their children, as they're drawn. */
    public List<Placed> placed() {
        return placed;
    }

    public List<Target> targets() {
        return targets;
    }

    /** Where {@code node} is in the tree, as it was placed: its address; null for one that wasn't. */
    public String at(AppTree.Node node) {
        return addresses.get(node);
    }

    /** What scrolls as {@code name}, or null. */
    public Scroll scroll(String name) {
        for (Scroll s : scrolls) if (s.name()
            .equals(name)) return s;
        return null;
    }

    /** The innermost thing that scrolls at {@code x, y}, or null. */
    public Scroll scrollAt(float x, float y) {
        for (int i = scrolls.size() - 1; i >= 0; i--) if (scrolls.get(i)
            .box()
            .contains(x, y)) return scrolls.get(i);
        return null;
    }

    /** The topmost target at {@code x, y}, or null; for a right click, only a menu. */
    public Target at(float x, float y, boolean right) {
        for (int i = targets.size() - 1; i >= 0; i--) {
            Target t = targets.get(i);
            if (t.hit(x, y) && (t.kind() == Kind.MENU) == right) return t;
        }
        return null;
    }

    /** Draws every widget in its box. */
    public void paint(Canvas canvas, Look look) {
        Box clipping = null;
        for (Placed p : placed) {
            if (p.clip() != clipping) {
                if (clipping != null) canvas.unclip();
                clipping = p.clip();
                if (clipping != null) canvas.clip(clipping.x(), clipping.y(), clipping.w(), clipping.h());
            }
            Painters.of(
                p.node()
                    .type())
                .paint(p.node(), p.box(), canvas, look);
            // Switched off, any widget is dimmed and still: the renderer's to show, not the painter's.
            if (!p.node()
                .bool("enabled", true))
                canvas.rect(
                    p.box()
                        .x(),
                    p.box()
                        .y(),
                    p.box()
                        .w(),
                    p.box()
                        .h(),
                    look.style.dimmed);
        }
        if (clipping != null) canvas.unclip();
    }

    private Size size(AppTree.Node node, float max) {
        Map<Float, Size> byWidth = sizes.computeIfAbsent(node, k -> new HashMap<>());
        Size known = byWidth.get(max);
        if (known != null) return known;
        Size size = Painters.of(node.type())
            .measure(node, max, measure);
        byWidth.put(max, size);
        return size;
    }

    private void place(AppTree.Node node, String at, Box box) {
        placed.add(new Placed(node, at, box, clip));
        addresses.put(node, at);
        Painters.of(node.type())
            .place(node, at, box, place);
    }

    private final Measure measure = new Measure() {

        @Override
        public PhoneStyle style() {
            return style;
        }

        @Override
        public Font font() {
            return font;
        }

        @Override
        public long now() {
            return now;
        }

        @Override
        public Client client() {
            return client;
        }

        @Override
        public Size size(AppTree.Node node, float max) {
            return Layout.this.size(node, max);
        }
    };

    private final Place place = new Place() {

        @Override
        public PhoneStyle style() {
            return style;
        }

        @Override
        public Font font() {
            return font;
        }

        @Override
        public long now() {
            return now;
        }

        @Override
        public Client client() {
            return client;
        }

        @Override
        public Size size(AppTree.Node node, float max) {
            return Layout.this.size(node, max);
        }

        @Override
        public void child(AppTree.Node child, String at, Box box) {
            Layout.this.place(child, at, box);
        }

        @Override
        public void target(AppTree.Node node, String at, Box box, String part, Kind kind) {
            if (node.bool("enabled", true)) targets.add(new Target(node, at, box, part, kind, clip));
        }

        @Override
        public void clipped(Box inside, Runnable placing) {
            Box before = clip;
            clip = inside;
            placing.run();
            clip = before;
        }

        @Override
        public void scrolls(String name, Box box, int max, boolean paged) {
            scrolls.add(new Scroll(name, box, max, paged));
        }

        @Override
        public View view() {
            return view;
        }
    };

    /** The address of a widget's {@code n}th child, counted from 1. */
    static String child(String at, int n) {
        return at.isEmpty() ? String.valueOf(n) : at + "." + n;
    }
}
