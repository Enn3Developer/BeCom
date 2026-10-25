package com.enn3developer.becom.logic.app.java;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import com.enn3developer.becom.api.AppContext;
import com.enn3developer.becom.api.Msg;
import com.enn3developer.becom.api.Reason;
import com.enn3developer.becom.api.Result;
import com.enn3developer.becom.api.Sys;
import com.enn3developer.becom.api.Value;
import com.enn3developer.becom.logic.app.AppTree;

/**
 * What one handler call of a Java app may do (docs/app-api.md §6): its effects go in the round's outbox as the records
 * BeCom OS writes (lib/api.lua), its queries answer from the round's snapshot, and misuse throws at the app's line,
 * with lib/api.lua's words. It's good only during that call, on the thread that runs it.
 */
final class RoundContext implements AppContext {

    private static final int MAX_KEY = 64;
    private static final int MAX_LINE = 512;
    private static final double EVERY_FLOOR = 0.25;
    private static final double MAX_AFTER = 30 * 24 * 3600;
    private static final Pattern FILE = Pattern.compile("[A-Za-z0-9_.-]+");

    private final JavaRound round;
    private final boolean back;
    private final Thread owner = Thread.currentThread();
    private boolean live = true;

    private final Net net = new NetImpl();
    private final Phone phone = new PhoneImpl();
    private final Timer timer = new TimerImpl();
    private final Storage storage = new StorageImpl();
    private final Log log = new LogImpl();
    private final Me me = () -> Result.fail(Reason.NO_ME);
    private final Mod mod = new ModImpl();
    private final SystemCalls system = new SystemCalls(this);

    RoundContext(JavaRound round, boolean back) {
        this.round = round;
        this.back = back;
    }

    /** The handler it was passed to returned: it's of no use from now on. */
    void expire() {
        live = false;
    }

    void check() {
        if (!live || Thread.currentThread() != owner) throw new IllegalStateException(
            "a context works only during the handler it was passed to, on its round's worker");
    }

    @Override
    public Net net() {
        check();
        return net;
    }

    @Override
    public Phone phone() {
        check();
        return phone;
    }

    @Override
    public Timer timer() {
        check();
        return timer;
    }

    @Override
    public Storage storage() {
        check();
        return storage;
    }

    @Override
    public Log log() {
        check();
        return log;
    }

    @Override
    public Me me() {
        check();
        return me;
    }

    @Override
    public Mod mod() {
        check();
        return mod;
    }

    @Override
    public Contacts contacts() {
        check();
        return system.contacts;
    }

    @Override
    public History history() {
        check();
        return system.history;
    }

    @Override
    public Calls calls() {
        check();
        return system.calls;
    }

    @Override
    public Settings settings() {
        check();
        return system.settings;
    }

    @Override
    public Apps apps() {
        check();
        return system.apps;
    }

    @Override
    public Store store() {
        check();
        return system.store;
    }

    JavaRound round() {
        return round;
    }

    // region The checks lib/api.lua makes

    Map<Object, Object> record(String effect) {
        Map<Object, Object> r = new LinkedHashMap<>();
        r.put("effect", effect);
        return r;
    }

    /** Data as it's sent: encoded now, so what's sent is what was passed, and no bigger than a message may be. */
    private Object data(Value v, String what) {
        Value value = v == null ? Value.NIL : v;
        int length = value.bytes().length;
        long limit = snapshot("limits").getLong("message");
        if (length > limit)
            throw new IllegalArgumentException(what + ": its data is " + length + " bytes; the most is " + limit);
        return value.plain();
    }

    /** One of the app's own messages, as an effect's result or a timer's: it must have a handler. */
    private void own(Msg<?> msg, String what) {
        if (msg == null) throw new IllegalArgumentException(what + " needs a message");
        msg.requireOwn(what);
        String bad = AppTree.badMessage(msg.type());
        if (bad != null) throw new IllegalArgumentException(what + ": " + bad);
        if (!round.app()
            .handles(msg.type())) throw new IllegalArgumentException(what + ": there's no handler on." + msg.type());
    }

    Object result(Msg<?> msg, String what) {
        if (msg == null) return null;
        own(msg, what);
        return msg.message()
            .plain();
    }

    Object required(Msg<?> msg, String what) {
        if (msg == null) throw new IllegalArgumentException(what + " needs a result message");
        return result(msg, what);
    }

    /** Another app's message, in the tree the effect sends to. */
    private String target(Msg<?> msg, Msg.Tree tree, String what) {
        if (msg == null) throw new IllegalArgumentException(what + " needs the message it sends");
        if (msg.tree() != tree) throw new IllegalArgumentException(
            what + " sends to an app's inbox." + tree.word() + ": " + msg.type() + " isn't one of its messages");
        return msg.type();
    }

