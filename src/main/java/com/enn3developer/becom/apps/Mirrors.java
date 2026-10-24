package com.enn3developer.becom.apps;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The App Store's mirrors heard working, by number: whose each one is, whether it serves its owner's team alone, and
 * the KB/s it serves at, or 0 for its cable's. A mirror that stops saying so is gone after a moment.
 */
final class Mirrors {

    private static final long LOST_TICKS = 2 * AppClock.TICKS_PER_SECOND;

    /** A working mirror as it last said so. */
    record Mirror(long heard, UUID owner, boolean locked, int rate) {}

    private final AppClock clock;
    private final Map<Integer, Mirror> mirrors = new HashMap<>();

    Mirrors(AppClock clock) {
        this.clock = clock;
    }

    void heard(int number, UUID owner, boolean locked, int rate) {
        mirrors.put(number, new Mirror(clock.ticks(), owner, locked, rate));
    }

    void gone(int number) {
        mirrors.remove(number);
    }

    boolean has(int number) {
        return mirrors.containsKey(number);
    }

    /** The KB/s mirror {@code number} serves at, or 0 when it isn't one or serves at its cable's rate. */
    int rate(int number) {
        Mirror mirror = mirrors.get(number);
        return mirror != null && mirror.rate() > 0 ? mirror.rate() : 0;
    }

    Map<Integer, Mirror> all() {
        return Collections.unmodifiableMap(mirrors);
    }

    /** Forgets the mirrors that went quiet. */
    void expire() {
        long now = clock.ticks();
        mirrors.values()
            .removeIf(mirror -> now - mirror.heard() > LOST_TICKS);
    }
}
