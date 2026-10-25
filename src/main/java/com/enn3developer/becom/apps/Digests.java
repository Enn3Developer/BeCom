package com.enn3developer.becom.apps;

import java.util.HashMap;
import java.util.Map;

/**
 * What each phone's apps last heard a section of their snapshot as (docs/app-api.md §6.8): a section that's different
 * now is news for them. Digests are plain data, compared by value.
 */
final class Digests {

    private final Map<Integer, Object> last = new HashMap<>();

    /** Whether {@code now} differs from what phone {@code number}'s apps had; the first look is no news. */
    boolean changed(int number, Object now) {
        Object before = last.put(number, now);
        return before != null && !before.equals(now);
    }

    void forget(int number) {
        last.remove(number);
    }
}
