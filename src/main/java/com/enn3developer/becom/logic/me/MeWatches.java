package com.enn3developer.becom.logic.me;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * One device's {@code me.watch}es (docs/app-api.md §6.6), by app: kept by the host, so a phone's outlive cold starts,
 * sleep and server restarts. A watch fires its app's message once when the amount of what it watches is past its
 * limit, and re-arms when the amount is back. It starts armed, so one set past its limit fires at the first check.
 * Pure, so the rules are tested without a network.
 */
public final class MeWatches {

    /**
     * A watch on {@code what}: past its limit when the amount is below {@code limit} or, not {@code below}, above it;
     * {@code message} is the message it fires, a table with its {@code type}, and {@code armed} whether it may.
     */
    public record Watch(String app, String key, String what, boolean below, long limit, Map<Object, Object> message,
        boolean armed) {

        boolean past(long amount) {
            return below ? amount < limit : amount > limit;
        }

        Watch arm(boolean on) {
            return new Watch(app, key, what, below, limit, message, on);
        }
    }

    /** A watch that fired, and the entry of what it watches, as it was. */
    public record Fired(Watch watch, MeEntry entry) {}

    // Names watches set without a key, which no key an app gives can take: those never hold a NUL.
    private static final String UNNAMED = "\0";

    // By app, then by key.
    private final Map<String, Map<String, Watch>> byApp = new LinkedHashMap<>();
    private long unnamed;

    /** Sets or replaces a watch, armed; false when the app has {@code most} already, none under {@code key}. */
    public boolean set(String app, String key, String what, boolean below, long limit, Map<Object, Object> message,
        int most) {
        Map<String, Watch> watches = byApp.computeIfAbsent(app, a -> new LinkedHashMap<>());
        String k = key == null ? UNNAMED + ++unnamed : key;
        if (!watches.containsKey(k) && watches.size() >= most) {
            if (watches.isEmpty()) byApp.remove(app);
            return false;
        }
        watches.put(k, new Watch(app, k, what, below, limit, message, true));
        return true;
    }

    public boolean unwatch(String app, String key) {
        Map<String, Watch> watches = byApp.get(app);
        if (watches == null || watches.remove(key) == null) return false;
        if (watches.isEmpty()) byApp.remove(app);
        return true;
    }

    /** Forgets an app's watches: it was uninstalled. */
    public boolean forget(String app) {
        return byApp.remove(app) != null;
    }

    /** How many watches the app has. */
    public int count(String app) {
        Map<String, Watch> watches = byApp.get(app);
        return watches == null ? 0 : watches.size();
    }

    /** The keys the app gave its watches; a watch set without one has none. */
    public List<String> keys(String app) {
        List<String> out = new ArrayList<>();
        Map<String, Watch> watches = byApp.get(app);
        if (watches != null) for (String key : watches.keySet()) if (!key.startsWith(UNNAMED)) out.add(key);
        return out;
    }

    /** The apps with watches. */
    public List<String> apps() {
        return List.copyOf(byApp.keySet());
    }

    /**
     * Checks the app's watches against the stock, which {@code entryOf} reads an entry of a watch's {@code what}
     * from, once for each: those armed and past their limit fire and disarm, and those back from it re-arm.
     */
    public List<Fired> check(String app, Function<String, MeEntry> entryOf) {
        Map<String, Watch> watches = byApp.get(app);
        if (watches == null) return List.of();
        Map<String, MeEntry> read = new HashMap<>();
        List<Fired> fired = new ArrayList<>();
        for (Map.Entry<String, Watch> slot : watches.entrySet()) {
            Watch watch = slot.getValue();
            MeEntry entry = read.computeIfAbsent(watch.what(), entryOf);
            boolean past = watch.past(entry.amount());
            if (past && watch.armed()) fired.add(new Fired(watch, entry));
            if (past == watch.armed()) slot.setValue(watch.arm(!past));
        }
        return fired;
    }

    /** Every watch, for saving. */
    public List<Watch> all() {
        List<Watch> out = new ArrayList<>();
        for (Map<String, Watch> watches : byApp.values()) out.addAll(watches.values());
        return out;
    }

    /** A watch as it was saved. */
    public void restore(Watch watch) {
        byApp.computeIfAbsent(watch.app(), a -> new LinkedHashMap<>())
            .put(watch.key(), watch);
        // Watches set later without a key are named past it.
        if (watch.key()
            .startsWith(UNNAMED)) {
            try {
                unnamed = Math.max(
                    unnamed,
                    Long.parseLong(
                        watch.key()
                            .substring(UNNAMED.length())));
            } catch (NumberFormatException e) {
                // Not one of ours: it keeps its name, which no later one takes.
            }
        }
    }

    public boolean isEmpty() {
        return byApp.isEmpty();
    }
}
