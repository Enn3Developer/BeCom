package com.enn3developer.becom.apps.builtin;

import java.util.Locale;

import com.enn3developer.becom.api.Tone;
import com.enn3developer.becom.api.Use;

/** How BeCom's own apps word what they show: in plain English, as everything on a phone is (docs/app-api.md §2). */
final class Words {

    private static final String[] LEVELS = { "None", "Low", "Medium", "High", "Max" };
    // A level's colour, as the phone's bars have it: none red, Low orange, High green, Max cyan.
    private static final Tone[] TONES = { Tone.BAD, Tone.WARN, Tone.WARN, Tone.GOOD, Tone.INFO };

    private Words() {}

    /** A signal level's name, 0 to 4: "Medium". */
    static String level(int level) {
        return LEVELS[Math.max(0, Math.min(4, level))];
    }

    static Tone tone(int level) {
        return TONES[Math.max(0, Math.min(4, level))];
    }

    /** Whether {@code name} is a player's, whose face a row can show. */
    static boolean player(String name) {
        return name.matches("[A-Za-z0-9_]{1,16}");
    }

    /** A phone's number as phones show it. */
    static String number(int number) {
        return Integer.toString(number);
    }

    /** How long ago something was, {@code millis} back: "just now", "5 min ago", "2 h ago", "3 days ago". */
    static String ago(long millis) {
        long minutes = Math.max(0, millis / 60_000);
        if (minutes < 1) return "just now";
        if (minutes < 60) return minutes + " min ago";
        if (minutes < 48 * 60) return minutes / 60 + " h ago";
        return minutes / (24 * 60) + " days ago";
    }

    /** A call as the history has it, {@code millis} ago: "Called 5 min ago", "Answered just now", "Missed 2 h ago". */
    static String call(String direction, long millis) {
        String verb = switch (direction) {
            case "outgoing" -> "Called";
            case "incoming" -> "Answered";
            default -> "Missed";
        };
        return verb + " " + ago(millis);
    }

    /**
     * What a phone's service comes through, at {@code level}: "High, via Antenna T2", "High, via satellites", "Max, via
     * the ME network "Base"", or "No service".
     */
    static String service(int level, String via, int tier, String network) {
        if (level <= 0) return "No service";
        String name = level(level);
        return switch (via) {
            case "antenna" -> name + ", via Antenna T" + tier;
            case "satellites" -> name + ", via satellites";
            case "me" -> network.isEmpty() ? name + ", via the ME network"
                : name + ", via the ME network \"" + network + "\"";
            default -> name;
        };
    }

    /** Minutes as "2 h 35 min", "39 min", or "for ever" for a drain of nothing (-1). */
    static String duration(long minutes) {
        if (minutes < 0) return "for ever";
        if (minutes < 60) return minutes + " min";
        return minutes / 60 + " h " + minutes % 60 + " min";
    }

    /** EU as the phone has it: 744k, 1.2M. */
    static String eu(long eu) {
        if (eu >= 1_000_000) return trim(eu / 1_000_000.0) + "M";
        if (eu >= 1_000) return trim(eu / 1_000.0) + "k";
        return String.valueOf(eu);
    }

    private static String trim(double value) {
        return value >= 100 ? String.valueOf(Math.round(value))
            : String.format(Locale.ROOT, "%.1f", value)
                .replaceAll("\\.0$", "");
    }

    /** Bytes in whole kilobytes, rounded up: what "12 of 64 KB" counts in. */
    static long kb(long bytes) {
        return (bytes + 1023) / 1024;
    }

    /** The world's time of day, 24-hour, as the phone's clock shows it: "6:00" at dawn. */
    static String clock(long ticks) {
        long ofDay = Math.floorMod(ticks + 6000, 24000);
        return String.format(Locale.ROOT, "%d:%02d", ofDay / 1000, ofDay % 1000 * 60 / 1000);
    }

    /** A video corner's name: "Top right". */
    static String corner(String corner) {
        return switch (corner) {
            case "top_left" -> "Top left";
            case "bottom_left" -> "Bottom left";
            case "bottom_right" -> "Bottom right";
            default -> "Top right";
        };
    }

    /** What a use lets an app do, in a word or two: "Network", "Call history". */
    static String use(Use use) {
        return switch (use) {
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

    /** What a use lets an app do, in full, as the App Store tells it before an install. */
    static String useInFull(Use use) {
        return switch (use) {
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
            case SETTINGS -> "Change the phone's switches and blocked list";
            case APPS -> "List, switch and uninstall other apps, and read their logs";
            case STORE -> "Browse, install from and report to the App Store";
        };
    }
}
