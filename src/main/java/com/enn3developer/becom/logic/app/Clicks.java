package com.enn3developer.becom.logic.app;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What a click on an app's screen sends it (docs/app-api.md §4.3, §10.1). The screen names what was clicked by the
 * widget's {@code key}, or by its place in the view it was drawn on, and the part of it clicked, if it has parts. By
 * the time a click arrives the app may have drawn again: a click by key still finds its widget, wherever it went; a
 * click by place on an older view is dropped, as that place may hold something else now.
 *
 * <pre>
 * 7:knote          the widget keyed "note", clicked on view 7
 * 7:p3.2           the second child of the body's third, on view 7
 * 7:kvol|+         the + of the stepper keyed "vol"
 * </pre>
 */
public final class Clicks {

    /** How long a click's name may be: a key, a place or an option's key, and the view's revision. */
    public static final int MAX_ID = 128;

    private Clicks() {}

    /**
     * The name a click on {@code node} carries: by its key when it has one, else by {@code at}, its place; with the
     * {@code part} clicked, or null for the whole widget.
     */
    public static String id(long rev, AppTree.Node node, String at, String part) {
        String key = node.get("key") instanceof String k ? k : null;
        String name = key != null ? "k" + escape(key) : "p" + at;
        return rev + ":" + name + (part == null ? "" : "|" + part);
    }

    /**
     * The message a click sends the app showing {@code page}, drawn as view {@code rev}: the widget's {@code on}, with
     * what the holder chose added as {@code value}. Null when it sends nothing: a click by place on an older view, a
     * widget that's gone, switched off or can't be clicked, a part it doesn't have, or a value that isn't one.
     */
    public static Map<Object, Object> message(AppTree.Node page, long rev, String id, String value) {
        int colon = id.indexOf(':');
        if (colon <= 0 || colon + 1 >= id.length()) return null;
        long clickedOn;
        try {
            clickedOn = Long.parseLong(id.substring(0, colon));
        } catch (NumberFormatException e) {
            return null;
        }
        char by = id.charAt(colon + 1);
        String rest = id.substring(colon + 2);
        int bar = rest.indexOf('|');
        String name = bar < 0 ? rest : rest.substring(0, bar);
        String part = bar < 0 ? null : rest.substring(bar + 1);
        AppTree.Node node;
        if (by == 'k') node = keyed(page, unescape(name));
        else if (by == 'p' && clickedOn == rev) node = at(page, name);
        else return null;
        if (node == null || !node.interactive() || !node.bool("enabled", true)) return null;
        return send(node, part, value);
    }

    private static Map<Object, Object> send(AppTree.Node node, String part, String value) {
        switch (node.type()) {
            case "button", "link", "control" -> {
                return part == null ? copy(node.message("on")) : null;
            }
            case "entry" -> {
                if (part == null) return copy(node.message("on"));
                if (part.equals("action") && node.get("action") instanceof Map<?, ?>action)
                    return copy(message(action.get("on")));
                if (part.startsWith("menu.") && node.get("menu") instanceof List<?>menu) {
                    int i = index(part.substring(5), menu.size());
                    return i < 0 ? null : copy(message(((Map<?, ?>) menu.get(i)).get("on")));
                }
                return null;
            }
            case "toggle" -> {
                if (part != null || !("true".equals(value) || "false".equals(value))) return null;
                return with(node, Boolean.valueOf(value));
            }
            case "input" -> {
                if (part != null || value == null) return null;
                if (!"number".equals(node.text("kind"))) return with(node, AppTree.cap(value, AppTree.MAX_TEXT));
                Object number = number(value.trim());
                return number == null ? null : with(node, number);
            }
            case "slider", "stepper" -> {
                double min = node.number("min", 0), max = node.number("max", 0);
                double now = node.number("value", min);
                double step = node.number("step", 1);
                Double chosen;
                if ("-".equals(part)) chosen = now - step;
                else if ("+".equals(part)) chosen = now + step;
                else if (part == null && number(value) instanceof Number n) chosen = n.doubleValue();
                else return null;
                return with(node, whole(Math.max(min, Math.min(max, chosen))));
            }
            case "choice", "tabs" -> {
                String key = part != null ? part : value;
                for (Object o : (List<?>) node.get("options")) if (((Map<?, ?>) o).get("key")
                    .equals(key)) return with(node, key);
                return null;
            }
            case "pager" -> {
                long pages = (long) node.number("pages", 1);
                long page = (long) node.number("page", 1);
                long chosen;
                if ("prev".equals(part)) chosen = page - 1;
                else if ("next".equals(part)) chosen = page + 1;
                else if (part == null && number(value) instanceof Long n) chosen = n;
                else return null;
                return with(node, Math.max(1, Math.min(pages, chosen)));
            }
            default -> {
                return null;
            }
        }
    }

