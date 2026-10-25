package com.enn3developer.becom.apps;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.server.MinecraftServer;

import com.enn3developer.becom.api.Use;
import com.enn3developer.becom.item.ItemCarriedPhone;
import com.enn3developer.becom.logic.app.Values;
import com.enn3developer.becom.logic.phone.PhoneRecord;
import com.enn3developer.becom.logic.phone.PhoneRegistry;
import com.enn3developer.becom.server.CallService;
import com.enn3developer.becom.server.CarriedPhones;
import com.enn3developer.becom.server.PhoneService;
import com.mojang.authlib.GameProfile;

/**
 * {@code settings} (docs/app-api.md §6.8): the phone's switches and its blocked list, which only its owner and their
 * team change; whoever carries it may switch it on and off, as with a walkie.
 */
final class SettingsUse {

    private final PhoneService phones;
    private final CallService calls;
    private final CarriedPhones carried;
    private final AppHost host;
    private final Digests seen = new Digests();

    SettingsUse(PhoneService phones, CallService calls, CarriedPhones carried, AppHost host) {
        this.phones = phones;
        this.calls = calls;
        this.carried = carried;
        this.host = host;
    }

    void snapshot(int number, Map<Object, Object> s, SystemUses.Holding h) {
        if (h.record() == null) return;
        s.put("settings", settingsOf(number, h));
        if (h.manages()) s.put("blocked", Values.sequence(blockedOf(h.record())));
    }

    private Map<Object, Object> settingsOf(int number, SystemUses.Holding h) {
        PhoneRecord r = h.record();
        Map<Object, Object> out = new LinkedHashMap<>();
        out.put("on", h.stack() != null && ItemCarriedPhone.on(h.stack()));
        out.put("silent", r.silent());
        out.put("dnd", r.doNotDisturb());
        out.put("hidden", r.hidden());
        out.put("saver", h.stack() != null && ItemCarriedPhone.saver(h.stack()));
        out.put("warns", h.stack() == null || ItemCarriedPhone.warns(h.stack()));
        out.put("camera_key", r.camera());
        out.put("video_corner", r.videoCorner());
        String app = host.callApp(number);
        out.put("call_app", app == null ? "" : app);
        return out;
    }

    private static List<Object> blockedOf(PhoneRecord record) {
        List<Object> out = new ArrayList<>();
        for (Map.Entry<UUID, String> b : record.blocked()
            .entrySet()) {
            Map<Object, Object> one = new LinkedHashMap<>();
            one.put(
                "player",
                b.getKey()
                    .toString());
            one.put("name", b.getValue());
            out.add(one);
        }
        return out;
    }

    // region Effects

    void apply(AppEffects.Effect e, SystemUses.Holding h) {
        if (!e.allowed(Use.SETTINGS)) return;
        if (h.player() == null || h.record() == null) {
            e.fail("no_holder");
            return;
        }
        switch (e.name) {
            case "settings.set" -> set(e, h);
            case "settings.block" -> block(e, h);
            case "settings.unblock" -> {
                UUID player = uuid(e.args.get("player"));
                if (player == null) e.invalid("needs a player's UUID");
                else if (!h.manages()) e.fail("denied");
                else {
                    if (h.record()
                        .unblock(player)) changed();
                    e.ok(null);
                }
            }
            default -> e.unknown();
        }
    }

