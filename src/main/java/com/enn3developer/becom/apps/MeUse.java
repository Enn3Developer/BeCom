package com.enn3developer.becom.apps;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.entity.player.EntityPlayerMP;

import com.enn3developer.becom.api.Use;
import com.enn3developer.becom.item.ItemMePhone;
import com.enn3developer.becom.logic.app.AppTree;
import com.enn3developer.becom.logic.app.PhoneAppData;
import com.enn3developer.becom.logic.app.PhoneApps;
import com.enn3developer.becom.logic.app.Values;
import com.enn3developer.becom.logic.me.MeQuery;
import com.enn3developer.becom.logic.me.MeWatches;
import com.enn3developer.becom.logic.me.MeWhat;
import com.enn3developer.becom.server.MeAccess;

import appeng.api.networking.IGrid;

/**
 * {@code me} (docs/app-api.md §6.6): an ME Phone's network, for its apps. The snapshot says whether it's online, and
 * its effects read and craft through {@link MeService}, as the phone's holder. Its apps hear when it comes online or
 * goes, and their watches are checked every {@code meWatchSeconds} while it's online. A phone that isn't a linked ME
 * Phone is never online, and every effect fails with {@code no_me}.
 */
final class MeUse {

    private static final int MAX_KEY = 64;
    private static final int MAX_ID = 64;
    private static final Set<String> EFFECTS = Set.of(
        "me.items",
        "me.find",
        "me.status",
        "me.plan",
        "me.craft",
        "me.jobs",
        "me.cancel",
        "me.watch",
        "me.unwatch");

    /**
     * How a phone stood with its network when last read: online on {@code network}, the grid AE2 had for it then by
     * its identity, or {@code why} not. Not the grid itself, which a phone put away would keep from AE2 for good.
     */
    private record Read(long tick, String why, String network, int grid) {

        boolean online() {
            return why == null;
        }
    }

    private final MeService me;
    private final AppHost host;
    private final AppClock clock;
    // How each phone stood when last read, for the snapshot, and as its apps last heard of it.
    private final Map<Integer, Read> read = new HashMap<>();
    private final Map<Integer, Read> told = new HashMap<>();

    MeUse(MeService me, AppHost host, AppClock clock) {
        this.me = me;
        this.host = host;
        this.clock = clock;
    }

    /** The phone as a device on its network, while someone holds it and it's a linked ME Phone; else null. */
    static MeService.Device device(SystemUses.Holding h) {
        if (h.player() == null || h.stack() == null
            || !(h.stack()
                .getItem() instanceof ItemMePhone phone))
            return null;
        String key = phone.getEncryptionKey(h.stack());
        if (key.isEmpty()) return null;
        EntityPlayerMP p = h.player();
        return new MeService.Device(key, phone.networkName(h.stack()), p.worldObj, p.posX, p.posY, p.posZ, p, null);
    }

    private MeAccess.Reach reach(MeService.Device d) {
        return d == null ? MeAccess.Reach.NO_ME : me.reach(d);
    }

    /** How the phone stands now, kept for the snapshot. */
    private Read remember(int number, MeService.Device d, MeAccess.Reach reach) {
        Read r = new Read(
            clock.ticks(),
            reach.why(),
            d == null ? "" : d.network(),
            System.identityHashCode(reach.grid()));
        read.put(number, r);
        return r;
    }

    /**
     * Adds whether the phone is online, read at most once a second, and the watches of {@code apps} that may use
     * {@code me}, which their runtimes count against the most an app may have.
     */
    @SuppressWarnings("unchecked")
    void snapshot(int number, Map<Object, Object> s, SystemUses.Holding h, List<PhoneApps.App> apps) {
        Read r = read.get(number);
        if (r == null || clock.ticks() - r.tick() >= AppClock.TICKS_PER_SECOND) {
            MeService.Device d = device(h);
            r = remember(number, d, reach(d));
        }
        Map<Object, Object> m = new LinkedHashMap<>();
        if (r.online()) m.put("network", r.network());
        else m.put("reason", r.why());
        m.put("watches", (long) me.mostWatches());
        s.put("me", m);
        PhoneAppData kept = host.keptIfAny(number);
        Map<Object, Object> entries = (Map<Object, Object>) s.get("apps");
        for (PhoneApps.App app : apps) {
            if (!host.allowed(number, app)
                .contains(Use.ME) || !(entries.get(app.id()) instanceof Map<?, ?>entry)) continue;
            Map<Object, Object> keys = new LinkedHashMap<>();
            long count = 0;
            if (kept != null) {
                for (String key : kept.watches()
                    .keys(app.id())) keys.put(key, true);
                count = kept.watches()
                    .count(app.id());
            }
            Map<Object, Object> watches = new LinkedHashMap<>();
            watches.put("count", count);
            watches.put("keys", keys);
            ((Map<Object, Object>) entry).put("watches", watches);
        }
    }

