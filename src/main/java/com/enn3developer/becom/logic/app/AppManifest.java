package com.enn3developer.becom.logic.app;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import com.enn3developer.becom.api.Use;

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

    public static final int MAX_SOURCE = 64 * 1024;
    public static final int ICON_CELLS = 64;
    /** The API version a Lua app is written for. */
    public static final int API = 1;
    public static final int DEFAULT_ACCENT = 0x5a5d62;
    public static final String DEFAULT_VERSION = "1.0";
    private static final String ACCENT = "accent is a colour, 0x000000 to 0xffffff";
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
        String why = badId(id);
        if (why != null) throw refused(literal, "id", why);
        if (id.startsWith(RESERVED_PREFIX))
            throw refused(literal, "id", "ids starting " + RESERVED_PREFIX + " are BeCom's own apps'");
        String name = text(literal, "name", true);
        why = badName(name);
        if (why != null) throw refused(literal, "name", why);
        String version = t.containsKey("version") ? text(literal, "version", false) : DEFAULT_VERSION;
        why = badVersion(version);
        if (why != null) throw refused(literal, "version", why);
        String about = t.containsKey("about") ? text(literal, "about", false) : "";
        why = badAbout(about);
        if (why != null) throw refused(literal, "about", why);
        int accent = DEFAULT_ACCENT;
        if (t.containsKey("accent")) {
            why = t.get("accent") instanceof Long l ? badAccent(l) : ACCENT;
            if (why != null) throw refused(literal, "accent", why);
            accent = (int) (long) (Long) t.get("accent");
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
            why = badIcon(rows);
            if (why != null) throw refused(literal, "icon", why);
            icon.append(icon(rows));
        }
        return new AppManifest(id, name, version, accent, icon.toString(), about, uses);
    }

    // region The rules every manifest follows, read from a Lua literal or built in Java

    /** Why {@code id} can't be an app's, or null: 1 to 32 of a-z, 0-9 and _, and not a system namespace. */
    public static String badId(String id) {
        if (!ID.matcher(id)
            .matches()) return "id '" + id + "' is 1 to 32 of a-z, 0-9 and _";
        // An app's own messages are named after it: one named like a system namespace couldn't have any.
        if (AppTree.RESERVED.contains(id)) return "id '" + id + "' is the system's " + id + " namespace";
        return null;
    }

    public static String badName(String name) {
        return name.isBlank() || name.length() > MAX_NAME ? "name is 1 to " + MAX_NAME + " characters" : null;
    }

    public static String badVersion(String version) {
        return version.length() > MAX_VERSION ? "version is up to " + MAX_VERSION + " characters" : null;
    }

    public static String badAbout(String about) {
        return about.length() > AppTree.MAX_TEXT ? "about is up to " + AppTree.MAX_TEXT + " characters" : null;
    }

    public static String badAccent(long accent) {
        return accent < 0 || accent > 0xffffff ? ACCENT : null;
    }

    /** Why {@code rows} aren't an icon, or null: 8 rows of 8, a palette digit a pixel, . for none. */
    public static String badIcon(java.util.List<?> rows) {
        if (rows.size() != 8) return "icon is 8 rows of 8, not " + rows.size() + " rows";
        for (Object row : rows) {
            if (!(row instanceof String r) || !ICON_ROW.matcher(r)
                .matches()) return "each icon row is 8 of 0-9, a-f and ., not " + quote(row);
        }
        return null;
    }

    /** The icon {@code rows} make, as a manifest keeps it: the rows run together, in lower case. */
    public static String icon(java.util.List<?> rows) {
        StringBuilder icon = new StringBuilder();
        for (Object row : rows) icon.append(((String) row).toLowerCase(Locale.ROOT));
        return icon.toString();
    }

    // endregion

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
