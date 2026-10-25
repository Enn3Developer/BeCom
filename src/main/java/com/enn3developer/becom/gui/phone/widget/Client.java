package com.enn3developer.becom.gui.phone.widget;

import com.cleanroommc.modularui.api.drawable.IDrawable;

/**
 * What only the client knows that widgets show: other apps' icons, the player's own key bindings, the call's video.
 * Measuring asks it too, as a key cap is as wide as the key's name.
 */
public interface Client {

    /** The app {@code id}'s icon, or null for one this phone doesn't know. */
    Look.App app(String id);

    /** The name of the key the player bound to {@code bind}, {@code "phone"} or {@code "sneak"}. */
    String key(String bind);

    /** The call's video tiles, or null while there's no call to show. */
    IDrawable video();
}
