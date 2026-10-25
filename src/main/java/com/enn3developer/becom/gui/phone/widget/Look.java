package com.enn3developer.becom.gui.phone.widget;

import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.enn3developer.becom.logic.app.AppTree;

/**
 * What painting has besides the boxes: the look, the app's accent, what the mouse is over, the client's state of the
 * view, the time, and what only the client knows: other apps' icons, the player's key bindings, the call's video.
 */
public final class Look {

    /** An app's icon on its accent, as the home screen's tile has it. */
    public record App(int accent, String icon) {}

    public final PhoneStyle style;
    /** The app's accent, made light enough to read on the dark screen. */
    public final int accent;
    /** The app's accent as it is, for its bar and its tab lines. */
    public final int bar;
    public final View view;
    public final long now;
    private final Layout layout;
    private final Layout.Target hover;
    private final Client client;

    public Look(PhoneStyle style, int bar, int accent, View view, long now, Layout layout, Layout.Target hover,
        Client client) {
        this.style = style;
        this.layout = layout;
        this.bar = bar;
        this.accent = accent;
        this.view = view;
        this.now = now;
        this.hover = hover;
        this.client = client;
    }

    /** Where {@code node} is in the tree: its address, as the layout placed it. */
    public String at(AppTree.Node node) {
        return layout.at(node);
    }

    /** Whether the mouse is over {@code node}, any part of it. */
    public boolean hovered(AppTree.Node node) {
        return hover != null && hover.node() == node;
    }

    /** Whether the mouse is over the part {@code part} of {@code node}. */
    public boolean hovered(AppTree.Node node, String part) {
        return hovered(node) && part.equals(hover.part());
    }

    /** The app {@code id}'s icon, or null for one this phone doesn't know. */
    public App app(String id) {
        return client.app(id);
    }

    /** The name of the key the player bound to {@code bind}, {@code "phone"} or {@code "sneak"}. */
    public String key(String bind) {
        return client.key(bind);
    }

    /** The call's video tiles, or null while there's no call to show. */
    public IDrawable video() {
        return client.video();
    }
}
