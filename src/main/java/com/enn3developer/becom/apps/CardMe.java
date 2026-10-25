package com.enn3developer.becom.apps;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import com.enn3developer.becom.logic.app.Values;
import com.enn3developer.becom.logic.me.MeQuery;
import com.enn3developer.becom.logic.me.MeWatches;
import com.enn3developer.becom.logic.me.MeWhat;
import com.enn3developer.becom.server.MeAccess;

import appeng.api.networking.IGrid;

/**
 * An ME card's access to its network (docs/app-api.md §11), what an ME Phone's apps have, through {@link MeService}:
 * reads answered at once, a plan told of by {@code becom_me_plan}, a job's end by {@code becom_me_job}, a watch by
 * {@code becom_me_watch}, and coming into or leaving its network's range by {@code becom_me}. The computer acts, for
 * AE2 security, as the player its card records. Its watches and plans last while it runs.
 */
final class CardMe {

    // Plans worked out and not yet taken: an older one than these is gone.
    private static final int PLANS_KEPT = 8;
    // The app a computer's watches are kept under: it has none of its own.
    private static final String OWN = "";
    private static final int MAX_ID = 64;

    private final BecomCard card;
    private final MeWatches watches = new MeWatches();
    private final Map<Long, MeService.Planned> planned = new LinkedHashMap<>();
    // Plans asked for that AE2 is still working out.
    private final Set<Long> planning = new HashSet<>();
    private long requests;
    // Whether it was online as the program last heard, null before it first did.
    private Boolean told;

    CardMe(BecomCard card) {
        this.card = card;
    }

    /** The computer as a device on the card's network; null for a card that isn't a linked ME card. */
    private MeService.Device device() {
        if (!card.me() || card.meKey()
            .isEmpty()) return null;
        return new MeService.Device(
            card.meKey(),
            card.meName(),
            card.world(),
            card.x(),
            card.y(),
            card.z(),
            null,
            card.mePlayer());
    }

    private MeService.Owner owner() {
        return new MeService.Owner(card.number(), null);
    }

    /** How the computer stands with its network. */
    private MeAccess.Reach reach(MeService me) {
        MeService.Device d = device();
        return d == null ? MeAccess.Reach.NO_ME : me.reach(d);
    }

    Object[] online(MeService me) {
        MeAccess.Reach reach = reach(me);
        return reach.grid() != null ? new Object[] { true, card.meName() } : new Object[] { false, reach.why() };
    }

    // region Reading

    /** A read: what {@code read} answers of the grid, while the computer is online and has a read left. */
    private Object[] read(MeService me, Function<IGrid, Object> read) {
        MeAccess.Reach reach = reach(me);
        if (reach.grid() == null) return new Object[] { null, reach.why() };
        if (!me.read(owner())) return new Object[] { null, "busy" };
        return new Object[] { OcValues.to(read.apply(reach.grid())) };
    }

    Object[] items(MeService me, Object query) {
        MeQuery q;
        try {
            q = MeQuery.of(whole(OcValues.from(query)));
        } catch (IllegalArgumentException e) {
            return new Object[] { null, "invalid", e.getMessage() };
        }
        return read(
            me,
            grid -> q.apply(me.stock(grid))
                .plain());
    }

    Object[] find(MeService me, String what) {
        MeWhat w = MeWhat.parse(what);
        if (w == null || !MeService.exists(w))
            return new Object[] { null, "invalid", "what is an entry's key, or the id of an item or a fluid" };
        return read(
            me,
            grid -> me.find(grid, w)
                .plain());
    }

    Object[] status(MeService me) {
        return read(me, grid -> me.status(grid, card.meName()));
    }

    // endregion

    // region Crafting

    Object[] plan(MeService me, String what, long amount) {
        MeWhat w = MeWhat.parse(what);
        if (w == null || !MeService.exists(w) || amount < 1) return new Object[] { null, "invalid",
            "what is an entry's key or an item's or a fluid's id, and the amount a whole number from 1" };
        MeAccess.Reach reach = reach(me);
        if (reach.grid() == null) return new Object[] { null, reach.why() };
        long request = ++requests;
        String why = me.plan(owner(), device(), reach.grid(), w, amount, done -> {
            planning.remove(request);
            planned.put(request, done);
            while (planned.size() > PLANS_KEPT) planned.remove(
                planned.keySet()
                    .iterator()
                    .next());
            card.signal("becom_me_plan", request, done.reason() == null, done.reason());
        });
        if (why != null) return new Object[] { null, why };
        planning.add(request);
        return new Object[] { request };
    }