    void apply(AppEffects.Effect e, SystemUses.Holding h) {
        if (!EFFECTS.contains(e.name)) {
            e.unknown();
            return;
        }
        if (!e.allowed(Use.ME)) return;
        MeService.Device d = device(h);
        if (d == null) {
            e.fail("no_me");
            return;
        }
        // A watch is the host's: it's set offline as well, and checked while online.
        if (e.name.equals("me.watch")) {
            watch(e);
            return;
        }
        if (e.name.equals("me.unwatch")) {
            unwatch(e);
            return;
        }
        MeAccess.Reach reach = reach(d);
        if (reach.grid() == null) {
            e.fail(reach.why());
            return;
        }
        IGrid grid = reach.grid();
        MeService.Owner owner = new MeService.Owner(e.number, e.app);
        switch (e.name) {
            case "me.items" -> items(e, owner, grid);
            case "me.find" -> find(e, owner, grid);
            case "me.status" -> {
                if (read(e, owner)) e.ok(me.status(grid, d.network()));
            }
            case "me.plan" -> plan(e, owner, d, grid);
            case "me.craft" -> craft(e, owner, d, grid);
            case "me.jobs" -> e.ok(Map.of("jobs", Values.sequence(me.jobs(owner, grid))));
            default -> cancel(e, owner, d, grid);
        }
    }

    // region Reading

    /** Takes one of the app's reads; false, and it's told busy, when it has had its two this second. */
    private boolean read(AppEffects.Effect e, MeService.Owner owner) {
        if (me.read(owner)) return true;
        e.fail("busy");
        return false;
    }

    private void items(AppEffects.Effect e, MeService.Owner owner, IGrid grid) {
        MeQuery query;
        try {
            query = MeQuery.of(e.args.get("query"));
        } catch (IllegalArgumentException x) {
            e.invalid(x.getMessage());
            return;
        }
        if (read(e, owner)) e.ok(
            query.apply(me.stock(grid))
                .plain());
    }

    private void find(AppEffects.Effect e, MeService.Owner owner, IGrid grid) {
        MeWhat what = what(e);
        if (what != null && read(e, owner)) e.ok(
            Map.of(
                "entry",
                me.find(grid, what)
                    .plain()));
    }

    /** What the effect names, a thing the game has; null, and it's told invalid, for anything else. */
    private static MeWhat what(AppEffects.Effect e) {
        MeWhat what = e.args.get("what") instanceof String s ? MeWhat.parse(s) : null;
        if (what != null && MeService.exists(what)) return what;
        e.invalid("needs what: an entry's key, or the id of an item or a fluid the game has");
        return null;
    }

    // endregion

    // region Crafting

    private void plan(AppEffects.Effect e, MeService.Owner owner, MeService.Device d, IGrid grid) {
        MeWhat what = what(e);
        if (what == null) return;
        if (!(e.args.get("amount") instanceof Long amount && amount >= 1)) {
            e.invalid("needs an amount: a whole number from 1");
            return;
        }
        int number = e.number;
        String app = e.app;
        Map<Object, Object> result = e.result;
        String why = me.plan(owner, d, grid, what, amount, planned -> {
            if (planned.reason() != null) host.result(number, app, result, "me.plan", planned.reason(), null);
            else host.result(number, app, result, "me.plan", null, Map.of("plan", planned.plan()));
        });
        if (why != null) e.fail(why);
    }

    private void craft(AppEffects.Effect e, MeService.Owner owner, MeService.Device d, IGrid grid) {
        String plan = text(e.args.get("plan"), MAX_ID);
        if (plan == null || plan.isEmpty()) {
            e.invalid("needs a plan's id");
            return;
        }
        int number = e.number;
        String app = e.app;
        MeService.Started started = me.craft(owner, d, grid, plan, ended -> {
            Map<Object, Object> msg = AppHost.message("me.job");
            msg.put("job", ended.job());
            msg.put("state", ended.state());
            msg.put("target", ended.target());
            msg.put("amount", ended.amount());
            host.post(number, app, Use.ME, msg);
        });
        if (started.reason() != null) e.fail(started.reason());
        else e.ok(Map.of("job", started.job()));
    }

