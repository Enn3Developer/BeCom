package com.enn3developer.becom.api;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * The system's messages (docs/app-api.md §4.2), typed by their fields, and the results effects send back (§6), one
 * kind per effect. An app handles these; it never declares or sends one.
 *
 * <pre>
 * h.handle(Sys.APP_START, (ctx, state, msg) -&gt; ... msg.data().reason() ...);
 * static final Msg&lt;Confirmed&gt; CLEAR = Msg.on(ID, "clear", Sys.CONFIRMED);   // a phone.confirm's result
 * </pre>
 */
public final class Sys {

    private Sys() {}

    // region System messages

    /** {@code reason}: {@code "install"}, {@code "update"}, {@code "crash"}, {@code "evicted"} or {@code "boot"}. */
    public record AppStart(String reason) {}

    /** {@code notice}: the key of the notification tapped to open the app; null when none was. */
    public record AppOpen(String notice) {}

    /** {@code character}: what the key typed; {@code code}: its LWJGL key code. */
    public record AppKey(String character, int code, boolean shift) {}

    /** {@code effect}: which failed, as {@code "net.send"}. */
    public record AppFailed(String effect, Reason reason) {}

    public record AppAllowed(Use use, boolean on) {}

    /** {@code level}: 0 to 4; {@code name}: {@code "none"} to {@code "max"}. */
    public record PhoneSignal(int level, String name) {}

    public record MeConnected(String network) {}

    /** {@code reason}: {@link Reason#OUT_OF_RANGE} or {@link Reason#NO_POWER}. */
    public record MeDisconnected(Reason reason) {}

    /** A job the app started is {@code state} {@code "done"} or {@code "cancelled"}: {@code amount} of its target. */
    public record MeJob(String job, String state, AppContext.Me.Entry target, long amount) {}

    public record CallsIncoming(int number, String name) {}

    public record CallsKey(boolean sneak) {}

    /** {@code downloading}: the app being downloaded, null for none; {@code progress}: 0 to 1. */
    public record StoreChanged(String downloading, double progress) {}

    public static final Msg<AppStart> APP_START = system("app.start", m -> new AppStart(m.getString("reason")));
    public static final Msg<AppOpen> APP_OPEN = system("app.open", m -> new AppOpen(text(m, "notice")));
    public static final Msg<Void> APP_CLOSE = Msg.system("app.close", null);
    public static final Msg<Void> APP_BACK = Msg.system("app.back", null);
    public static final Msg<AppKey> APP_KEY = system(
        "app.key",
        m -> new AppKey(
            m.getString("char"),
            integer(m, "code"),
            m.get("shift")
                .isBoolean() && m.getBoolean("shift")));
    public static final Msg<AppFailed> APP_FAILED = system(
        "app.failed",
        m -> new AppFailed(m.getString("effect"), reason(m)));
    public static final Msg<AppAllowed> APP_ALLOWED = system("app.allowed", m -> {
        Use use = Use.of(m.getString("use"));
        if (use == null) throw new Value.Mismatch("use: no use is called " + m.getString("use"));
        return new AppAllowed(use, m.getBoolean("on"));
    });
    public static final Msg<PhoneSignal> PHONE_SIGNAL = system(
        "phone.signal",
        m -> new PhoneSignal(integer(m, "level"), m.getString("name")));
    public static final Msg<MeConnected> ME_CONNECTED = system(
        "me.connected",
        m -> new MeConnected(m.getString("network")));
    public static final Msg<MeDisconnected> ME_DISCONNECTED = system(
        "me.disconnected",
        m -> new MeDisconnected(reason(m)));
    public static final Msg<MeJob> ME_JOB = system(
        "me.job",
        m -> new MeJob(m.getString("job"), m.getString("state"), entry(m, "target"), m.getLong("amount")));
    public static final Msg<CallsIncoming> CALLS_INCOMING = system(
        "calls.incoming",
        m -> new CallsIncoming(integer(m, "number"), m.getString("name")));
    public static final Msg<Void> CALLS_CHANGED = Msg.system("calls.changed", null);
    public static final Msg<CallsKey> CALLS_KEY = system("calls.key", m -> new CallsKey(m.getBoolean("sneak")));
    public static final Msg<Void> CONTACTS_CHANGED = Msg.system("contacts.changed", null);
    public static final Msg<Void> HISTORY_CHANGED = Msg.system("history.changed", null);
    public static final Msg<Void> SETTINGS_CHANGED = Msg.system("settings.changed", null);
    public static final Msg<Void> APPS_CHANGED = Msg.system("apps.changed", null);
    public static final Msg<StoreChanged> STORE_CHANGED = system(
        "store.changed",
        m -> new StoreChanged(text(m, "downloading"), m.getDouble("progress")));

    // endregion

    // region Results

    /** An effect's result that adds nothing: {@code phone.notify}'s, {@code phone.call}'s. */
    public record Done(boolean ok, Reason reason) {}

