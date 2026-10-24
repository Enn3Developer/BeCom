package com.enn3developer.becom.logic.app;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * One phone's {@code timer.after}s (docs/app-api.md §6.4): kept by the host, so they outlive cold starts, sleep and
 * server restarts. Each is an app's message, due at a moment of the world's total time, under a key: setting a key
 * that's set replaces it. Pure, so the rules are tested without a world.
 */
public final class AppTimers {

    /** A timer: {@code message} is the message it sends, a table with its {@code type}. */
    public record Timer(String app, String key, long due, Map<Object, Object> message) {}

    /** Timers one app may have at once. */
    public static final int PER_APP = 64;

    // Names timers set without a key, which no key an app gives can take: those never hold a NUL.
    private static final String UNNAMED = "\0";

    // By app, then by key.
    private final Map<String, Map<String, Timer>> byApp = new LinkedHashMap<>();
    private long unnamed;

    /** Sets or replaces a timer; false when the app already has {@link #PER_APP} and this key isn't one of them. */
    public boolean set(String app, String key, long due, Map<Object, Object> message) {
        Map<String, Timer> timers = byApp.computeIfAbsent(app, a -> new LinkedHashMap<>());
        String k = key == null ? unnamed(++unnamed) : key;
        if (!timers.containsKey(k) && timers.size() >= PER_APP) return false;
        timers.put(k, new Timer(app, k, due, message));
        return true;
    }

    public boolean cancel(String app, String key) {
        Map<String, Timer> timers = byApp.get(app);
        if (timers == null || timers.remove(key) == null) return false;
        if (timers.isEmpty()) byApp.remove(app);
        return true;
    }

    /**
     * Takes out every timer due by {@code now} of the apps {@code which} takes, soonest first. The rest stay, due,
     * until
     * their apps can take them.
     */
    public List<Timer> due(long now, Predicate<String> which) {
        List<Timer> out = new ArrayList<>();
        for (Map.Entry<String, Map<String, Timer>> app : byApp.entrySet()) {
            if (!which.test(app.getKey())) continue;
            for (Timer timer : app.getValue()
                .values()) if (timer.due() <= now) out.add(timer);
        }
        for (Timer timer : out) cancel(timer.app(), timer.key());
        out.sort(Comparator.comparingLong(Timer::due));
        return out;
    }

    /** When the soonest timer is due; Long.MAX_VALUE for none. */
    public long next() {
        long next = Long.MAX_VALUE;
        for (Map<String, Timer> timers : byApp.values())
            for (Timer timer : timers.values()) next = Math.min(next, timer.due());
        return next;
    }

    /** Forgets an app's timers: it was uninstalled. */
    public boolean forget(String app) {
        return byApp.remove(app) != null;
    }

    /** Every timer, for saving. */
    public List<Timer> all() {
        List<Timer> out = new ArrayList<>();
        for (Map<String, Timer> timers : byApp.values()) out.addAll(timers.values());
        return out;
    }

    /** A timer as it was saved. */
    public void restore(Timer timer) {
        byApp.computeIfAbsent(timer.app(), a -> new LinkedHashMap<>())
            .put(timer.key(), timer);
        // Timers set later without a key are named past it.
        unnamed = Math.max(unnamed, unnamedNumber(timer.key()));
    }

    /** The name of the {@code n}th timer set without a key: no key an app gives can take it, as those hold no NUL. */
    static String unnamed(long n) {
        return UNNAMED + n;
    }

    /** Which {@link #unnamed} name {@code key} is; 0 for a key an app gave. */
    static long unnamedNumber(String key) {
        if (!key.startsWith(UNNAMED)) return 0;
        try {
            return Long.parseLong(key.substring(UNNAMED.length()));
        } catch (NumberFormatException e) {
            // Not one of ours: it keeps its name, which no later one takes.
            return 0;
        }
    }

    public boolean isEmpty() {
        return byApp.isEmpty();
    }
}
