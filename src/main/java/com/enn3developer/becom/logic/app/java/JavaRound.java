package com.enn3developer.becom.logic.app.java;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.enn3developer.becom.api.Address;
import com.enn3developer.becom.api.Handler;
import com.enn3developer.becom.api.Hud;
import com.enn3developer.becom.api.Message;
import com.enn3developer.becom.api.Msg;
import com.enn3developer.becom.api.Page;
import com.enn3developer.becom.api.Value;
import com.enn3developer.becom.logic.app.AppTree;
import com.enn3developer.becom.logic.app.Everies;
import com.enn3developer.becom.logic.app.Values;

/**
 * One round of a Java app on one phone (docs/app-api.md §10.2): the messages the host hands it go to its handlers in
 * order, then its surfaces draw if its state changed, and what it did is its outbox, in the shape BeCom OS's rounds
 * have, so the host applies both runtimes' alike. The rules are BeCom OS's (lib/kernel.lua), one for one, and the
 * conformance suite holds the two to it. Pure: the host's world is behind the inbox, the outbox and {@link AppFiles}.
 */
public final class JavaRound {

    /** System messages that tell an app nothing worth cold-starting it for. */
    private static final Set<String> LAZY = Set.of("app.allowed", "phone.signal", "app.close");
    // A crash's traceback: its first line and the frames under it, as the host shows a Lua app's.
    private static final int TRACE_FRAMES = 7;

    /**
     * What a round takes. {@code state} is the app's state as the host saved it, encoded; null when it cold-starts, and
     * the snapshot's {@code start} says why, when the host knows. {@code shown} is whether the app was told it's on
     * screen; {@code fire}, whether its due {@code timer.every}s fire, by {@code now}, in the runtime's seconds.
     * {@code stateCap} is the most bytes its state may encode to.
     */
    public record Input(Map<?, ?> snapshot, List<Map<?, ?>> messages, byte[] state, boolean shown, Everies everies,
        double now, boolean fire, AppFiles files, int stateCap) {}

    /**
     * What a round gives back: its outbox, in BeCom OS's shape; the state to save, encoded, or null when it didn't
     * change; whether it crashed, so its next round cold-starts; whether it's on screen as it was told; and how many
     * messages it handled, its surfaces included, which the app pays for.
     */
    public record Output(Map<Object, Object> outbox, byte[] state, boolean crashed, boolean shown, int handled) {}

    private final JavaApp app;
    private final Input in;
    private final Map<?, ?> entry;
    private final Map<Object, Object> views = new LinkedHashMap<>();
    private final Map<Object, Object> huds = new LinkedHashMap<>();
    final List<Object> effects = new ArrayList<>();
    private final List<Object> logs = new ArrayList<>();
    private final List<Object> crashes = new ArrayList<>();
    private final List<Object> verdicts = new ArrayList<>();
    private final List<Object> started = new ArrayList<>();
    boolean consumed;
    // The keys of the app's me.watches and how many it has, as this round's handlers left them; null until one asks.
    private Set<String> watchKeys;
    private int watches;
    private StateTable state;
    private boolean crashed;
    private boolean shown;
    private boolean changed;
    private int handled;

    private JavaRound(JavaApp app, Input in) {
        this.app = app;
        this.in = in;
        Object apps = in.snapshot()
            .get("apps");
        this.entry = apps instanceof Map<?, ?>m && m.get(app.id()) instanceof Map<?, ?>e ? e : null;
        this.shown = in.shown();
        if (in.state() != null && Values.decode(in.state()) instanceof Map<?, ?>saved)
            state = new StateTable(new LinkedHashMap<>(saved));
    }

    /** Runs one round of {@code app}, on the calling thread, which its contexts are bound to. */
    public static Output run(JavaApp app, Input in) {
        JavaRound round = new JavaRound(app, in);
        round.messages();
        Map<Object, Object> outbox = round.outbox();
        byte[] saved = round.crashed || round.state == null || !round.changed ? null
            : Values.encode(round.state.table());
        return new Output(outbox, saved, round.crashed, round.shown, round.handled);
    }

    // region Delivering

