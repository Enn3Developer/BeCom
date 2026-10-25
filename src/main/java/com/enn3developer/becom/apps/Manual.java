package com.enn3developer.becom.apps;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.enn3developer.becom.logic.Tunables;

/**
 * BeCom's manual, for computers (docs/app-api.md §11): plain-text pages a BeCom Card hands a program with
 * {@code becom.man(page)}, and the {@code becom man} program pages through. Each is
 * {@code assets/becom/man/<page>.txt}, and opens with its NAME line, "page - what it covers", which the index lists.
 * {@code ${name}} in a page is this server's tunable of that name, so the limits a page gives are the server's.
 */
final class Manual {

    /** Every page, in the order the index lists them. */
    static final List<String> PAGES = List.of(
        "intro",
        "manifest",
        "handlers",
        "state",
        "messages",
        "ui",
        "hud",
        "net",
        "phone",
        "timer",
        "storage",
        "log",
        "me",
        "mod",
        "system",
        "uses",
        "root",
        "reasons",
        "card",
        "becom",
        "examples");

    private static final Pattern TUNABLE = Pattern.compile("\\$\\{([A-Za-z]+)}");
    private static final Map<String, String> TEXT = load();
    private static final String INDEX = index(TEXT);

    private Manual() {}

    /** Page {@code name}, with {@code t}'s values in it; null when there's no such page. */
    static String page(String name, Tunables t) {
        String text = TEXT.get(name);
        return text == null ? null : fill(text, t);
    }

    /** Every page, with what it covers. */
    static String index() {
        return INDEX;
    }

    private static String fill(String text, Tunables t) {
        Matcher m = TUNABLE.matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) m.appendReplacement(out, Matcher.quoteReplacement(String.valueOf(t.valueOf(m.group(1)))));
        m.appendTail(out);
        return out.toString();
    }

    private static Map<String, String> load() {
        Map<String, String> text = new LinkedHashMap<>();
        for (String page : PAGES) {
            String path = "/assets/becom/man/" + page + ".txt";
            try (InputStream in = Manual.class.getResourceAsStream(path)) {
                if (in == null) throw new IllegalStateException("BeCom's manual has no page " + path);
                text.put(page, new String(in.readAllBytes(), StandardCharsets.UTF_8));
            } catch (IOException e) {
                throw new IllegalStateException("BeCom's manual can't read " + path, e);
            }
        }
        return text;
    }

    private static String index(Map<String, String> text) {
        StringBuilder out = new StringBuilder("BeCom's manual. Read a page with: becom man <page>\n\n");
        for (Map.Entry<String, String> page : text.entrySet())
            out.append(String.format(Locale.ROOT, "  %-10s%s\n", page.getKey(), about(page.getKey(), page.getValue())));
        return out.toString();
    }

    /** What a page covers: its NAME line, "page - what it covers", past the dash. */
    private static String about(String page, String text) {
        String prefix = "NAME\n  " + page + " - ";
        if (!text.startsWith(prefix))
            throw new IllegalStateException("BeCom's manual page " + page + " has no NAME line");
        int end = text.indexOf('\n', prefix.length());
        return text.substring(prefix.length(), end < 0 ? text.length() : end);
    }
}