    // region Finding the widget

    private static AppTree.Node keyed(AppTree.Node node, String key) {
        if (key.equals(node.get("key"))) return node;
        for (AppTree.Node child : children(node)) {
            AppTree.Node found = keyed(child, key);
            if (found != null) return found;
        }
        return null;
    }

    /** The widget at a place: {@code 3.2} in the body, {@code foot.1} in the page's foot. */
    private static AppTree.Node at(AppTree.Node page, String place) {
        String[] steps = place.split("\\.", -1);
        List<AppTree.Node> siblings = page.children();
        int first = 0;
        if (steps[0].equals("foot")) {
            siblings = foot(page);
            first = 1;
        }
        AppTree.Node node = null;
        for (int s = first; s < steps.length; s++) {
            int i = index(steps[s], siblings.size());
            if (i < 0) return null;
            node = siblings.get(i);
            siblings = node.children();
        }
        return node;
    }

    private static List<AppTree.Node> children(AppTree.Node node) {
        if (!"page".equals(node.type())) return node.children();
        List<AppTree.Node> all = new java.util.ArrayList<>(node.children());
        all.addAll(foot(node));
        return all;
    }

    @SuppressWarnings("unchecked")
    private static List<AppTree.Node> foot(AppTree.Node page) {
        return page.get("foot") instanceof List<?>foot ? (List<AppTree.Node>) foot : List.of();
    }

    /** {@code n}, counted from 1, as an index under {@code size}; -1 when it isn't one. */
    private static int index(String n, int size) {
        try {
            int i = Integer.parseInt(n) - 1;
            return i >= 0 && i < size ? i : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    // endregion

    // region Values

    private static Map<Object, Object> message(Object on) {
        return on instanceof Map<?, ?>m ? copy(m) : null;
    }

    private static Map<Object, Object> copy(Map<?, ?> on) {
        return on == null ? null : new LinkedHashMap<>(on);
    }

    private static Map<Object, Object> with(AppTree.Node node, Object value) {
        Map<Object, Object> message = copy(node.message("on"));
        if (message != null) message.put("value", value);
        return message;
    }

    /** A number as Lua would read it from the text: an integer when it's whole, else a float; null for none. */
    private static Object number(String text) {
        if (text == null || text.isEmpty()) return null;
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException e) {
            try {
                double d = Double.parseDouble(text);
                return Double.isFinite(d) ? d : null;
            } catch (NumberFormatException f) {
                return null;
            }
        }
    }

    private static Object whole(double d) {
        return d == Math.rint(d) && Math.abs(d) < 1e15 ? (Object) (long) d : (Object) d;
    }

    // endregion

    // region Keys in names

    // A key may hold any character: the two the name is cut at are escaped.
    private static String escape(String key) {
        return key.replace("%", "%25")
            .replace("|", "%7C");
    }

    private static String unescape(String key) {
        return key.replace("%7C", "|")
            .replace("%25", "%");
    }

    // endregion
}
