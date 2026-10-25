package com.enn3developer.becom.apps;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import com.enn3developer.becom.api.Reason;
import com.enn3developer.becom.api.Use;
import com.enn3developer.becom.logic.Tunables;
import com.enn3developer.becom.logic.app.AppTree;

import li.cil.oc.api.machine.Callback;

/**
 * BeCom's manual (docs/app-api.md §11) is this server's, and complete: a widget, a field, a system message, a reason, a
 * use or a card call it leaves out, or names wrongly, fails here.
 */
class ManualTest {

    // A synopsis: ui.<kind> {<required> [, <optional>]}, ... standing for the widgets it holds.
    private static final Pattern SYNOPSIS = Pattern.compile("(?m)^  ui\\.(\\w+) \\{([^}]*)}");

    /** What a widget takes: besides key, which every widget does. */
    private record Fields(Set<String> required, Set<String> optional, boolean holds) {}

    private static String page(String name) {
        return Manual.page(name, Tunables.defaults());
    }

    /** Whether {@code page} has an entry for {@code name}: a line that starts with it, two spaces in. */
    private static boolean entry(String page, String name) {
        return Pattern.compile("(?m)^  " + Pattern.quote(name) + "( |$)")
            .matcher(page)
            .find();
    }

    @Test
    void every_page_renders_and_fits_an_80_column_screen() {
        List<String> wide = Manual.PAGES.stream()
            .flatMap(
                p -> page(p).lines()
                    .filter(line -> line.length() > 80)
                    .map(line -> p + ": " + line))
            .toList();

        assertEquals(List.of(), wide);
    }

    @Test
    void a_page_gives_this_servers_limits() {
        Tunables server = Tunables.fromMap(Map.of("appMessageKB", 12));

        assertTrue(
            Manual.page("net", server)
                .contains("up to 12 KB, packed as it's sent"));
    }

    @Test
    void the_ui_and_hud_pages_give_every_widget_its_fields() {
        assertEquals(widgets(true), synopses(page("ui")), "the ui page");
        assertEquals(widgets(false), synopses(page("hud")), "the hud page");
    }

    @Test
    void every_system_message_reason_and_use_has_an_entry() {
        List<String> missing = new ArrayList<>();
        AppTree.SYSTEM.forEach(
            (namespace, names) -> names.stream()
                .map(name -> namespace + "." + name)
                .filter(m -> !entry(page("messages"), m))
                .forEach(missing::add));
        Arrays.stream(Reason.values())
            .map(Reason::code)
            .filter(code -> !entry(page("reasons"), code))
            .forEach(missing::add);
        Arrays.stream(Use.VALUES)
            .map(Use::word)
            .filter(word -> !entry(page("uses"), word))
            .forEach(missing::add);

        assertEquals(List.of(), missing);
    }

    @Test
    void the_card_page_has_every_call_of_the_card() {
        List<String> missing = Arrays.stream(BecomCard.class.getMethods())
            .filter(m -> m.isAnnotationPresent(Callback.class))
            .map(Method::getName)
            .filter(name -> !page("card").contains("\n  becom." + name + "("))
            .sorted()
            .toList();

        assertEquals(List.of(), missing);
    }

    /** The widgets that go on the screen, or only on the HUD, as AppTree's schema has them. */
    private static Map<String, Fields> widgets(boolean screen) {
        Map<String, Fields> out = new TreeMap<>();
        AppTree.schema()
            .forEach((kind, value) -> {
                Map<?, ?> rules = (Map<?, ?>) value;
                if (!rules.get("screen")
                    .equals(screen)) return;
                Set<String> required = new TreeSet<>();
                ((Map<?, ?>) rules.get("required")).values()
                    .forEach(field -> required.add((String) field));
                Set<String> optional = new TreeSet<>();
                ((Map<?, ?>) rules.get("fields")).keySet()
                    .forEach(field -> optional.add((String) field));
                optional.removeAll(required);
                optional.remove("key");
                out.put((String) kind, new Fields(required, optional, (Boolean) rules.get("children")));
            });
        return out;
    }

    /** The widgets a page gives a synopsis of, as it gives them. */
    private static Map<String, Fields> synopses(String page) {
        Map<String, Fields> out = new TreeMap<>();
        Matcher m = SYNOPSIS.matcher(page);
        while (m.find()) {
            String body = m.group(2)
                .replaceAll("\\s+", " ");
            int bracket = body.indexOf('[');
            Set<String> required = words(bracket < 0 ? body : body.substring(0, bracket));
            Set<String> optional = words(bracket < 0 ? "" : body.substring(bracket + 1, body.lastIndexOf(']')));
            boolean holds = required.remove("...") | optional.remove("...");
            out.put(m.group(1), new Fields(required, optional, holds));
        }
        return out;
    }

    private static Set<String> words(String list) {
        Set<String> out = new TreeSet<>();
        for (String word : list.split(",")) if (!word.isBlank()) out.add(word.trim());
        return out;
    }
}