    /** A send's result: {@code ok} means the receiving app's handler took it (docs/app-api.md §5.1). */
    public record Sent(boolean ok, Reason reason) {}

    /** {@code phone.confirm}'s: {@code yes} when the holder said yes. */
    public record Confirmed(boolean ok, Reason reason, boolean yes) {}

    /** {@code phone.look}'s: what the holder looked at, null when it failed. */
    public record Seen(boolean ok, Reason reason, Thing seen) {

        /**
         * A block ({@code kind} {@code "block"}, with its {@code id} and {@code meta}) or a creature ({@code kind}
         * {@code "entity"}, with no id and meta 0), where it is, and how far.
         */
        public record Thing(String kind, String name, String id, int meta, long x, long y, long z, double distance) {}
    }

    /** {@code net.speed}'s: the rate a send would get now, in kilobytes a second, and the route's level. */
    public record Speed(boolean ok, Reason reason, long kbps, int level) {}

    /** {@code net.storeSpeed}'s: the same to the App Store, through {@code mirror}. */
    public record StoreSpeed(boolean ok, Reason reason, long kbps, int level, int mirror) {}

    /** {@code mod.call}'s: what the service answered. */
    public record Answer(boolean ok, Reason reason, Value data) {}

    /**
     * {@code store.query}'s: the page's apps, which page it is from 0 of how many, and how many apps match in all; the
     * app downloading now, null for none, and how far it is, 0 to 1. It fails with {@link Reason#NO_MIRROR} with no
     * App Store in reach.
     */
    public record StorePage(boolean ok, Reason reason, List<StoreApp> apps, int page, int pages, int total,
        String downloading, double progress) {

        /**
         * An app in the store: how many installed it, its size in bytes, the version this phone has (empty for none),
         * what it uses, how many days ago it was published, whether only its author's team sees it, whether the
         * holder reported it, and whether it's a mod's.
         */
        public record StoreApp(String id, String name, String version, String author, String about, long installs,
            long size, String installed, String icon, int accent, List<Use> uses, int days, boolean team,
            boolean reported, boolean mod) {

            /** It as {@code store.query} has it: what keeps one in an app's state. */
            public static final Codec<StoreApp> CODEC = Records.STORE_APP;
        }
    }

    /** {@code me.items}': the page's entries, which page it is from 0 of how many, and how many match in all. */
    public record MeItems(boolean ok, Reason reason, List<AppContext.Me.Entry> items, int page, int pages, int total) {}

    /** {@code me.find}'s: the entry, its amount 0 when the network has none. */
    public record MeFound(boolean ok, Reason reason, AppContext.Me.Entry entry) {}

    /** {@code me.status}': the network's name, power, storage and crafting CPUs. */
    public record MeStatus(boolean ok, Reason reason, String network, AppContext.Me.Power power,
        AppContext.Me.Storage storage, List<AppContext.Me.Cpu> cpus) {}

    /** {@code me.plan}'s: the plan, once AE2 has worked it out. */
    public record MePlanned(boolean ok, Reason reason, AppContext.Me.Plan plan) {}

    /** {@code me.craft}'s: the job it started. */
    public record MeCrafting(boolean ok, Reason reason, String job) {}

    /** {@code me.jobs}': the jobs the app started that still run. */
    public record MeJobs(boolean ok, Reason reason, List<AppContext.Me.Job> jobs) {}

    /** What a {@code me.watch} fires: the entry of what it watches, past its limit. */
    public record MeWatched(AppContext.Me.Entry entry) {}

    public static final Codec<Done> DONE = whole(m -> new Done(ok(m), reason(m)));
    public static final Codec<Sent> SENT = whole(m -> new Sent(ok(m), reason(m)));
    public static final Codec<Confirmed> CONFIRMED = whole(
        m -> new Confirmed(
            ok(m),
            reason(m),
            m.get("yes")
                .isBoolean() && m.getBoolean("yes")));
    public static final Codec<Seen> SEEN = whole(m -> {
        if (!ok(m)) return new Seen(false, reason(m), null);
        Value s = m.get("seen");
        Seen.Thing thing;
        try {
            thing = new Seen.Thing(
                s.getString("kind"),
                s.getString("name"),
                text(s, "id"),
                s.get("meta")
                    .isNil() ? 0 : integer(s, "meta"),
                s.getLong("x"),
                s.getLong("y"),
                s.getLong("z"),
                s.getDouble("distance"));
        } catch (Value.Mismatch e) {
            throw e.at("seen");
        }
        return new Seen(true, null, thing);
    });
    public static final Codec<Speed> SPEED = whole(
        m -> ok(m) ? new Speed(true, null, m.getLong("kbps"), integer(m, "level")) : new Speed(false, reason(m), 0, 0));
    public static final Codec<StoreSpeed> STORE_SPEED = whole(
        m -> ok(m) ? new StoreSpeed(true, null, m.getLong("kbps"), integer(m, "level"), integer(m, "mirror"))
            : new StoreSpeed(false, reason(m), 0, 0, 0));
    public static final Codec<Answer> ANSWER = whole(m -> new Answer(ok(m), reason(m), m.get("data")));
    public static final Codec<StorePage> STORE_PAGE = whole(m -> {
        if (!ok(m)) return new StorePage(false, reason(m), List.of(), 0, 0, 0, null, 0);
        return new StorePage(
            true,
            null,
            list(m, "apps", Records.STORE_APP),
            integer(m, "page"),
            integer(m, "pages"),
            integer(m, "total"),
            text(m, "downloading"),
            m.getDouble("progress"));
    });

