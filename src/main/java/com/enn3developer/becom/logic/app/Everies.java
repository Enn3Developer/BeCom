package com.enn3developer.becom.logic.app;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A Java app's {@code timer.every}s on one phone (docs/app-api.md §6.4): kept by its runtime, with the rest of its
 * {@link AppMemory}, not by the host's timers, and fired only while the app is on screen. A cold start has none.
 */
public final class Everies {

    /** One timer: due at {@code due}, in the runtime's seconds, and again {@code seconds} after each firing. */
    public record Every(String key, double seconds, Map<Object, Object> msg, double due) {}

    private final Map<String, Every> timers = new LinkedHashMap<>();
    private long unnamed;

    /** Sets one, replacing one of the same key; an unkeyed one gets a key of its own, which no app's key can be. */
    public void set(String key, double seconds, Map<Object, Object> msg, double now) {
        if (key == null) key = AppTimers.unnamed(++unnamed);
        timers.put(key, new Every(key, seconds, msg, now + seconds));
    }

    public void cancel(String key) {
        timers.remove(key);
    }

    /** When the next is due, in the runtime's seconds; NaN for none. */
    public double next() {
        double soonest = Double.NaN;
        for (Every t : timers.values()) if (Double.isNaN(soonest) || t.due() < soonest) soonest = t.due();
        return soonest;
    }

    /** The messages of the timers due by {@code now}, in their keys' order, each set to fire again a period on. */
    public List<Map<Object, Object>> due(double now) {
        List<String> keys = new ArrayList<>();
        for (Map.Entry<String, Every> e : timers.entrySet()) if (e.getValue()
            .due() <= now) keys.add(e.getKey());
        keys.sort(null);
        List<Map<Object, Object>> out = new ArrayList<>();
        for (String key : keys) {
            Every t = timers.get(key);
            timers.put(key, new Every(key, t.seconds(), t.msg(), now + t.seconds()));
            out.add(new LinkedHashMap<>(t.msg()));
        }
        return out;
    }

    /** Forgets them all: the app cold-starts. */
    public void clear() {
        timers.clear();
        unnamed = 0;
    }

    public boolean isEmpty() {
        return timers.isEmpty();
    }

    /** Every timer, for saving. */
    public List<Every> all() {
        return List.copyOf(timers.values());
    }

    /** A copy, for a round to change while the host keeps this one as it was. */
    public Everies copy() {
        Everies copy = new Everies();
        copy.timers.putAll(timers);
        copy.unnamed = unnamed;
        return copy;
    }

    /** A timer as it was saved. */
    public void restore(Every every) {
        timers.put(every.key(), every);
        // Timers set later without a key are named past it.
        unnamed = Math.max(unnamed, AppTimers.unnamedNumber(every.key()));
    }
}