    private void set(AppEffects.Effect e, SystemUses.Holding h) {
        String key = e.args.get("key") instanceof String k ? k : "";
        Object value = e.args.get("value");
        PhoneRecord r = h.record();
        // Switching it on and off is the holder's, whoever they are; the rest is its owner's and their team's.
        if (!key.equals("on") && !h.manages()) {
            e.fail("denied");
            return;
        }
        if (key.equals("video_corner") || key.equals("call_app")) {
            if (!(value instanceof String text)) {
                e.invalid(key + " is text");
                return;
            }
            if (key.equals("call_app")) {
                callApp(e, r, text);
                return;
            }
            if (!r.setVideoCorner(text)) {
                e.invalid("video_corner is one of " + PhoneRecord.CORNERS);
                return;
            }
            changed();
            e.ok(null);
            return;
        }
        if (!(value instanceof Boolean on)) {
            e.invalid(key + " is true or false");
            return;
        }
        switch (key) {
            case "on" -> {
                if (h.stack() == null) {
                    e.fail("no_holder");
                    return;
                }
                ItemCarriedPhone.setOn(h.stack(), on);
                h.player().inventory.markDirty();
                // Now, not at the next second: a phone switched off can't ring or stay in its call.
                carried.refresh(h.player());
            }
            case "saver", "warns" -> {
                if (h.stack() == null) {
                    e.fail("no_holder");
                    return;
                }
                if (key.equals("saver")) ItemCarriedPhone.setSaver(h.stack(), on);
                else ItemCarriedPhone.setWarns(h.stack(), on);
                h.player().inventory.markDirty();
            }
            case "silent" -> r.setSilent(on);
            case "dnd" -> r.setDoNotDisturb(on);
            case "hidden" -> r.setHidden(on);
            case "camera_key" -> r.setCamera(on);
            default -> {
                e.invalid("there's no setting " + key);
                return;
            }
        }
        changed();
        e.ok(null);
    }

    /**
     * A rooted phone's call app is the one a Settings app chose (docs/app-api.md §9.3): an installed app that may use
     * {@code calls}, or none for "". One that's uninstalled or loses {@code calls} is none until it's back. An unrooted
     * phone's is always BeCom's own Phone.
     */
    private void callApp(AppEffects.Effect e, PhoneRecord r, String id) {
        if (!r.rooted()) {
            e.fail("denied");
            return;
        }
        if (!id.isEmpty() && !host.allows(e.number, id, Use.CALLS)) {
            e.fail(host.app(e.number, id) == null ? "no_such_app" : "denied");
            return;
        }
        r.setCallApp(id);
        changed();
        e.ok(null);
    }

    private void block(AppEffects.Effect e, SystemUses.Holding h) {
        if (!h.manages()) {
            e.fail("denied");
            return;
        }
        PhoneRecord r = h.record();
        PhoneRegistry.Blockable target;
        if (e.args.get("number") instanceof Long n) {
            target = phones.registry()
                .contactTarget(
                    h.player()
                        .getUniqueID(),
                    r.number(),
                    calls.reachableFrom(r.number()),
                    (int) (long) n);
        } else {
            UUID player = uuid(e.args.get("player"));
            if (player == null) {
                e.invalid("needs a number or a player's UUID");
                return;
            }
            target = new PhoneRegistry.Blockable(player, nameOf(r, player));
        }
        if (target == null) {
            e.fail("no_such_number");
            return;
        }
        if (!r.block(target.player(), target.name())) {
            e.fail("full");
            return;
        }
        changed();
        e.ok(null);
    }

    /** A player's name, as the phone's calls with them have it, or as the server knew them last. */
    private static String nameOf(PhoneRecord record, UUID player) {
        for (PhoneRecord.HistoryEntry entry : record.history())
            if (player.equals(entry.otherPlayer())) return entry.otherName();
        MinecraftServer server = MinecraftServer.getServer();
        GameProfile profile = server == null ? null
            : server.func_152358_ax()
                .func_152652_a(player);
        return profile == null ? player.toString() : profile.getName();
    }

    private static UUID uuid(Object v) {
        if (!(v instanceof String s)) return null;
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private void changed() {
        phones.registry()
            .changed();
    }

    // endregion

    /** A phone's apps with {@code settings} hear when any of its switches or its blocked list changed. */
    void everySecond(int number, SystemUses.Holding h) {
        if (h.record() == null || !host.anyAllowed(number, Use.SETTINGS)) return;
        List<Object> now = List.of(settingsOf(number, h), h.manages() ? blockedOf(h.record()) : List.of());
        if (seen.changed(number, now)) host.tell(number, Use.SETTINGS, AppHost.message("settings.changed"));
    }

    void forget(int number) {
        seen.forget(number);
    }
}