    public static final Codec<MeItems> ME_ITEMS = whole(m -> {
        if (!ok(m)) return new MeItems(false, reason(m), List.of(), 0, 0, 0);
        return new MeItems(
            true,
            null,
            list(m, "items", Records.ME_ENTRY),
            integer(m, "page"),
            integer(m, "pages"),
            integer(m, "total"));
    });
    public static final Codec<MeFound> ME_FOUND = whole(
        m -> ok(m) ? new MeFound(true, null, entry(m, "entry")) : new MeFound(false, reason(m), null));
    public static final Codec<MeStatus> ME_STATUS = whole(m -> {
        if (!ok(m)) return new MeStatus(false, reason(m), null, null, null, List.of());
        return new MeStatus(
            true,
            null,
            m.getString("network"),
            field(m, "power", Records.ME_POWER),
            field(m, "storage", Records.ME_STORAGE),
            list(m, "cpus", Records.ME_CPU));
    });
    public static final Codec<MePlanned> ME_PLANNED = whole(
        m -> ok(m) ? new MePlanned(true, null, field(m, "plan", Records.ME_PLAN))
            : new MePlanned(false, reason(m), null));
    public static final Codec<MeCrafting> ME_CRAFTING = whole(
        m -> ok(m) ? new MeCrafting(true, null, m.getString("job")) : new MeCrafting(false, reason(m), null));
    public static final Codec<MeJobs> ME_JOBS = whole(
        m -> ok(m) ? new MeJobs(true, null, list(m, "jobs", Records.ME_JOB)) : new MeJobs(false, reason(m), List.of()));
    public static final Codec<MeWatched> ME_WATCHED = whole(m -> new MeWatched(entry(m, "entry")));

    // endregion

    // region Reading the system's tables

    private static <T> Msg<T> system(String type, Function<Value, T> read) {
        return Msg.system(type, whole(read));
    }

    /** A codec that reads a whole table the system filled in; nothing in an app writes one. */
    private static <T> Codec<T> whole(Function<Value, T> read) {
        return new WholeCodec<>(new Codec<>() {

            @Override
            public Value encode(T value) {
                throw new IllegalArgumentException("the system fills this in: an app doesn't write it");
            }

            @Override
            public T decode(Value value) {
                if (!value.isTable()) throw new Value.Mismatch("a message's table, not " + value.kind());
                return read.apply(value);
            }
        });
    }

    /** A list of uses' words, as a manifest's {@code uses}. */
    static List<Use> uses(Value words) {
        List<Use> uses = new ArrayList<>();
        for (Value word : words.list()) {
            Use use = Use.of(word.asString());
            if (use == null) throw new Value.Mismatch("uses: no use is called " + word.asString());
            uses.add(use);
        }
        return uses;
    }

    private static AppContext.Me.Entry entry(Value m, String name) {
        return field(m, name, Records.ME_ENTRY);
    }

    /** The table's {@code name}, read by {@code codec}: a mismatch says where. */
    private static <T> T field(Value m, String name, Codec<T> codec) {
        try {
            return codec.decode(m.get(name));
        } catch (Value.Mismatch e) {
            throw e.at(name);
        }
    }

    private static <T> List<T> list(Value m, String name, Codec<T> codec) {
        return field(m, name, Codec.list(codec));
    }

    private static boolean ok(Value m) {
        return m.getBoolean("ok");
    }

    /** The table's {@code reason}, a code; null when it has none. */
    private static Reason reason(Value m) {
        if (m.get("reason")
            .isNil()) return null;
        String code = m.getString("reason");
        Reason reason = Reason.of(code);
        if (reason == null) throw new Value.Mismatch("reason: '" + code + "' isn't a reason code");
        return reason;
    }

    private static String text(Value m, String field) {
        return m.get(field)
            .isNil() ? null : m.getString(field);
    }

    private static int integer(Value m, String field) {
        long n = m.getLong(field);
        if (n < Integer.MIN_VALUE || n > Integer.MAX_VALUE)
            throw new Value.Mismatch(field + ": " + n + " is past an int");
        return (int) n;
    }

    // endregion
}
