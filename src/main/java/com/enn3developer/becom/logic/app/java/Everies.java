package com.enn3developer.becom.logic.app.java;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A Java app's {@code timer.every}s on one phone (docs/app-api.md §6.4): kept by the runtime, not the host, and fired
 * only while the app is on screen. They go with the app's memory: a cold start has none.
 */
public final class Everies {

    private record Every(double seconds, Map<Object, Object> msg, double due) {}

    private final Map<String, Every> timers = new LinkedHashMap<>();
    private long unkeyed;

    /** Sets one, replacing one of the same key; an unkeyed one gets a key of its own, which no app's key can be. */
    void set(String key, double seconds, Map<Object, Object> msg, double now) {
        if (key == null) key = "\0" + ++unkeyed;
        timers.put(key, new Every(seconds, msg, now + seconds));
    }

    void cancel(String key) {
        timers.remove(key);
    }

    /** When the next is due, in the runtime's seconds; NaN for none. */
    public double next() {
        double soonest = Double.NaN;
        for (Every t : timers.values()) if (Double.isNaN(soonest) || t.due() < soonest) soonest = t.due();
        return soonest;
    }

    /** The messages of the timers due by {@code now}, in their keys' order, each set to fire again a period on. */
    List<Map<Object, Object>> due(double now) {
        List<String> keys = new ArrayList<>();
        for (Map.Entry<String, Every> e : timers.entrySet()) if (e.getValue()
            .due() <= now) keys.add(e.getKey());
        keys.sort(null);
        List<Map<Object, Object>> out = new ArrayList<>();
        for (String key : keys) {
            Every t = timers.get(key);
            timers.put(key, new Every(t.seconds(), t.msg(), now + t.seconds()));
            out.add(new LinkedHashMap<>(t.msg()));
        }
        return out;
    }

    /** Forgets them all: the app cold-starts. */
    public void clear() {
        timers.clear();
        unkeyed = 0;
    }

    public boolean isEmpty() {
        return timers.isEmpty();
    }
}
