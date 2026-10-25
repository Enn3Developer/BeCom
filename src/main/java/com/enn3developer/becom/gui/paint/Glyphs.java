package com.enn3developer.becom.gui.paint;

/**
 * The design boards' icons, cell by cell: each rectangle is {x, y, w, h}, and a fifth value of 1 marks a hole, painted
 * in the background's colour. Most are 8 cells square; the size says when one isn't.
 */
public final class Glyphs {

    private Glyphs() {}

    public static final int[][] PHONE = { { 1, 1, 2, 2 }, { 1, 3, 1, 2 }, { 2, 5, 1, 1 }, { 3, 6, 2, 1 },
        { 5, 5, 2, 2 } };
    public static final int[][] CONTACTS = { { 3, 1, 2, 2 }, { 2, 4, 4, 1 }, { 1, 5, 6, 2 } };
    public static final int[][] RECENT = { { 2, 1, 4, 1 }, { 1, 2, 1, 4 }, { 6, 2, 1, 4 }, { 2, 6, 4, 1 },
        { 4, 2, 1, 2 }, { 4, 4, 2, 1 } };
    public static final int[][] SIGNAL = { { 1, 5, 1, 2 }, { 3, 3, 1, 4 }, { 5, 1, 1, 6 } };
    public static final int[][] SETTINGS = { { 3, 0, 2, 8 }, { 0, 3, 8, 2 }, { 1, 1, 6, 6 }, { 3, 3, 2, 2, 1 } };
    public static final int[][] STORE = { { 1, 2, 6, 5 }, { 2, 1, 1, 1 }, { 5, 1, 1, 1 }, { 3, 0, 2, 1 },
        { 3, 4, 2, 1, 1 } };
    public static final int[][] CAMERA = { { 0, 2, 5, 4 }, { 5, 3, 3, 2 } };
    public static final int[][] REAR = { { 1, 2, 6, 5 }, { 3, 1, 2, 1 }, { 3, 3, 2, 2, 1 } };
    public static final int[][] ADD = { { 3, 0, 2, 8 }, { 0, 3, 8, 2 } };
    /** 7 cells square. */
    public static final int[][] CROSS = { { 0, 0, 2, 2 }, { 2, 2, 3, 3 }, { 5, 0, 2, 2 }, { 0, 5, 2, 2 },
        { 5, 5, 2, 2 } };
    /** 6 cells square: the hardware Back button. */
    public static final int[][] BACK = { { 1, 2, 1, 2 }, { 2, 1, 1, 4 }, { 3, 0, 1, 6 } };
    /** 6 cells square: the Settings page's padlock. */
    public static final int[][] LOCK = { { 1, 0, 4, 1 }, { 1, 0, 1, 3 }, { 4, 0, 1, 3 }, { 0, 3, 6, 3 } };
    /** 5 cells square: an app's "network" use. */
    public static final int[][] NETWORK = { { 0, 2, 5, 1 }, { 3, 1, 1, 3 } };
    /** 5 cells square: an app's "notifications" use. */
    public static final int[][] NOTIFY = { { 0, 0, 5, 3 }, { 2, 3, 1, 2 } };
    /** A store app with no icon of its own: a tank, from the store board. */
    public static final int[][] APP = { { 1, 4, 6, 3 }, { 2, 2, 4, 2 }, { 3, 1, 2, 1 } };
    /** A call that came in: an arrow into the bottom left. */
    public static final int[][] INCOMING = { { 6, 1, 1, 1 }, { 5, 2, 1, 1 }, { 4, 3, 1, 1 }, { 3, 4, 1, 1 },
        { 2, 5, 1, 1 }, { 1, 3, 1, 4 }, { 1, 6, 4, 1 } };
    /** A call that went out: an arrow out of the top right. */
    public static final int[][] OUTGOING = { { 1, 6, 1, 1 }, { 2, 5, 1, 1 }, { 3, 4, 1, 1 }, { 4, 3, 1, 1 },
        { 5, 2, 1, 1 }, { 6, 1, 1, 4 }, { 3, 1, 4, 1 } };
    /** A call nobody answered: an arrow that came down and went back up. */
    public static final int[][] MISSED = { { 1, 2, 1, 1 }, { 2, 3, 1, 1 }, { 3, 4, 1, 1 }, { 4, 3, 1, 1 },
        { 5, 2, 1, 1 }, { 4, 1, 3, 1 }, { 6, 1, 1, 3 } };
    /** A blocked number: a ring with a bar across it. */
    public static final int[][] BLOCK = { { 2, 0, 4, 1 }, { 2, 7, 4, 1 }, { 0, 2, 1, 4 }, { 7, 2, 1, 4 },
        { 1, 1, 1, 1 }, { 6, 1, 1, 1 }, { 1, 6, 1, 1 }, { 6, 6, 1, 1 }, { 2, 2, 1, 1 }, { 3, 3, 1, 1 }, { 4, 4, 1, 1 },
        { 5, 5, 1, 1 } };

    /** A glyph and how many cells square it is. */
    public record Glyph(int[][] rects, int cells) {}

    /**
     * The glyph apps name {@code name} (docs/app-api.md §8).
     *
     * @throws IllegalArgumentException for a name that's no glyph: the tree's check lets none through
     */
    public static Glyph named(String name) {
        return switch (name) {
            case "phone" -> new Glyph(PHONE, 8);
            case "contacts" -> new Glyph(CONTACTS, 8);
            case "recent" -> new Glyph(RECENT, 8);
            case "signal" -> new Glyph(SIGNAL, 8);
            case "settings" -> new Glyph(SETTINGS, 8);
            case "store" -> new Glyph(STORE, 8);
            case "app" -> new Glyph(APP, 8);
            case "add" -> new Glyph(ADD, 8);
            case "camera" -> new Glyph(CAMERA, 8);
            case "rear" -> new Glyph(REAR, 8);
            case "cross" -> new Glyph(CROSS, 7);
            case "back" -> new Glyph(BACK, 6);
            case "network" -> new Glyph(NETWORK, 5);
            case "notify" -> new Glyph(NOTIFY, 5);
            case "missed" -> new Glyph(MISSED, 8);
            case "incoming" -> new Glyph(INCOMING, 8);
            case "outgoing" -> new Glyph(OUTGOING, 8);
            case "block" -> new Glyph(BLOCK, 8);
            default -> throw new IllegalArgumentException("there's no glyph " + name);
        };
    }
}