    private void cancel(AppEffects.Effect e, MeService.Owner owner, MeService.Device d, IGrid grid) {
        String job = text(e.args.get("job"), MAX_ID);
        if (job == null || job.isEmpty()) {
            e.invalid("needs a job's id");
            return;
        }
        String why = me.cancel(owner, d, grid, job);
        if (why == null) e.ok(null);
        else e.fail(why);
    }

    // endregion

    // region Watches

    private void watch(AppEffects.Effect e) {
        MeWhat what = e.args.get("what") instanceof String s ? MeWhat.parse(s) : null;
        Map<?, ?> limit = e.args.get("limit") instanceof Map<?, ?>l && l.size() == 1 ? l : null;
        boolean below = limit != null && limit.containsKey("below");
        Object n = limit == null ? null : limit.get(below ? "below" : "above");
        Map<Object, Object> msg;
        try {
            msg = AppTree.message(e.args.get("msg"), "its message");
        } catch (AppTree.Invalid x) {
            msg = null;
        }
        String key = e.args.get("key") == null ? null : text(e.args.get("key"), MAX_KEY);
        if (what == null || !MeService.exists(what)
            || !(n instanceof Long amount && amount >= 0)
            || msg == null
            || e.args.get("key") != null && (key == null || key.isEmpty())) {
            e.invalid(
                "needs what, an entry's key or an id; a limit, {below = n} or {above = n}; a message; and a key of"
                    + " up to "
                    + MAX_KEY
                    + " characters");
            return;
        }
        if (host.kept(e.number)
            .watches()
            .set(e.app, key, what.key(), below, amount, msg, me.mostWatches())) host.markDirty();
        else e.fail("busy");
    }

    private void unwatch(AppEffects.Effect e) {
        String key = text(e.args.get("key"), MAX_KEY);
        if (key == null || key.isEmpty()) {
            e.invalid("needs a key of up to " + MAX_KEY + " characters");
            return;
        }
        if (host.kept(e.number)
            .watches()
            .unwatch(e.app, key)) host.markDirty();
    }

    /** The apps with {@code me} whose watches are past their limits hear it, each once. */
    private void checkWatches(int number, IGrid grid) {
        PhoneAppData kept = host.keptIfAny(number);
        if (kept == null || kept.watches()
            .isEmpty()) return;
        boolean fired = false;
        for (String app : kept.watches()
            .apps()) {
            if (!host.allows(number, app, Use.ME)) continue;
            for (MeWatches.Fired f : kept.watches()
                .check(app, what -> me.watched(grid, what))) {
                Map<Object, Object> msg = new LinkedHashMap<>(
                    f.watch()
                        .message());
                msg.put(
                    "entry",
                    f.entry()
                        .plain());
                host.post(number, app, Use.ME, msg);
                fired = true;
            }
        }
        // A watch that re-armed is kept as it was until something else is saved: the next check re-arms it again.
        if (fired) host.markDirty();
    }

    // endregion

    /**
     * A phone's second: its apps with {@code me} hear when it comes online or goes, and every {@code meWatchSeconds}
     * its watches are checked, while it's online.
     */
    void everySecond(int number, SystemUses.Holding h) {
        MeService.Device d = device(h);
        MeAccess.Reach reach = reach(d);
        Read now = remember(number, d, reach);
        Read was = told.put(number, now);
        if (was != null) news(number, was, now);
        if (reach.grid() != null && me.watchesDue()) checkWatches(number, reach.grid());
    }

    /** {@code me.connected} when it came online, or online on another network; {@code me.disconnected} when it went. */
    private void news(int number, Read was, Read now) {
        Map<Object, Object> msg;
        if (now.online()) {
            if (was.online() && was.network()
                .equals(now.network()) && was.grid() == now.grid()) return;
            msg = AppHost.message("me.connected");
            msg.put("network", now.network());
        } else {
            if (!was.online()) return;
            msg = AppHost.message("me.disconnected");
            // Unlinked while held: it's out of its network's reach as much as anything.
            msg.put("reason", "no_power".equals(now.why()) ? "no_power" : "out_of_range");
        }
        host.tell(number, Use.ME, msg);
    }

    /** Forgets an app's plans and jobs: it was uninstalled. */
    void forget(int number, String app) {
        me.forget(new MeService.Owner(number, app));
    }

    void forget(int number) {
        read.remove(number);
        told.remove(number);
        me.forget(number);
    }

    private static String text(Object v, int max) {
        return v instanceof String s && s.length() <= max ? s : null;
    }
}
