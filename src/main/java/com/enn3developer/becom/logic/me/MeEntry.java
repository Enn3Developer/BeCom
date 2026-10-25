package com.enn3developer.becom.logic.me;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One thing in an ME network's stock (docs/app-api.md §6.6): {@code kind} {@code "item"} or {@code "fluid"}, its
 * {@code id} and {@code meta}, and how much of it there is, a count or mB; {@code key} names it apart from the items
 * that differ from it only by NBT.
 */
public record MeEntry(String key, String kind, String id, int meta, String name, long amount, boolean craftable) {

    public static final String ITEM = "item";
    public static final String FLUID = "fluid";

    /** The same with {@code amount}. */
    public MeEntry withAmount(long amount) {
        return new MeEntry(key, kind, id, meta, name, amount, craftable);
    }

    /** It as an app gets it. */
    public Map<Object, Object> plain() {
        Map<Object, Object> out = new LinkedHashMap<>();
        out.put("key", key);
        out.put("kind", kind);
        out.put("id", id);
        out.put("meta", (long) meta);
        out.put("name", name);
        out.put("amount", amount);
        out.put("craftable", craftable);
        return out;
    }
}