    /** The plan request {@code request} asked for, once it's ready; taking it is the last of it. */
    Object[] planResult(long request) {
        MeService.Planned done = planned.remove(request);
        if (done == null) return new Object[] { null, planning.contains(request) ? "busy" : "nothing" };
        return done.reason() == null ? new Object[] { OcValues.to(done.plan()) } : new Object[] { null, done.reason() };
    }

    Object[] craft(MeService me, String plan) {
        if (plan == null || plan.isEmpty() || plan.length() > MAX_ID)
            return new Object[] { null, "invalid", "a plan's id" };
        MeAccess.Reach reach = reach(me);
        if (reach.grid() == null) return new Object[] { null, reach.why() };
        MeService.Started started = me.craft(
            owner(),
            device(),
            reach.grid(),
            plan,
            ended -> card.signal("becom_me_job", ended.job(), ended.state()));
        return started.reason() == null ? new Object[] { started.job() } : new Object[] { null, started.reason() };
    }

    Object[] jobs(MeService me) {
        MeAccess.Reach reach = reach(me);
        if (reach.grid() == null) return new Object[] { null, reach.why() };
        return new Object[] { OcValues.to(Values.sequence(me.jobs(owner(), reach.grid()))) };
    }

    Object[] cancel(MeService me, String job) {
        MeAccess.Reach reach = reach(me);
        if (reach.grid() == null) return new Object[] { null, reach.why() };
        String why = me.cancel(owner(), device(), reach.grid(), job);
        return why == null ? new Object[] { true } : new Object[] { null, why };
    }

    // endregion

    // region Watches

    Object[] watch(MeService me, String what, Object limit, String key) {
        if (device() == null) return new Object[] { null, "no_me" };
        MeWhat w = MeWhat.parse(what);
        Map<?, ?> l = whole(OcValues.from(limit)) instanceof Map<?, ?>m && m.size() == 1 ? m : null;
        boolean below = l != null && l.containsKey("below");
        Object n = l == null ? null : l.get(below ? "below" : "above");
        if (w == null || !MeService.exists(w)
            || !(n instanceof Long amount && amount >= 0)
            || key == null
            || key.isEmpty()
            || key.length() > MAX_ID)
            return new Object[] { null, "invalid",
                "what is an entry's key or an id, the limit {below = n} or {above = n}, and the key 1 to " + MAX_ID
                    + " characters" };
        if (!watches.set(OWN, key, w.key(), below, amount, Map.of(), me.mostWatches()))
            return new Object[] { null, "busy" };
        return new Object[] { true };
    }

    Object[] unwatch(String key) {
        return new Object[] { watches.unwatch(OWN, key) };
    }

    // endregion

    /**
     * The computer's second: its program hears when it comes into its network's range or leaves it, and every
     * {@code meWatchSeconds} its watches are checked, while it's online.
     */
    void everySecond(MeService me) {
        MeAccess.Reach now = reach(me);
        Boolean was = told;
        told = now.grid() != null;
        if (was != null && !was.equals(told)) card.signal("becom_me", told, now.why());
        if (now.grid() == null || watches.isEmpty() || !me.watchesDue()) return;
        for (MeWatches.Fired f : watches.check(OWN, what -> me.watched(now.grid(), what))) card.signal(
            "becom_me_watch",
            f.watch()
                .key(),
            f.entry()
                .amount());
    }

    /** The computer stopped: its plans and jobs are forgotten, and craft on unheard. */
    void gone(MeService me) {
        if (card.number() > 0) me.forget(owner());
    }

    /** A table OC handed over, its whole numbers as integers: OC may hand a Lua integer over as a float. */
    private static Object whole(Object v) {
        if (v instanceof Double d && !d.isInfinite() && d == Math.rint(d)) return (long) (double) d;
        if (!(v instanceof Map<?, ?>table)) return v;
        Map<Object, Object> out = new LinkedHashMap<>();
        for (Map.Entry<?, ?> e : table.entrySet()) out.put(e.getKey(), whole(e.getValue()));
        return out;
    }
}
