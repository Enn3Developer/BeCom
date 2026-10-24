package com.enn3developer.becom.apps;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import com.enn3developer.becom.logic.app.Values;

/**
 * Plain data between OpenComputers and BeCom's encoding (Values): OC hands Lua strings over as bytes, integers as
 * {@code Long} and floats as {@code Double}, and takes the same back.
 */
final class OcValues {

    private OcValues() {}

    /**
     * A value a computer handed over, as Values has it.
     *
     * @throws Values.Malformed for anything that isn't plain data, or tables nested past {@link Values#MAX_DEPTH}
     */
    static Object from(Object v) {
        return from(v, 0);
    }

    private static Object from(Object v, int depth) {
        return switch (v) {
            case null -> null;
            case byte[] bytes -> Values.text(bytes);
            case Boolean b -> b;
            case String s -> s;
            case Long l -> l;
            case Integer i -> (long) i;
            case Short s -> (long) s;
            case Byte b -> (long) b;
            case Double d -> d;
            case Float f -> (double) f;
            case Map<?, ?> table -> {
                if (depth >= Values.MAX_DEPTH) throw new Values.Malformed("tables nested more than " + Values.MAX_DEPTH + " deep");
                Map<Object, Object> out = new LinkedHashMap<>();
                for (Map.Entry<?, ?> e : table.entrySet()) out.put(from(e.getKey(), depth + 1), from(e.getValue(), depth + 1));
                yield out;
            }
            default -> throw new Values.Malformed(
                "not plain data: " + v.getClass()
                    .getSimpleName());
        };
    }

    /** A value as OC hands it to a computer: what isn't UTF-8 as its bytes. */
    static Object to(Object v) {
        if (v instanceof Values.Bytes b) return b.bytes();
        if (!(v instanceof Map<?, ?>table)) return v;
        Map<Object, Object> out = new HashMap<>();
        for (Map.Entry<?, ?> e : table.entrySet()) out.put(to(e.getKey()), to(e.getValue()));
        return out;
    }
}