    private static String key(String key, String what, boolean optional) {
        if (key == null && optional) return null;
        if (key == null || key.isEmpty() || key.length() > MAX_KEY) throw new IllegalArgumentException(
            what + ": a key is text of 1 to "
                + MAX_KEY
                + " characters, not "
                + (key == null ? "nil" : "'" + key + "'"));
        return key;
    }

    static long atLeastZero(int n, String what) {
        if (n < 0) throw new IllegalArgumentException(what + ": a number is 0 or more, not " + n);
        return n;
    }

    /** {@code d} in seconds, as a Lua app gives them: an integer when whole. */
    private static Object seconds(Duration d, String what) {
        if (d == null || d.isNegative() || d.isZero())
            throw new IllegalArgumentException(what + ": the time is above 0, not " + d);
        if (d.getNano() == 0) return d.getSeconds();
        return d.toNanos() / 1e9;
    }

    private static double asDouble(Object seconds) {
        return seconds instanceof Long l ? l : (Double) seconds;
    }

    Value snapshot(String field) {
        return Value.of(
            round.input()
                .snapshot()
                .get(field));
    }

    // endregion

    // region net

    private final class NetImpl implements Net {

        @Override
        public <T> void send(int to, Msg<T> target, T data) {
            send(to, target, data, null);
        }

        @Override
        public <T> void send(int to, Msg<T> target, T data, Msg<Sys.Sent> result) {
            check();
            String name = target(target, Msg.Tree.REMOTE, "net.send");
            Map<Object, Object> r = record("net.send");
            r.put("to", atLeastZero(to, "net.send"));
            r.put("name", name);
            r.put("data", data(sent(target, data, "net.send"), "net.send"));
            r.put("result", result(result, "net.send"));
            round.effect(r);
        }

        @Override
        public void send(int to, Msg<Void> target) {
            send(to, target, null, null);
        }

        @Override
        public void send(int to, Msg<Void> target, Msg<Sys.Sent> result) {
            send(to, target, null, result);
        }

        @Override
        public void speed(int to, Msg<Sys.Speed> result) {
            check();
            Map<Object, Object> r = record("net.speed");
            r.put("to", atLeastZero(to, "net.speed"));
            r.put("result", required(result, "net.speed"));
            round.effect(r);
        }

        @Override
        public void storeSpeed(Msg<Sys.StoreSpeed> result) {
            check();
            Map<Object, Object> r = record("net.storeSpeed");
            r.put("result", required(result, "net.storeSpeed"));
            round.effect(r);
        }
    }

    /** What a send's message carries, as its codec writes it; nil for a message that carries nothing. */
    private static <T> Value sent(Msg<T> target, T data, String what) {
        if (!target.carries()) return Value.NIL;
        try {
            return target.message(data)
                .get("data");
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(what + ": " + e.getMessage(), e);
        }
    }

    // endregion

    // region phone

    private final class PhoneImpl implements Phone {

        @Override
        public void notify(String key, String title, String text) {
            notify(key, title, text, null);
        }

        @Override
        public void notify(String key, String title, String text, Msg<Sys.Done> result) {
            check();
            Map<Object, Object> r = record("phone.notify");
            r.put("key", key(key, "phone.notify", false));
            if (title == null) throw new IllegalArgumentException("phone.notify: the title is text, not nil");
            r.put("title", title);
            r.put("text", text == null ? "" : text);
            r.put("result", result(result, "phone.notify"));
            round.effect(r);
        }

        @Override
        public void clear() {
            check();
            round.effect(record("phone.clear"));
        }

        @Override
        public void clear(String key) {
            check();
            Map<Object, Object> r = record("phone.clear");
            r.put("key", key(key, "phone.clear", false));
            round.effect(r);
        }

        @Override
        public <T> void send(Msg<T> target, T data) {
            send(target, data, null);
        }

        @Override
        public <T> void send(Msg<T> target, T data, Msg<Sys.Sent> result) {
            check();
            String name = target(target, Msg.Tree.PHONE, "phone.send");
            Map<Object, Object> r = record("phone.send");
            r.put("name", name);
            r.put("data", data(sent(target, data, "phone.send"), "phone.send"));
            r.put("result", result(result, "phone.send"));
            round.effect(r);
        }

        @Override
        public void send(Msg<Void> target) {
            send(target, null, null);
        }

        @Override
        public void send(Msg<Void> target, Msg<Sys.Sent> result) {
            send(target, null, result);
        }

        @Override
        public void call(int number) {
            call(number, null);
        }

