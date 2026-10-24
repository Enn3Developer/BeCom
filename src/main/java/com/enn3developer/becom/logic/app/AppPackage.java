package com.enn3developer.becom.logic.app;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Comparator;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * A Lua app as it's installed (how phone apps work): its files by path, {@code main.lua} first, which pulls in the
 * rest. A one-file app is a package with only {@code main.lua}. Its size is all its files' bytes together, which is
 * what it costs to download and what it takes of the phone's disk.
 */
public record AppPackage(Map<String, String> files) {

    public static final String MAIN = "main.lua";
    // [a-z0-9_]+ segments joined by '/', at most 3 deep, ending in .lua: "ui/compose.lua".
    private static final Pattern PATH = Pattern.compile("[a-z0-9_]+(/[a-z0-9_]+){0,2}\\.lua");
    // main.lua first, then the rest by path, so a package reads and saves the same way every time.
    private static final Comparator<String> ORDER = Comparator.comparing((String path) -> !MAIN.equals(path))
        .thenComparing(Comparator.naturalOrder());
    /** No files: what a Java app has, its code being its mod's. Made after ORDER, which making it reads. */
    public static final AppPackage EMPTY = new AppPackage(Map.of());

    public AppPackage {
        Map<String, String> ordered = new TreeMap<>(ORDER);
        ordered.putAll(files);
        files = Collections.unmodifiableMap(ordered);
    }

    /** A one-file app: {@code source} as its {@code main.lua}. */
    public static AppPackage single(String source) {
        return new AppPackage(Map.of(MAIN, source));
    }

    /** The source of {@code main.lua}, or null when it has none. */
    public String main() {
        return files.get(MAIN);
    }

    /** All its files' bytes together. */
    public int size() {
        int bytes = 0;
        for (String source : files.values()) bytes += source.getBytes(StandardCharsets.UTF_8).length;
        return bytes;
    }

    /** Null when {@code path} may name a file in a package, else why not. */
    public static String badPath(String path) {
        return path != null && PATH.matcher(path)
            .matches() ? null
                : "bad file name: " + path + " (a-z, 0-9 and _ only, up to 3 folders deep, ending in .lua)";
    }

    /** Null when it's a package at all: a {@code main.lua}, and every file named as a package's files are. */
    public String malformed() {
        if (main() == null) return "no main.lua";
        for (String path : files.keySet()) {
            String bad = badPath(path);
            if (bad != null) return bad;
        }
        return null;
    }
}
