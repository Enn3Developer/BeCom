package com.enn3developer.becom.gui.phone.widget;

import java.util.HashMap;
import java.util.Map;

import com.enn3developer.becom.logic.app.AppTree;

/**
 * What the client keeps of a view between redraws: how far the page and each list are scrolled, which page each paged
 * list shows, and the text field being typed in, with what's typed so far, local until Enter (docs/app-api.md §8.4).
 * A widget is known by its key, else by its address, so a keyed list keeps its place across redraws.
 */
public final class View {

    private final Map<String, Integer> offsets = new HashMap<>();
    private String focus;
    private final StringBuilder typed = new StringBuilder();

    /** How a widget is known across redraws. */
    public static String name(AppTree.Node node, String at) {
        return node.get("key") instanceof String key ? "k" + key : "p" + at;
    }

    /** How far {@code name} is scrolled: pixels for the page, rows for a list, the page for a paged list. */
    public int offset(String name) {
        return offsets.getOrDefault(name, 0);
    }

    public void setOffset(String name, int offset) {
        if (offset <= 0) offsets.remove(name);
        else offsets.put(name, offset);
    }

    /** The text field typed in, by its {@link #name}; null for none. */
    public String focus() {
        return focus;
    }

    public StringBuilder typed() {
        return typed;
    }

    /** Takes the keyboard for the field {@code name}, its text starting as {@code value}. */
    public void focus(String name, String value) {
        focus = name;
        typed.setLength(0);
        if (value != null) typed.append(value);
    }

    public void unfocus() {
        focus = null;
        typed.setLength(0);
    }

    /** Forgets it all: another app, or the same one opened again. */
    public void reset() {
        offsets.clear();
        unfocus();
    }
}