        @Override
        public void call(int number, Msg<Sys.Done> result) {
            check();
            Map<Object, Object> r = record("phone.call");
            r.put("number", atLeastZero(number, "phone.call"));
            r.put("result", result(result, "phone.call"));
            round.effect(r);
        }

        @Override
        public void look(Msg<Sys.Seen> result) {
            check();
            Map<Object, Object> r = record("phone.look");
            r.put("result", required(result, "phone.look"));
            round.effect(r);
        }

        @Override
        public void confirm(String title, String text, Msg<Sys.Confirmed> result) {
            check();
            if (title == null) throw new IllegalArgumentException("phone.confirm: the title is text, not nil");
            Map<Object, Object> r = record("phone.confirm");
            r.put("title", title);
            r.put("text", text == null ? "" : text);
            r.put("result", required(result, "phone.confirm"));
            round.effect(r);
        }

        @Override
        public void consume() {
            check();
            if (!back) throw new IllegalStateException("phone.consume() works only in an app.back handler");
            round.consumed = true;
        }

        @Override
        public int number() {
            check();
            return (int) Value.of(
                round.input()
                    .snapshot()
                    .get("number"))
                .asLong();
        }

        @Override
        public Signal signal() {
            check();
            Value signal = snapshot("signal");
            return Signal.CODEC.decode(signal);
        }

        @Override
        public Radio radio() {
            check();
            return system.radio();
        }

        @Override
        public long time() {
            check();
            return Value.of(
                round.input()
                    .snapshot()
                    .get("time"))
                .asLong();
        }

        @Override
        public boolean foreground() {
            check();
            return round.shown();
        }

        @Override
        public boolean rooted() {
            check();
            return Boolean.TRUE.equals(
                round.input()
                    .snapshot()
                    .get("rooted"));
        }

        @Override
        public Limits limits() {
            check();
            Value limits = snapshot("limits");
            return new Limits(
                (int) limits.getLong("message"),
                (int) limits.getLong("text"),
                (int) limits.getLong("digits"));
        }

        @Override
        public List<Notice> notices() {
            check();
            List<Notice> out = new ArrayList<>();
            for (Value n : Value.of(
                round.entry()
                    .get("notices"))
                .list())
                out.add(new Notice(n.getString("key"), n.getString("title"), n.getString("text"), n.getLong("time")));
            return out;
        }
    }

    // endregion

    // region timer

    private final class TimerImpl implements Timer {

        @Override
        public void after(Duration delay, Msg<Void> msg) {
            after(delay, msg, null, null);
        }

        @Override
        public void after(Duration delay, Msg<Void> msg, String key) {
            after(delay, msg, null, key);
        }

        @Override
        public <T> void after(Duration delay, Msg<T> msg, T data) {
            after(delay, msg, data, null);
        }

        @Override
        public <T> void after(Duration delay, Msg<T> msg, T data, String key) {
            check();
            Object seconds = seconds(delay, "timer.after");
            if (asDouble(seconds) > MAX_AFTER)
                throw new IllegalArgumentException("timer.after: at most 30 days, not " + delay);
            String k = key(key, "timer.after", true);
            Object fired = fired(msg, data, "timer.after");
            if (k != null) round.input()
                .everies()
                .cancel(k);
            Map<Object, Object> r = record("timer.after");
            r.put("seconds", seconds);
            r.put("msg", fired);
            r.put("key", k);
            round.effect(r);
        }

        @Override
        public void every(Duration period, Msg<Void> msg) {
            every(period, msg, null, null);
        }

        @Override
        public void every(Duration period, Msg<Void> msg, String key) {
            every(period, msg, null, key);
        }

        @Override
        public <T> void every(Duration period, Msg<T> msg, T data) {
            every(period, msg, data, null);
        }

        @Override
        public <T> void every(Duration period, Msg<T> msg, T data, String key) {
            check();
            double seconds = Math.max(EVERY_FLOOR, asDouble(seconds(period, "timer.every")));
            String k = key(key, "timer.every", true);
            Object fired = fired(msg, data, "timer.every");
            // One key names one timer, whichever kind: an after with this key goes.
            if (k != null) {
                Map<Object, Object> r = record("timer.cancel");
                r.put("key", k);
                round.effect(r);
            }
            @SuppressWarnings("unchecked")
            Map<Object, Object> table = (Map<Object, Object>) fired;
            round.input()
                .everies()
                .set(
                    k,
                    seconds,
                    table,
                    round.input()
                        .now());
        }

        @Override
        public void cancel(String key) {
            check();
            String k = key(key, "timer.cancel", false);
            round.input()
                .everies()
                .cancel(k);
            Map<Object, Object> r = record("timer.cancel");
            r.put("key", k);
            round.effect(r);
        }
    }