    private void messages() {
        for (Map<?, ?> m : in.messages()) deliver(m);
        // The host says it's off screen, and the app wasn't told.
        Object foreground = in.snapshot()
            .get("foreground");
        if (shown && !app.id()
            .equals(foreground)) deliver(Map.of("app", app.id(), "tree", "on", "msg", Map.of("type", "app.close")));
        if (in.fire() && shown && state != null && !crashed) {
            for (Map<Object, Object> msg : in.everies()
                .due(in.now())) {
                if (crashed || state == null) break;
                JavaApp.Entry handler = app.find(Msg.Tree.ON, String.valueOf(msg.get("type")));
                if (handler != null) handle(handler, msg, false, false);
            }
        }
        surfaces();
    }

    private void verdict(Map<?, ?> m, String verdict) {
        if (m.get("ack") instanceof Long ack) verdicts.add(Lua.table("ack", ack, "verdict", verdict));
    }

    private void deliver(Map<?, ?> m) {
        if (entry == null) {
            verdict(m, "no_such_app");
            return;
        }
        Map<?, ?> msg = m.get("msg") instanceof Map<?, ?>t ? t : null;
        if (msg == null || !(msg.get("type") instanceof String type)) {
            verdict(m, "unhandled");
            return;
        }
        Msg.Tree tree = tree(m.get("tree"));
        boolean on = tree == Msg.Tree.ON;
        if (on && type.equals("app.close")) {
            if (!shown) return;
            shown = false;
        }
        if (on && type.equals("app.open")) shown = true;
        if (tree == Msg.Tree.REMOTE && !uses("net")) {
            verdict(m, "refused");
            return;
        }
        if (crashed) {
            verdict(m, "crashed");
            return;
        }
        if (state == null) {
            if (on && LAZY.contains(type)) return;
            if (!coldStart()) {
                verdict(m, "crashed");
                return;
            }
        }
        if (on && type.equals("app.open")) state.touch();
        JavaApp.Entry handler = tree == null ? null : app.find(tree, type);
        if (handler != null) {
            boolean back = on && type.equals("app.back");
            Boolean ok = handle(handler, msg, back, !on);
            if (ok == null) {
                // Its data didn't fit: a sender hears so, and the app's own message is dropped as one with no handler.
                verdict(m, "bad_data");
                if (on) failed(m, "bad_data");
            } else {
                verdict(m, ok ? "ok" : "crashed");
            }
            return;
        }
        if (!on) {
            verdict(m, "unhandled");
            return;
        }
        // A system message nobody handles is ignored; an app's own one is one its new version no longer has.
        if (AppTree.RESERVED.contains(type.substring(0, Math.max(0, type.indexOf('.'))))) return;
        log("warn", "dropped " + type + ": no handler");
        failed(m, "unhandled");
    }

    /** A timer's firing nobody handles still comes back, as {@code app.failed}. */
    private void failed(Map<?, ?> m, String reason) {
        if (!(m.get("effect") instanceof String effect)) return;
        JavaApp.Entry failed = app.find(Msg.Tree.ON, "app.failed");
        if (failed != null && !crashed)
            handle(failed, Lua.table("type", "app.failed", "effect", effect, "reason", reason), false, false);
    }

    /** The app starts afresh: state {}, then {@code app.start}, with why. False when that crashed it. */
    private boolean coldStart() {
        state = new StateTable(new LinkedHashMap<>());
        changed = true;
        in.everies()
            .clear();
        String reason = "boot";
        if (entry.get("start") instanceof String start) {
            reason = start;
            started.add(app.id());
        }
        JavaApp.Entry start = app.find(Msg.Tree.ON, "app.start");
        if (start == null) return true;
        Boolean ok = handle(start, Lua.table("type", "app.start", "reason", reason), false, false);
        if (ok == null) crash(new IllegalStateException("app.start's fields don't read"));
        return ok == Boolean.TRUE;
    }

    private static Msg.Tree tree(Object word) {
        if ("on".equals(word)) return Msg.Tree.ON;
        if ("phone".equals(word)) return Msg.Tree.PHONE;
        if ("remote".equals(word)) return Msg.Tree.REMOTE;
        return null;
    }

