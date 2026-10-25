package com.enn3developer.becom.apps;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayerMP;

import com.enn3developer.becom.api.Service;
import com.enn3developer.becom.api.Use;
import com.enn3developer.becom.logic.Tunables;
import com.enn3developer.becom.logic.app.AppLogs;
import com.enn3developer.becom.logic.app.AppTree;
import com.enn3developer.becom.logic.app.Inbox;
import com.enn3developer.becom.logic.app.Values;
import com.enn3developer.becom.logic.app.java.JavaApps;
import com.enn3developer.becom.logic.call.CallBook;
import com.enn3developer.becom.server.CallService;

/**
 * What apps' effects do (docs/app-api.md §6), as the host runs them from a round's outbox: each checked against what
 * the app may use now, and answered with its result message, or {@code app.failed} when it failed and named none. A
 * runtime that checked its app's arguments already sends nothing malformed; what is malformed anyway is answered
 * {@code invalid}, so nothing fails silently.
 */
final class AppEffects {

    // The longest a timer.after waits: thirty days.
    private static final double MAX_SECONDS = 30 * 24 * 3600;
    private static final int MAX_KEY = 64;

    private final Tunables t;
    private final CallService calls;
    private final DataNet net;
    private final AppClock clock;
    private final AppHost host;
    private final Services services;
    private final JavaApps registry;
    private final SystemUses system;
    private StoreService store;

    AppEffects(Tunables t, CallService calls, DataNet net, AppClock clock, AppHost host, Services services,
        JavaApps registry, SystemUses system) {
        this.t = t;
        this.calls = calls;
        this.net = net;
        this.clock = clock;
        this.host = host;
        this.services = services;
        this.registry = registry;
        this.system = system;
    }

    void setStore(StoreService store) {
        this.store = store;
    }

    /** Runs one effect of phone {@code number}'s app {@code app}. */
    void apply(int number, String app, Map<?, ?> e) {
        String name = e.get("effect") instanceof String s ? s : "?";
        Map<Object, Object> result = null;
        if (e.get("result") != null) {
            try {
                result = AppTree.message(e.get("result"), "its result");
            } catch (AppTree.Invalid x) {
                host.log(number, app, AppLogs.Level.WARN, name + ": " + x.getMessage());
                return;
            }
        }
        Effect effect = new Effect(number, app, name, e, result);
        switch (name) {
            case "net.send" -> netSend(effect);
            case "net.speed" -> netSpeed(effect);
            case "net.storeSpeed" -> storeSpeed(effect);
            case "phone.notify" -> notify(effect);
            case "phone.clear" -> host.clearNotices(number, app, text(e.get("key"), MAX_KEY));
            case "phone.send" -> phoneSend(effect);
            case "phone.call" -> call(effect);
            case "phone.look" -> look(effect);
            case "phone.confirm" -> confirm(effect);
            case "timer.after" -> after(effect);
            case "timer.cancel" -> {
                String key = text(e.get("key"), MAX_KEY);
                if (key != null && host.kept(number)
                    .timers()
                    .cancel(app, key)) host.markDirty();
            }
            case "mod.call" -> modCall(effect);
            default -> {
                // No phone is a linked ME Phone until ME's step: me is never online.
                if (name.startsWith("me.")) effect.fail("no_me");
                else if (!system.apply(effect)) effect.unknown();
            }
        }
    }

    /** One effect as it runs: whose it is, its arguments, and the message its result goes back in. */
    final class Effect {

        final int number;
        final String app;
        final String name;
        final Map<?, ?> args;
        final Map<Object, Object> result;

        Effect(int number, String app, String name, Map<?, ?> args, Map<Object, Object> result) {
            this.number = number;
            this.app = app;
            this.name = name;
            this.args = args;
            this.result = result;
        }

        boolean allowed(Use use) {
            if (host.allows(number, app, use)) return true;
            fail("denied");
            return false;
        }

        boolean onScreen() {
            if (app.equals(host.foreground(number))) return true;
            fail("not_foreground");
            return false;
        }

        void ok(Map<String, Object> extra) {
            host.result(number, app, result, name, null, extra);
        }

