package com.enn3developer.becom.api;

import java.util.LinkedHashMap;
import java.util.Map;

/** Tables as a Lua app writes them, for expected values: fields by name and value, then items 1, 2, 3... */
final class Lua {

    private Lua() {}

    static Map<Object, Object> t(Object... fieldsThenItems) {
        Map<Object, Object> t = new LinkedHashMap<>();
        int i = 0;
        long item = 0;
        while (i < fieldsThenItems.length) {
            if (fieldsThenItems[i] instanceof String name && i + 1 < fieldsThenItems.length) {
                t.put(name, fieldsThenItems[i + 1]);
                i += 2;
            } else {
                t.put(++item, fieldsThenItems[i++]);
            }
        }
        return t;
    }

    /** A sequence: items 1, 2, 3..., strings included. */
    static Map<Object, Object> seq(Object... items) {
        Map<Object, Object> t = new LinkedHashMap<>();
        for (int i = 0; i < items.length; i++) t.put((long) i + 1, items[i]);
        return t;
    }
}
