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

    /**
     * What it lets an app do, in a word or two, as a phone shows it (docs/app-api.md §2): "Network", "Call history".
     */
    public String title() {
        return switch (this) {
            case NET -> "Network";
            case NOTIFY -> "Notifications";
            case STORAGE -> "Storage";
            case CALL -> "Calls";
            case CAMERA -> "Camera";
            case BACKGROUND -> "Background";
            case ME -> "ME network";
            case CONTACTS -> "Contacts";
            case HISTORY -> "Call history";
            case HUD -> "HUD";
            case CALLS -> "The call";
            case SETTINGS -> "Phone settings";
            case APPS -> "Other apps";
            case STORE -> "App Store";
        };
    }

    /** What it lets an app do, in full, as a phone tells it before an install or a grant. */
    public String does() {
        return switch (this) {
            case NET -> "Send and receive data over the network";
            case NOTIFY -> "Show notifications";
            case STORAGE -> "Keep files on the phone";
            case CALL -> "Place calls while it's on screen";
            case CAMERA -> "See what you look at while it's on screen";
            case BACKGROUND -> "Wake the phone for its data and timers";
            case ME -> "Read and craft from the linked ME network";
            case CONTACTS -> "Read your contacts";
            case HISTORY -> "Read the call history and mark missed calls seen";
            case HUD -> "Draw on your HUD";
            case CALLS -> "Answer, decline and hang up calls, add people, switch cameras";
            case SETTINGS -> "Change the phone's switches, its call app and its blocked list";
            case APPS -> "List, switch and uninstall other apps, and read their logs";
            case STORE -> "Browse, install from and report to the App Store";
        };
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