        void fail(String reason) {
            host.result(number, app, result, name, reason, null);
        }

        /** Arguments a runtime should have refused: the app's log says what, and it's answered invalid. */
        void invalid(String why) {
            host.log(number, app, AppLogs.Level.WARN, name + ": " + why);
            fail("invalid");
        }

        /** No effect has its name: a runtime lets none through, so it's only logged. */
        void unknown() {
            host.log(number, app, AppLogs.Level.WARN, "there's no effect " + name);
        }
    }

    // region net

    private void netSend(Effect e) {
        if (!e.allowed(Use.NET)) return;
        int to = number(e.args.get("to"));
        String name = message(e.args.get("name"));
        byte[] data = encoded(e.args.get("data"));
        if (to < 0 || name == null || data == null) {
            e.invalid("needs a number or an address, a message name and plain data");
            return;
        }
        long ack = host.openAck(e.number, e.app, e.result, e.name);
        String reason = net.send(e.number, e.app, to, name, data, ack);
        if (reason == null) return;
        host.closeAck(ack);
        e.fail(reason);
    }

    private void netSpeed(Effect e) {
        if (!e.allowed(Use.NET)) return;
        int to = number(e.args.get("to"));
        if (to < 0) {
            e.invalid("needs a number or an address");
            return;
        }
        DataNet.Speed speed = net.speed(e.number, to);
        if (speed.reason() != null) e.fail(speed.reason());
        else e.ok(
            Map.of(
                "kbps",
                (long) speed.kbps(),
                "level",
                (long) speed.level()
                    .ordinal()));
    }

    private void storeSpeed(Effect e) {
        if (!e.allowed(Use.NET)) return;
        StoreService.Reach reach = store == null ? null : store.reach(e.number);
        if (reach == null) {
            e.fail("no_mirror");
            return;
        }
        e.ok(
            Map.of(
                "kbps",
                (long) reach.rate(),
                "level",
                (long) reach.level()
                    .ordinal(),
                "mirror",
                (long) reach.mirror()));
    }

    // endregion

    // region phone

    private void notify(Effect e) {
        if (!e.allowed(Use.NOTIFY)) return;
        String key = text(e.args.get("key"), MAX_KEY);
        String title = text(e.args.get("title"), Integer.MAX_VALUE);
        String text = e.args.get("text") == null ? "" : text(e.args.get("text"), Integer.MAX_VALUE);
        if (key == null || key.isEmpty() || title == null || text == null) {
            e.invalid("needs a key of 1 to " + MAX_KEY + " characters, a title and a text");
            return;
        }
        host.notify(e.number, e.app, key, AppTree.clip(title, AppTree.MAX_TEXT), AppTree.clip(text, AppTree.MAX_TEXT));
        e.ok(null);
    }

    /** To an app on the same phone: its inbox.phone, with its verdict next round (docs/app-api.md §5). */
    private void phoneSend(Effect e) {
        String name = message(e.args.get("name"));
        byte[] data = encoded(e.args.get("data"));
        if (name == null || data == null || data.length > t.appMessageKB() * 1024) {
            e.invalid("needs a message name and plain data of at most " + t.appMessageKB() + " KB");
            return;
        }
        String target = name.substring(0, name.indexOf('.'));
        if (host.app(e.number, target) == null) {
            e.fail("no_such_app");
            return;
        }
        Map<Object, Object> from = new LinkedHashMap<>();
        from.put("number", (long) e.number);
        from.put("kind", "phone");
        from.put("app", e.app);
        Map<Object, Object> msg = new LinkedHashMap<>();
        msg.put("type", name);
        msg.put("from", from);
        msg.put("data", new Values.Raw(data));
        long ack = host.openAck(e.number, e.app, e.result, e.name);
        host.enqueue(e.number, target, Inbox.PHONE, msg, ack, true, null);
    }

