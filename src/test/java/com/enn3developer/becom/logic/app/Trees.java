package com.enn3developer.becom.logic.app;

import java.util.LinkedHashMap;
import java.util.Map;

/** Widget tables as Lua hands them over, for tests that build views. */
public final class Trees {

    private Trees() {}

    /** A widget: its type, its fields as name and value, then its children 1, 2, 3... */
    public static Map<Object, Object> w(String type, Object... fieldsThenChildren) {
        Map<Object, Object> t = new LinkedHashMap<>();
        t.put("type", type);
        int i = 0;
        long child = 0;
        while (i < fieldsThenChildren.length) {
            if (fieldsThenChildren[i] instanceof String name && i + 1 < fieldsThenChildren.length) {
                t.put(name, fieldsThenChildren[i + 1]);
                i += 2;
            } else {
                t.put(++child, fieldsThenChildren[i++]);
            }
        }
        return t;
    }

    /** A sequence, as Lua sends one: keyed 1, 2, 3... */
    public static Map<Object, Object> seq(Object... items) {
        Map<Object, Object> t = new LinkedHashMap<>();
        for (int i = 0; i < items.length; i++) t.put((long) i + 1, items[i]);
        return t;
    }
}
