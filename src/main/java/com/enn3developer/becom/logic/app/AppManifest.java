package com.enn3developer.becom.logic.app;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * What a Lua app says about itself (docs/app-api.md §3.1): the literal table of the {@code becom.app} call that opens
 * its main.lua, read here without running it.
 *
 * <pre>
 * local app = becom.app {
 *   api = 1, id = "reactor", name = "Reactor", version = "1.2", accent = 0x2a8a4a,
 *   about = "Keeps the hull under 50%.", uses = { "net", "notify" },
 *   icon = { "........", "..aaaa..", ... },   -- 8 rows of 8: a palette digit a pixel, . for none
 * }
 * </pre>
 *
 * {@code uses} is what the app may do beyond drawing its screen, a bit per {@link Use}: one that doesn't say gets none
 * of it. {@code icon} is the 8 rows run together, 64 characters.
 */
public record AppManifest(String id, String name, String version, int accent, String icon, String about, int uses) {

    /** What an app may ask for. Ordinals are saved bits and go on the wire, so constants are only ever appended. */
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

    public static final int MAX_SOURCE = 64 * 1024;
    public static final int ICON_CELLS = 64;
    /** The API version a Lua app is written for. */
    public static final int API = 1;
    private static final int DEFAULT_ACCENT = 0x5a5d62;
    private static final Pattern ID = Pattern.compile("[a-z0-9_]{1,32}");
    private static final Pattern ICON_ROW = Pattern.compile("[0-9a-fA-F.]{8}");
    /** Ids no Lua app may take: BeCom's own apps' (docs/app-api.md §3.3). */
    public static final String RESERVED_PREFIX = "becom_";
    private static final int MAX_NAME = 32;
    private static final int MAX_VERSION = 16;

    /** A main.lua whose manifest isn't one, saying why and on which line. */
    public static final class Invalid extends IllegalArgumentException {

        public Invalid(String message) {
            super(message);
        }
    }

    /**
     * The manifest at the top of {@code main}.
     *
     * @throws Invalid saying what's wrong and on which line: no {@code becom.app} first, something that isn't a
     *                 literal, an unknown field or use, a field of the wrong kind
     */
    public static AppManifest read(String main) {
        if (main == null) throw new Invalid("no main.lua");
        LuaLiteral.Manifest literal;
        try {
            literal = LuaLiteral.manifest(main);
        } catch (LuaLiteral.Refused e) {
            throw new Invalid(e.getMessage());
        }
        Map<Object, Object> t = literal.table();
        for (Object key : t.keySet()) {
            if (!(key instanceof String name) || !FIELDS.contains(name))
                throw refused(literal, key, "becom.app has no field '" + key + "'");
        }
        Object api = t.get("api");
        if (api == null) throw refused(literal, null, "the manifest needs api = " + API);
        if (!Long.valueOf(API)
            .equals(api))
            throw refused(literal, "api", "api " + api + " isn't one this server knows: use api = " + API);
        String id = text(literal, "id", true);
        if (!ID.matcher(id)
            .matches()) throw refused(literal, "id", "id '" + id + "' is 1 to 32 of a-z, 0-9 and _");
        if (id.startsWith(RESERVED_PREFIX))
            throw refused(literal, "id", "ids starting " + RESERVED_PREFIX + " are BeCom's own apps'");
        // An app's own messages are named after it: one named like a system namespace couldn't have any.
        if (AppTree.RESERVED.contains(id))
            throw refused(literal, "id", "id '" + id + "' is the system's " + id + " namespace");
        String name = text(literal, "name", true);
        if (name.isBlank() || name.length() > MAX_NAME)
            throw refused(literal, "name", "name is 1 to " + MAX_NAME + " characters");
        String version = t.containsKey("version") ? text(literal, "version", false) : "1.0";
        if (version.length() > MAX_VERSION)
            throw refused(literal, "version", "version is up to " + MAX_VERSION + " characters");
        String about = t.containsKey("about") ? text(literal, "about", false) : "";
        if (about.length() > AppTree.MAX_TEXT)
            throw refused(literal, "about", "about is up to " + AppTree.MAX_TEXT + " characters");
        int accent = DEFAULT_ACCENT;
        if (t.containsKey("accent")) {
            if (!(t.get("accent") instanceof Long l) || l < 0 || l > 0xffffff)
                throw refused(literal, "accent", "accent is a colour, 0x000000 to 0xffffff");
            accent = (int) (long) l;
        }
        int uses = 0;
        if (t.containsKey("uses")) {
            for (Object word : list(literal, "uses", "uses is a list of words: uses = { \"net\", \"notify\" }")) {
                Use use = word instanceof String w ? Use.of(w) : null;
                if (use == null) throw refused(literal, "uses", "there's no use called " + word);
                uses |= use.bit();
            }
        }
        StringBuilder icon = new StringBuilder();
        if (t.containsKey("icon")) {
            java.util.List<Object> rows = list(
                literal,
                "icon",
                "icon is 8 rows of 8: a palette digit a pixel, . for none");
            if (rows.size() != 8) throw refused(literal, "icon", "icon is 8 rows of 8, not " + rows.size() + " rows");
            for (Object row : rows) {
                if (!(row instanceof String r) || !ICON_ROW.matcher(r)
                    .matches())
                    throw refused(literal, "icon", "each icon row is 8 of 0-9, a-f and ., not " + quote(row));
                icon.append(r.toLowerCase(Locale.ROOT));
            }
        }
        return new AppManifest(id, name, version, accent, icon.toString(), about, uses);
    }

    /** The manifest at the top of {@code main}, or null when it has none, or a broken one. */
    public static AppManifest parse(String main) {
        try {
            return read(main);
        } catch (Invalid e) {
            return null;
        }
    }

    /** Null when {@code main} opens with a manifest, else what's wrong with it. */
    public static String problem(String main) {
        try {
            read(main);
            return null;
        } catch (Invalid e) {
            return e.getMessage();
        }
    }

    private static final java.util.Set<String> FIELDS = java.util.Set
        .of("api", "id", "name", "version", "about", "accent", "uses", "icon");

    public boolean uses(Use use) {
        return (uses & use.bit()) != 0;
    }

    private static Invalid refused(LuaLiteral.Manifest literal, Object field, String why) {
        Integer line = field == null ? null
            : literal.lines()
                .get(field);
        return new Invalid("main.lua:" + (line == null ? 1 : line) + ": " + why);
    }

    private static String text(LuaLiteral.Manifest literal, String field, boolean required) {
        Object v = literal.table()
            .get(field);
        if (v == null && required) throw refused(literal, null, "the manifest needs " + field + " = \"...\"");
        if (!(v instanceof String s)) throw refused(literal, field, field + " is text, in quotes");
        return s;
    }

    private static java.util.List<Object> list(LuaLiteral.Manifest literal, String field, String what) {
        if (!(literal.table()
            .get(field) instanceof Map<?, ?>t)) throw refused(literal, field, what);
        java.util.List<Object> out = new java.util.ArrayList<>();
        for (long i = 1; t.containsKey(i); i++) out.add(t.get(i));
        if (out.size() != t.size()) throw refused(literal, field, what);
        return out;
    }

    private static String quote(Object v) {
        return v instanceof String s ? "\"" + s + "\"" : String.valueOf(v);
    }
}
