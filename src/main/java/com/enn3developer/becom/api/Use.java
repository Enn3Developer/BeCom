package com.enn3developer.becom.api;

import java.util.Locale;

/**
 * What an app may do beyond drawing its screen (docs/app-api.md §7), declared in its manifest and switched by its
 * holder. Ordinals are saved bits and go on the wire, so constants are only ever appended.
 */
public enum Use {

    /** Send data by number, and receive it. */
    NET,
    /** Show a notification. */
    NOTIFY,
    /** Keep files in its own folder on the phone. */
    STORAGE,
    /** Place a call while it's on screen. */
    CALL,
    /** See what the holder looks at while it's on screen. */
    CAMERA,
    /** Wake the phone for data, timers and watches. */
    BACKGROUND,
    /** The AE2 network an ME Phone is linked to. */
    ME,
    /** Read the holder's contacts. */
    CONTACTS,
    /** Read the call history, and mark missed calls seen. */
    HISTORY,
    /** Draw on the holder's HUD. */
    HUD,
    /** The call: answer, decline, hang up, add someone, cameras, video. A root use. */
    CALLS,
    /** The phone's switches and its blocked list. A root use. */
    SETTINGS,
    /** Other apps: list them, switch their uses, uninstall them, read their logs. A root use. */
    APPS,
    /** Browse, install from and report to the App Store. A root use. */
    STORE;

    public static final Use[] VALUES = values();

    public int bit() {
        return 1 << ordinal();
    }

    /** Whether only BeCom's own apps have it on an unrooted phone (docs/app-api.md §7). */
    public boolean root() {
        return this == CALLS || this == SETTINGS || this == APPS || this == STORE;
    }

    /** The word for it in a manifest's {@code uses}. */
    public String word() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The use {@code word} names, or null for none. */
    public static Use of(String word) {
        for (Use use : VALUES) if (use.word()
            .equals(word)) return use;
        return null;
    }
}