    /**
     * The app on screen calls a number. Only the app the holder is looking at may dial, and never while the phone is
     * in a call, where a dial would add someone to it unheard.
     */
    private void call(Effect e) {
        if (!e.allowed(Use.CALL) || !e.onScreen()) return;
        int to = number(e.args.get("number"));
        if (to < 0) {
            e.invalid("needs a number");
            return;
        }
        if (calls.book()
            .callOfPhone(e.number) != null) {
            e.fail("in_call");
            return;
        }
        EntityPlayerMP holder = host.holderOf(e.number);
        if (holder == null) {
            e.fail("no_holder");
            return;
        }
        CallBook.DialResult dialled = calls.dialCarried(holder, e.number, to);
        if (dialled == CallBook.DialResult.RINGING) e.ok(null);
        else e.fail(dialled == CallBook.DialResult.BUSY ? "busy" : "unreachable");
    }

    /** What the app on screen sees through the phone's camera: the block or the creature the holder looks at. */
    private void look(Effect e) {
        if (!e.allowed(Use.CAMERA) || !e.onScreen()) return;
        EntityPlayerMP holder = host.holderOf(e.number);
        Map<String, Object> seen = holder == null ? null : PhoneCamera.look(holder);
        if (seen == null) e.fail("nothing");
        else e.ok(Map.of("seen", seen));
    }

    private void confirm(Effect e) {
        if (!e.onScreen()) return;
        String title = text(e.args.get("title"), Integer.MAX_VALUE);
        String text = e.args.get("text") == null ? "" : text(e.args.get("text"), Integer.MAX_VALUE);
        if (title == null || text == null) {
            e.invalid("needs a title and a text");
            return;
        }
        if (!host.ask(
            e.number,
            e.app,
            AppTree.clip(title, AppTree.MAX_TEXT),
            AppTree.clip(text, AppTree.MAX_TEXT),
            e.result)) e.fail("busy");
    }

    // endregion

    // region timer

    /** A {@code timer.after}, kept by the host: it fires on time, waking the phone for an app with background. */
    private void after(Effect e) {
        double seconds = e.args.get("seconds") instanceof Number n ? n.doubleValue() : Double.NaN;
        String key = e.args.get("key") == null ? null : text(e.args.get("key"), MAX_KEY);
        Map<Object, Object> msg;
        try {
            msg = AppTree.message(e.args.get("msg"), "its message");
        } catch (AppTree.Invalid x) {
            msg = null;
        }
        if (!(seconds > 0 && seconds <= MAX_SECONDS) || msg == null || e.args.get("key") != null && key == null) {
            e.invalid("needs seconds up to 30 days, a message, and a key of up to " + MAX_KEY + " characters");
            return;
        }
        long due = clock.worldTime() + Math.max(1, (long) Math.ceil(seconds * AppClock.TICKS_PER_SECOND));
        if (host.kept(e.number)
            .timers()
            .set(e.app, key, due, msg)) host.markDirty();
        else e.fail("busy");
    }

    // endregion

    // region mod

    /** A mod's service, run on the server thread a tick or so from now; a name nobody registered is unhandled. */
    private void modCall(Effect e) {
        String name = e.args.get("name") instanceof String s && JavaApps.serviceName(s) ? s : null;
        if (name == null) {
            e.invalid("needs a service's name");
            return;
        }
        Service service = registry.service(name);
        if (service == null) e.fail("unhandled");
        else if (!services.call(e.number, e.app, name, service, e.args.get("data"), e.result)) e.fail("busy");
    }

    // endregion

    // region Arguments

    /** A number, or an address's: -1 for anything else. */
    private static int number(Object v) {
        if (v instanceof Map<?, ?>address) v = address.get("number");
        if (v instanceof Long l && l >= 0 && l <= Integer.MAX_VALUE) return (int) (long) l;
        return -1;
    }

    /** A message name an app may send to, or null. */
    private static String message(Object v) {
        return v instanceof String name && AppTree.badMessage(name) == null ? name : null;
    }

    private static String text(Object v, int max) {
        return v instanceof String s && s.length() <= max ? s : null;
    }

    private static byte[] encoded(Object data) {
        try {
            return Values.encode(data);
        } catch (Values.Malformed e) {
            return null;
        }
    }

    // endregion
}