    /** A timer's message: the app's own, handled, carrying its data in {@code data}. */
    private <T> Object fired(Msg<T> msg, T data, String what) {
        own(msg, what);
        return (msg.carries() ? msg.message(data) : msg.message()).plain();
    }

    // endregion

    // region storage

    private final class StorageImpl implements Storage {

        private boolean denied() {
            return !round.uses("storage");
        }

        private String name(String name, String what) {
            if (name == null || name.length() > MAX_KEY
                || !FILE.matcher(name)
                    .matches()
                || name.chars()
                    .allMatch(c -> c == '.'))
                throw new IllegalArgumentException(
                    what + ": '" + name + "' isn't a file name: up to " + MAX_KEY + " letters, digits, _, - and .");
            return name;
        }

        private AppFiles files() {
            return round.input()
                .files();
        }

        private String app() {
            return round.app()
                .id();
        }

        @Override
        public Result<Value> read(String name) {
            check();
            name(name, "storage.read");
            if (denied()) return Result.fail(Reason.DENIED);
            byte[] bytes;
            try {
                bytes = files().read(app(), name);
            } catch (IOException e) {
                throw new UncheckedIOException("storage: can't read " + name, e);
            }
            if (bytes == null) return Result.ok(Value.NIL);
            try {
                return Result.ok(Value.fromBytes(bytes));
            } catch (Value.Mismatch e) {
                throw new IllegalStateException("storage: " + name + " is damaged: " + e.getMessage(), e);
            }
        }

        @Override
        public Result<Void> write(String name, Value value) {
            check();
            name(name, "storage.write");
            if (denied()) return Result.fail(Reason.DENIED);
            byte[] bytes = (value == null ? Value.NIL : value).bytes();
            if (bytes.length - files().size(app(), name) > files().free()) return Result.fail(Reason.FULL);
            try {
                files().write(app(), name, bytes);
            } catch (IOException e) {
                throw new UncheckedIOException("storage: can't write " + name, e);
            }
            return Result.ok(null);
        }

        @Override
        public Result<Void> remove(String name) {
            check();
            name(name, "storage.remove");
            if (denied()) return Result.fail(Reason.DENIED);
            try {
                files().remove(app(), name);
            } catch (IOException e) {
                throw new UncheckedIOException("storage: can't remove " + name, e);
            }
            return Result.ok(null);
        }

        @Override
        public Result<List<String>> list() {
            check();
            if (denied()) return Result.fail(Reason.DENIED);
            try {
                List<String> names = new ArrayList<>(files().list(app()));
                names.sort(null);
                return Result.ok(List.copyOf(names));
            } catch (IOException e) {
                throw new UncheckedIOException("storage: can't list the app's files", e);
            }
        }

        @Override
        public Result<Space> used() {
            check();
            if (denied()) return Result.fail(Reason.DENIED);
            return Result.ok(new Space(files().used(app()), files().free()));
        }
    }

    // endregion

    // region log

    private final class LogImpl implements Log {

        private void line(String level, String format, Object[] args) {
            check();
            String line = format(format, args);
            if (line.length() > MAX_LINE) line = line.substring(0, MAX_LINE);
            round.log(level, line);
        }

        @Override
        public void debug(String format, Object... args) {
            line("debug", format, args);
        }

        @Override
        public void info(String format, Object... args) {
            line("info", format, args);
        }

        @Override
        public void warn(String format, Object... args) {
            line("warn", format, args);
        }

        @Override
        public void error(String format, Object... args) {
            line("error", format, args);
        }
    }

    /** {@code format} with its {@code {}}s filled in by {@code args}, in order, as SLF4J does. */
    static String format(String format, Object[] args) {
        String f = String.valueOf(format);
        StringBuilder out = new StringBuilder(f.length());
        int arg = 0, at = 0;
        while (true) {
            int hole = f.indexOf("{}", at);
            if (hole < 0 || args == null || arg >= args.length) break;
            out.append(f, at, hole)
                .append(args[arg++]);
            at = hole + 2;
        }
        return out.append(f, at, f.length())
            .toString();
    }

    // endregion

    // region mod

    private final class ModImpl implements Mod {

        @Override
        public void call(String service, Value data) {
            call(service, data, null);
        }

        @Override
        public void call(String service, Value data, Msg<Sys.Answer> result) {
            check();
            if (!JavaApps.serviceName(service)) throw new IllegalArgumentException(
                "mod.call: '" + service + "' isn't a service name, like examplemod.reactor");
            Map<Object, Object> r = record("mod.call");
            r.put("name", service);
            r.put("data", data(data, "mod.call"));
            r.put("result", result(result, "mod.call"));
            round.effect(r);
        }
    }

    // endregion
}
