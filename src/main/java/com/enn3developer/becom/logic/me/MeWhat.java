package com.enn3developer.becom.logic.me;

import java.util.regex.Pattern;

/**
 * What an app names a thing in an ME network by (docs/app-api.md §6.6): an entry's {@code key}, or an id, such as
 * {@code "minecraft:iron_ingot"}, {@code "gregtech:gt.metaitem.01:11305"} or {@code "fluid:water"}. An id names the
 * item with no NBT. A key is an id with its meta, then, for an item with NBT, a {@code #} and the NBT's hash: an
 * app only ever copies one, so its make-up is BeCom's to change.
 * <p>
 * {@code name} is an item's registry name or a fluid's; {@code nbt} the hex hash of an item's NBT, null for none.
 */
public record MeWhat(boolean fluid, String name, int meta, String nbt) {

    /** The longest a {@code what} may be. */
    public static final int MAX = 256;

    private static final String FLUID = "fluid:";
    private static final Pattern HEX = Pattern.compile("[0-9a-f]{1,8}");
    private static final Pattern DIGITS = Pattern.compile("[0-9]{1,9}");

    public static MeWhat item(String name, int meta, String nbt) {
        return new MeWhat(false, name, meta, nbt);
    }

    public static MeWhat fluid(String name) {
        return new MeWhat(true, name, 0, null);
    }

    /** {@code what} as it names a thing; null when it names nothing an ME network could hold. */
    public static MeWhat parse(String what) {
        if (what == null || what.isEmpty() || what.length() > MAX) return null;
        if (what.startsWith(FLUID)) {
            String name = what.substring(FLUID.length());
            return name.isEmpty() || name.indexOf(':') >= 0 || name.indexOf('#') >= 0 ? null : fluid(name);
        }
        String nbt = null;
        int hash = what.indexOf('#');
        if (hash >= 0) {
            nbt = what.substring(hash + 1);
            if (!HEX.matcher(nbt)
                .matches()) return null;
            what = what.substring(0, hash);
        }
        // An item's registry name is modid:name; a meta after it is a third part, all digits.
        int colon = what.indexOf(':');
        if (colon <= 0 || colon == what.length() - 1) return null;
        int last = what.lastIndexOf(':');
        if (last > colon && DIGITS.matcher(what.substring(last + 1))
            .matches()) {
            return item(what.substring(0, last), Integer.parseInt(what.substring(last + 1)), nbt);
        }
        return item(what, 0, nbt);
    }

    /** The id an entry of it has: {@code "modid:name"} or {@code "fluid:<name>"}. */
    public String id() {
        return fluid ? FLUID + name : name;
    }

    /** The key an entry of it has. */
    public String key() {
        if (fluid) return id();
        return name + ":" + meta + (nbt == null ? "" : "#" + nbt);
    }

    public String kind() {
        return fluid ? MeEntry.FLUID : MeEntry.ITEM;
    }
}