    // endregion

    // region Running the app's code

    /**
     * Runs a handler on {@code msg}: true when it returned, false when it crashed the app, null when the message's
     * data doesn't fit its declaration, and it never ran.
     */
    private Boolean handle(JavaApp.Entry entry, Map<?, ?> msg, boolean back, boolean inbox) {
        Value table = Value.of(msg);
        Object data;
        try {
            data = entry.msg()
                .decode(table);
        } catch (Value.Mismatch e) {
            log("warn", "dropped " + table.getString("type") + ": its data doesn't fit: " + e.getMessage());
            return null;
        }
        Address from = inbox ? address(table.get("from")) : null;
        Message<Object> message = new Received<>(table.getString("type"), data, from);
        handled++;
        state.begin(true);
        long writes = state.writes();
        RoundContext ctx = new RoundContext(this, back);
        try {
            call(entry.handler(), ctx, message);
        } catch (Throwable e) {
            fatal(e);
            ctx.expire();
            state.finish();
            crash(e);
            return false;
        }
        ctx.expire();
        state.finish();
        if (state.writes() != writes) {
            changed = true;
            int size = Values.encode(state.table()).length;
            if (size > in.stateCap()) {
                crash(new IllegalStateException("state is " + size + " bytes; the most is " + in.stateCap()));
                return false;
            }
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    private <T> void call(Handler<T> handler, RoundContext ctx, Message<?> message) throws Exception {
        handler.handle(ctx, state.view(), (Message<T>) message);
    }

    private record Received<T> (String type, T data, Address from) implements Message<T> {}

    private static Address address(Value from) {
        if (!from.isTable()) return null;
        Address.Kind kind = "computer".equals(
            from.get("kind")
                .isString() ? from.getString("kind") : "") ? Address.Kind.COMPUTER : Address.Kind.PHONE;
        String app = from.get("app")
            .isString() ? from.getString("app") : null;
        return new Address((int) from.getLong("number"), kind, app);
    }

    /** What the JVM can't go on from isn't the app's crash: the server hears of it. */
    private static void fatal(Throwable e) {
        if (e instanceof VirtualMachineError && !(e instanceof StackOverflowError)) throw (VirtualMachineError) e;
    }

    private void crash(Throwable e) {
        StringBuilder trace = new StringBuilder(
            e.getClass()
                .getSimpleName());
        if (e.getMessage() != null) trace.append(": ")
            .append(e.getMessage());
        StackTraceElement[] frames = e.getStackTrace();
        for (int i = 0; i < Math.min(frames.length, TRACE_FRAMES); i++) trace.append("\n\tat ")
            .append(frames[i]);
        crashes.add(Lua.table("app", app.id(), "trace", trace.toString()));
        if (app.hud()) huds.put(app.id(), false);
        crashed = true;
        state = null;
        in.everies()
            .clear();
    }

    // endregion

    // region Drawing

    private void surfaces() {
        if (state == null || !state.dirty()) return;
        state.clean();
        if (shown) view();
        if (state != null && app.hud() && uses("hud")) hud();
    }

    private void view() {
        state.begin(false);
        Page page;
        try {
            page = app.app()
                .view(state.view());
            if (page == null) throw new IllegalStateException("view returned null, not a page");
        } catch (Throwable e) {
            fatal(e);
            state.finish();
            crash(e);
            return;
        }
        state.finish();
        handled++;
        Object tree = page.toValue()
            .plain();
        String missing = unhandled(tree);
        if (missing != null) {
            crash(
                new IllegalStateException(
                    "view: a widget sends " + missing + ", and there's no handler on." + missing));
            return;
        }
        views.put(app.id(), tree);
    }

    private void hud() {
        state.begin(false);
        Hud hud;
        try {
            hud = app.app()
                .hud(state.view());
        } catch (Throwable e) {
            fatal(e);
            state.finish();
            crash(e);
            return;
        }
        state.finish();
        Value panels = hud == null ? Value.NIL : hud.toValue();
        huds.put(app.id(), panels.isNil() ? false : panels.plain());
    }

    /** The first message the tree's widgets send that the app doesn't handle, or null: lib/ui.lua's walk. */
    private String unhandled(Object w) {
        if (!(w instanceof Map<?, ?>t)) return null;
        List<Object> sent = new ArrayList<>();
        if (t.get("on") instanceof String || t.get("on") instanceof Map<?, ?>) sent.add(t.get("on"));
        if (t.get("action") instanceof Map<?, ?>action && action.get("on") != null) sent.add(action.get("on"));
        for (Object item : Values.list(t.get("menu")))
            if (item instanceof Map<?, ?>i && i.get("on") != null) sent.add(i.get("on"));
        for (Object m : sent) {
            Object name = m instanceof Map<?, ?>table ? table.get("type") : m;
            if (name instanceof String s && !app.handles(s)) return s;
        }
        for (Object child : Values.list(t)) {
            String name = unhandled(child);
            if (name != null) return name;
        }
        for (Object child : Values.list(t.get("foot"))) {
            String name = unhandled(child);
            if (name != null) return name;
        }
        return null;
    }

    // endregion

    // region What the context reaches

    JavaApp app() {
        return app;
    }

    Input input() {
        return in;
    }

    boolean shown() {
        return shown;
    }

    /** Whether the app may use {@code word} now, as the snapshot says. */
    boolean uses(String word) {
        return entry != null && entry.get("uses") instanceof Map<?, ?>uses && Boolean.TRUE.equals(uses.get(word));
    }

    Map<?, ?> entry() {
        return entry;
    }

    /** The most watches the app may have. */
    int mostWatches() {
        return in.snapshot()
            .get("me") instanceof Map<?, ?>me && me.get("watches") instanceof Long most ? (int) (long) most : 0;
    }

    /**
     * Counts a watch the app sets, under {@code key} or none: a key it has replaces its watch. False when it would be
     * one past {@link #mostWatches()}. One the app may not set at all the host answers.
     */
    boolean watch(String key) {
        if (!uses("me")) return true;
        watched();
        if (key != null && watchKeys.contains(key)) return true;
        if (watches >= mostWatches()) return false;
        watches++;
        if (key != null) watchKeys.add(key);
        return true;
    }

    void unwatch(String key) {
        watched();
        if (watchKeys.remove(key)) watches--;
    }

    /** The app's watches as the snapshot has them, the first time a handler asks. */
    private void watched() {
        if (watchKeys != null) return;
        watchKeys = new HashSet<>();
        if (entry != null && entry.get("watches") instanceof Map<?, ?>w) {
            if (w.get("count") instanceof Long count) watches = (int) (long) count;
            if (w.get("keys") instanceof Map<?, ?>keys)
                for (Object key : keys.keySet()) if (key instanceof String k) watchKeys.add(k);
        }
    }

    /** An effect, as BeCom OS records it: what it left out isn't in it. */
    void effect(Map<Object, Object> record) {
        record.values()
            .removeIf(java.util.Objects::isNull);
        record.put("app", app.id());
        effects.add(record);
    }

    void log(String level, String text) {
        logs.add(Lua.table("app", app.id(), "level", level, "text", text));
    }

    // endregion

    private Map<Object, Object> outbox() {
        Map<Object, Object> out = new LinkedHashMap<>();
        out.put("views", views);
        out.put("huds", huds);
        out.put("effects", Values.sequence(effects));
        out.put("logs", Values.sequence(logs));
        out.put("crashes", Values.sequence(crashes));
        out.put("verdicts", Values.sequence(verdicts));
        out.put("started", Values.sequence(started));
        if (consumed) out.put("consumed", true);
        return out;
    }

    /** Tables as Lua writes them: keys and values in pairs. */
    static final class Lua {

        private Lua() {}

        static Map<Object, Object> table(Object... keysAndValues) {
            Map<Object, Object> t = new LinkedHashMap<>();
            for (int i = 0; i < keysAndValues.length; i += 2)
                if (keysAndValues[i + 1] != null) t.put(keysAndValues[i], keysAndValues[i + 1]);
            return t;
        }
    }
}
