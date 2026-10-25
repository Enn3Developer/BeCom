package com.enn3developer.becom.api;

import java.time.Duration;
import java.util.List;

/**
 * What a handler may do (docs/app-api.md §6): effects, which queue and return at once, their results coming back as
 * messages, and queries, which answer from the round's snapshot. Signatures mirror Lua's one for one.
 * <p>
 * A context is valid only during the handler call it was passed to, on that round's worker: kept for later, or used
 * from another thread, it throws {@code IllegalStateException}. Misuse throws {@code IllegalArgumentException} at the
 * call: a result message nobody handles, data too big or not plain, a bad name.
 */
public interface AppContext {

    Net net();

    Phone phone();

    Timer timer();

    Storage storage();

    Log log();

    Me me();

    Mod mod();

    Contacts contacts();

    History history();

    Calls calls();

    Settings settings();

    Apps apps();

    Store store();

    /** Over the network (docs/app-api.md §6.1); it needs {@code net}. */
    interface Net {

        /** Sends {@code data} to app {@code target}'s {@code inbox.remote} on phone or computer {@code to}. */
        <T> void send(int to, Msg<T> target, T data);

        /** The same, with {@code result} back once the receiver's verdict is in. */
        <T> void send(int to, Msg<T> target, T data, Msg<Sys.Sent> result);

        void send(int to, Msg<Void> target);

        void send(int to, Msg<Void> target, Msg<Sys.Sent> result);

        /** How fast data would go to {@code to} now. */
        void speed(int to, Msg<Sys.Speed> result);

        /** How fast a download from the App Store would go now. */
        void storeSpeed(Msg<Sys.StoreSpeed> result);
    }

    /** The phone the app runs on (docs/app-api.md §6.2). */
    interface Phone {

        /** Posts or replaces notification {@code key} (docs/app-api.md §8.7); it needs {@code notify}. */
        void notify(String key, String title, String text);

        void notify(String key, String title, String text, Msg<Sys.Done> result);

        /** Takes back all of the app's notifications. */
        void clear();

        void clear(String key);

        /** Sends {@code data} to app {@code target}'s {@code inbox.phone} on this phone. */
        <T> void send(Msg<T> target, T data);

        <T> void send(Msg<T> target, T data, Msg<Sys.Sent> result);

        void send(Msg<Void> target);

        void send(Msg<Void> target, Msg<Sys.Sent> result);

        /** Calls {@code number}, while the app is on screen; it needs {@code call}. */
        void call(int number);

        void call(int number, Msg<Sys.Done> result);

        /** What the holder looks at, while the app is on screen; it needs {@code camera}. */
        void look(Msg<Sys.Seen> result);

        /** A yes or no put to the holder over the app, while it's on screen. */
        void confirm(String title, String text, Msg<Sys.Confirmed> result);

        /** Keeps the app open: only in an {@code app.back} handler (docs/app-api.md §4.4). */
        void consume();

        int number();

        Signal signal();

        /**
         * The Signal Analyzer's reading for the phone's band where its holder is, and what its service comes through.
         */
        Radio radio();

        /** The world's time in ticks, as of this round. */
        long time();

        /** Whether this app is on screen. */
        boolean foreground();

        /** Whether this phone is rooted (docs/app-api.md §7.1). */
        boolean rooted();

        Limits limits();

        /** This app's unread notifications, oldest first. */
        List<Notice> notices();
    }

    /** Timers (docs/app-api.md §6.4): one key names one timer, of either kind; setting a key again replaces it. */
    interface Timer {

        /** Sends {@code msg} once, after {@code delay}: up to 30 days, kept by the host through sleeps and starts. */
        void after(Duration delay, Msg<Void> msg);

        void after(Duration delay, Msg<Void> msg, String key);

        <T> void after(Duration delay, Msg<T> msg, T data);

        <T> void after(Duration delay, Msg<T> msg, T data, String key);

        /** Sends {@code msg} every {@code period}, at least a quarter second, while the app is on screen. */
        void every(Duration period, Msg<Void> msg);

        void every(Duration period, Msg<Void> msg, String key);

        <T> void every(Duration period, Msg<T> msg, T data);

        <T> void every(Duration period, Msg<T> msg, T data, String key);

        void cancel(String key);
    }

    /** The app's files on the phone (docs/app-api.md §6.5), plain data each; it needs {@code storage}. */
    interface Storage {

        /** The file's value; nil when there's no such file. */
        Result<Value> read(String name);

        /** Fails with {@link Reason#FULL} when the phone hasn't room for it. */
        Result<Void> write(String name, Value value);

        Result<Void> remove(String name);

        /** The app's files' names, sorted. */
        Result<List<String>> list();

        Result<Space> used();
    }

    /**
     * The app's log (docs/app-api.md §6.3): {@code format}'s {@code {}}s are {@code args} in order, as SLF4J writes
     * them.
     */
    interface Log {

        void debug(String format, Object... args);

        void info(String format, Object... args);

        void warn(String format, Object... args);

        void error(String format, Object... args);
    }

    /**
     * The AE2 network an ME Phone is linked to (docs/app-api.md §6.6), for reading and crafting; it needs {@code me}.
     * A {@code what} is an entry's {@link Entry#key() key}, or an id: {@code "minecraft:iron_ingot"},
     * {@code "gregtech:gt.metaitem.01:11305"}, {@code "fluid:water"}. Each app may have one plan in flight and two
     * reads a second; past that they're {@link Reason#BUSY}.
     */
    interface Me {

        /**
         * The network's name while the phone is in its range; else why not: {@link Reason#NO_ME} on a phone that
         * isn't a linked ME Phone, {@link Reason#OUT_OF_RANGE}, {@link Reason#NO_POWER} or {@link Reason#DENIED}.
         */
        Result<String> online();

        /** A page of the network's stock. */
        void items(Query query, Msg<Sys.MeItems> result);

        /** The entry of {@code what}: its amount 0 when the network has none. */
        void find(String what, Msg<Sys.MeFound> result);

        /** The network's power, storage and crafting CPUs. */
        void status(Msg<Sys.MeStatus> result);

        /** Asks AE2 for a plan to craft {@code amount} of {@code what}; it comes once AE2 has worked it out. */
        void plan(String what, long amount, Msg<Sys.MePlanned> result);

        /** Starts plan {@code plan}, a {@link Plan#id()}, on a free CPU big enough for it. */
        void craft(String plan, Msg<Sys.MeCrafting> result);

        /** The jobs this app started that still run. */
        void jobs(Msg<Sys.MeJobs> result);

        /** Cancels job {@code job}, one this app started. */
        void cancel(String job);

        void cancel(String job, Msg<Sys.Done> result);

        /**
         * Sends {@code msg}, with the entry of {@code what}, once its amount is past {@code limit}, and again only
         * after it was back: checked every {@code meWatchSeconds} while the phone is connected, through sleep and
         * cold starts. Past {@code meWatches} watches it throws.
         */
        void watch(String what, Limit limit, Msg<Sys.MeWatched> msg);

        /** The same, under {@code key}: setting a key again replaces its watch. */
        void watch(String what, Limit limit, Msg<Sys.MeWatched> msg, String key);

        void unwatch(String key);

        /**
         * A thing in the network: {@code kind} {@code "item"} or {@code "fluid"}; {@code id} {@code "modid:name"},
         * or {@code "fluid:<name>"}; {@code amount} a count, or mB. {@code key} names it apart from the items that
         * differ from it only by NBT.
         */
        record Entry(String key, String kind, String id, int meta, String name, long amount, boolean craftable) {

            /** It as a Lua app has it: what keeps one in an app's state. */
            public static final Codec<Entry> CODEC = Records.ME_ENTRY;
        }

        /**
         * What {@link #items} asks for, every field null for its default: of {@code kind} {@code "item"} or
         * {@code "fluid"}, or both; whose names have {@code search} in them, whatever case; craftable or not, or
         * either; {@code sort} {@code "amount"}, the most first, or {@code "name"}; its {@code page}th page from 0,
         * of {@code perPage} entries, at most 64.
         */
        record Query(String kind, String search, Boolean craftable, String sort, Integer page, Integer perPage) {

            /** Everything, the most first. */
            public static final Query ALL = new Query(null, null, null, null, null, null);

            public Query kind(String kind) {
                return new Query(kind, search, craftable, sort, page, perPage);
            }

            public Query search(String search) {
                return new Query(kind, search, craftable, sort, page, perPage);
            }

            public Query craftable(Boolean craftable) {
                return new Query(kind, search, craftable, sort, page, perPage);
            }

            public Query sort(String sort) {
                return new Query(kind, search, craftable, sort, page, perPage);
            }

            public Query page(Integer page) {
                return new Query(kind, search, craftable, sort, page, perPage);
            }

            public Query perPage(Integer perPage) {
                return new Query(kind, search, craftable, sort, page, perPage);
            }
        }

        /** Where a watch fires: {@code below} {@code amount}, or above it. */
        record Limit(boolean below, long amount) {

            public static Limit below(long amount) {
                return new Limit(true, amount);
            }

            public static Limit above(long amount) {
                return new Limit(false, amount);
            }
        }

        /** So much of an entry: what a plan takes from the network, or misses. */
        record Amount(Entry entry, long amount) {

            /** It as a Lua app has it: what keeps one in an app's state. */
            public static final Codec<Amount> CODEC = Records.ME_AMOUNT;
        }

        /**
         * A crafting plan: {@code amount} of {@code target}, the CPU {@code bytes} it takes, what it takes from the
         * network, and what's {@code missing} for it, without which it can't be started.
         */
        record Plan(String id, Entry target, long amount, long bytes, List<Amount> missing, List<Amount> uses) {

            /** It as a Lua app has it: what keeps one in an app's state. */
            public static final Codec<Plan> CODEC = Records.ME_PLAN;
        }

        /** A job the app started, still running: {@code progress} 0 to 1. */
        record Job(String job, Entry target, long amount, double progress) {

            /** It as a Lua app has it: what keeps one in an app's state. */
            public static final Codec<Job> CODEC = Records.ME_JOB;
        }

        /** The network's power, in AE: what it holds, the most it holds, and what it draws a tick. */
        record Power(double stored, double max, double usage) {

            /** It as a Lua app has it: what keeps one in an app's state. */
            public static final Codec<Power> CODEC = Records.ME_POWER;
        }

        /** The bytes and the types its storage cells hold, of the most they hold. */
        record Cells(long bytesUsed, long bytesTotal, long typesUsed, long typesTotal) {

            /** It as a Lua app has it: what keeps one in an app's state. */
            public static final Codec<Cells> CODEC = Records.ME_CELLS;
        }

        record Storage(Cells items, Cells fluids) {

            /** It as a Lua app has it: what keeps one in an app's state. */
            public static final Codec<Storage> CODEC = Records.ME_STORAGE;
        }

        /** A crafting CPU: whether it's on a job, its bytes and its co-processors. */
        record Cpu(String name, boolean busy, long bytes, int coProcessors) {

            /** It as a Lua app has it: what keeps one in an app's state. */
            public static final Codec<Cpu> CODEC = Records.ME_CPU;
        }
    }

    /** Mods' services (docs/app-api.md §6.7). */
    interface Mod {

        /** Calls service {@code service} with {@code data}; only a failure comes back, as {@code app.failed}. */
        void call(String service, Value data);

        void call(String service, Value data, Msg<Sys.Answer> result);
    }

    /** The holder's contacts (docs/app-api.md §6.8): the phones in reach; it needs {@code contacts}. */
    interface Contacts {

        /** They're {@link Reason#DENIED} while the holder may not see this phone's own. */
        Result<List<Contact>> list();
    }

    /** The phone's calls (docs/app-api.md §6.8), for its owner and their team; it needs {@code history}. */
    interface History {

        /** The newest first. */
        Result<List<CallRecord>> list();

        /** Marks its missed calls seen. */
        void seen();

        void seen(Msg<Sys.Done> result);
    }

    /** The phone's call (docs/app-api.md §6.8, §9.3); it needs {@code calls}, a root use. */
    interface Calls {

        /** The call, null while there's none. */
        Result<CurrentCall> current();

        /** Answers the call ringing. */
        void answer();

        void answer(Msg<Sys.Done> result);

        /** Turns down the call ringing. */
        void decline();

        void decline(Msg<Sys.Done> result);

        void hangUp();

        void hangUp(Msg<Sys.Done> result);

        /** Calls {@code number}, on screen or not, unlike {@code phone.call}; a video call on a phone with a camera. */
        void dial(int number, boolean video);

        void dial(int number, boolean video, Msg<Sys.Done> result);

        /** Calls {@code number} into the call. */
        void add(int number);

        void add(int number, Msg<Sys.Done> result);

        /** Switches the holder's cameras in the call. */
        void cameras(boolean front, boolean rear);

        void cameras(boolean front, boolean rear, Msg<Sys.Done> result);
    }

    /** The phone's switches and its blocked list (docs/app-api.md §6.8); it needs {@code settings}, a root use. */
    interface Settings {

        Result<PhoneSettings> get();

        /**
         * Sets one of {@link PhoneSettings}' switches by its Lua name: {@code "on"}, {@code "silent"}, {@code "dnd"},
         * {@code "hidden"}, {@code "saver"}, {@code "warns"} or {@code "camera_key"}.
         */
        void set(String key, boolean on);

        void set(String key, boolean on, Msg<Sys.Done> result);

        /** Sets {@code "video_corner"} or {@code "call_app"}. */
        void set(String key, String value);

        void set(String key, String value, Msg<Sys.Done> result);

        /** {@link Reason#DENIED} while the holder isn't the phone's owner or of their team, who alone change it. */
        Result<List<Blocked>> blocked();

        /** Blocks the owner of phone {@code number}, a contact. */
        void block(int number);

        void block(int number, Msg<Sys.Done> result);

        /** Blocks a player by their UUID, as a call's {@link CallRecord#player()} names them. */
        void block(String player);

        void block(String player, Msg<Sys.Done> result);

        void unblock(String player);

        void unblock(String player, Msg<Sys.Done> result);
    }

    /** The phone's other apps (docs/app-api.md §6.8); it needs {@code apps}, a root use. */
    interface Apps {

        /** In install order; {@link Reason#DENIED} while the holder isn't the phone's owner or of their team. */
        Result<List<AppInfo>> list();

        /** Switches app {@code id}'s {@code use} on or off, as its holder would. */
        void allow(String id, Use use, boolean on);

        void allow(String id, Use use, boolean on, Msg<Sys.Done> result);

        void background(String id, boolean on);

        void background(String id, boolean on, Msg<Sys.Done> result);

        void uninstall(String id);

        void uninstall(String id, Msg<Sys.Done> result);

        /** App {@code id}'s log, oldest first; {@link Reason#DENIED} as {@link #list()} is. */
        Result<List<LogLine>> log(String id);

        Result<Battery> battery();
    }

    /** The App Store (docs/app-api.md §6.8); it needs {@code store}, a root use. */
    interface Store {

        /**
         * A page of the store: {@code tab} {@code "popular"}, {@code "new"} or {@code "installed"}, the apps whose
         * name,
         * author or description has {@code text}, its {@code page}th page from 0.
         */
        void query(String tab, String text, int page, Msg<Sys.StorePage> result);

        /** Downloads and installs app {@code id}, or its update, through the holder's prompt. */
        void install(String id);

        void install(String id, Msg<Sys.Done> result);

        /** Reports app {@code id} to the server's operators: {@code why} in a line. */
        void report(String id, String why);

        void report(String id, String why, Msg<Sys.Done> result);
    }

    /** The phone's signal: {@code level} 0 to 4, {@code name} {@code "none"} to {@code "max"}. */
    record Signal(int level, String name) {

        /** It as the snapshot and a Lua app have it: what keeps one in an app's state. */
        public static final Codec<Signal> CODEC = Records.SIGNAL;
    }

    /**
     * The Signal Analyzer's reading for the phone's band (docs/app-api.md §6.2). {@code served}: something serves the
     * band where the holder is, satellites when {@code sky}, else an antenna of {@code tier}; {@code budget} is what
     * the
     * link starts with, {@code losses} what it loses, and {@code snr} what's left, in dB, at {@code level} 0 to 4,
     * {@code name}. {@code via} is what the phone's service comes through, {@code "antenna"} (of {@code viaTier}),
     * {@code "satellites"}, {@code "me"} or {@code "none"}; {@code network} an ME Phone's network, empty for none, and
     * {@code inRange} whether the phone is in its wireless range.
     */
    record Radio(boolean served, boolean sky, int tier, double budget, double snr, int level, String name,
        Losses losses, String via, int viaTier, String network, boolean inRange) {

        /** It as the snapshot and a Lua app have it: what keeps one in an app's state. */
        public static final Codec<Radio> CODEC = Records.RADIO;
    }

    /** What a link loses on its way, in dB. */
    record Losses(double distance, double terrain, double cover, double weather, double noise) {

        /** It as the snapshot and a Lua app have it: what keeps one in an app's state. */
        public static final Codec<Losses> CODEC = Records.LOSSES;
    }

    /**
     * A phone in reach: {@code kind} {@code "mobile"}, {@code "me_phone"}, {@code "telephone"} or {@code "videophone"}.
     */
    record Contact(int number, String name, String kind) {

        /** It as the snapshot and a Lua app have it: what keeps one in an app's state. */
        public static final Codec<Contact> CODEC = Records.CONTACT;
    }

    /**
     * A call the phone made, took or missed: {@code time} in milliseconds since the epoch, the other phone, who was on
     * it, and {@code direction} {@code "outgoing"}, {@code "incoming"} or {@code "missed"}. {@code unseen}: a missed
     * call nobody has seen yet. {@code player} is the UUID of who was on the other end, null when nobody was.
     */
    record CallRecord(long time, int number, String name, String direction, boolean unseen, String player) {

        /** It as the snapshot and a Lua app have it: what keeps one in an app's state. */
        public static final Codec<CallRecord> CODEC = Records.CALL_RECORD;
    }

    /**
     * The call: {@code state} {@code "ringing_in"}, {@code "ringing_out"} or {@code "connected"}, the other phone (the
     * caller, while it rings), and everyone else in it.
     */
    record CurrentCall(String state, Party other, List<Member> members, Video video) {

        /** It as the snapshot and a Lua app have it: what keeps one in an app's state. */
        public static final Codec<CurrentCall> CODEC = Records.CURRENT_CALL;
    }

    record Party(int number, String name) {

        /** It as the snapshot and a Lua app have it: what keeps one in an app's state. */
        public static final Codec<Party> CODEC = Records.PARTY;
    }

    /** One in the call: the level the phone hears them at, 0 to 4, and whether their phone still rings. */
    record Member(int number, String name, int level, boolean ringing) {

        /** It as the snapshot and a Lua app have it: what keeps one in an app's state. */
        public static final Codec<Member> CODEC = Records.MEMBER;
    }

    /**
     * The call's video, on a phone with a camera ({@code capable}): whether it's a video {@code call}, the holder's
     * cameras, whether a rear camera means anything in it, and whether the holder sees anyone now ({@code active}).
     */
    record Video(boolean capable, boolean call, boolean front, boolean rear, boolean rearPossible, boolean active) {

        /** It as the snapshot and a Lua app have it: what keeps one in an app's state. */
        public static final Codec<Video> CODEC = Records.VIDEO;
    }

    /**
     * The phone's switches: {@code on}, {@code silent} (it buzzes), {@code dnd}, {@code hidden} (unlisted),
     * {@code saver} and {@code warns} (the battery's), {@code cameraKey} (a Videophone's), {@code videoCorner}
     * ({@code "top_left"} to {@code "bottom_right"}) and {@code callApp}, empty for none.
     */
    record PhoneSettings(boolean on, boolean silent, boolean dnd, boolean hidden, boolean saver, boolean warns,
        boolean cameraKey, String videoCorner, String callApp) {

        /** It as the snapshot and a Lua app have it: what keeps one in an app's state. */
        public static final Codec<PhoneSettings> CODEC = Records.PHONE_SETTINGS;
    }

    /** A blocked player, by UUID. */
    record Blocked(String player, String name) {

        /** It as the snapshot and a Lua app have it: what keeps one in an app's state. */
        public static final Codec<Blocked> CODEC = Records.BLOCKED;
    }

    /**
     * An installed app: {@code runtime} {@code "lua"} or {@code "java"}; {@code origin} {@code "store"},
     * {@code "computer"} (at {@code where}) or {@code "system"}, BeCom's own, which can't be uninstalled; what it
     * {@code uses}, and what of that its holder {@code allowed}; {@code missing}, a mod app whose mod is gone;
     * {@code slow}, one whose rounds keep running long; how often it {@code woke} the phone today and the EU that
     * cost; its {@code size}, its {@code files}' bytes and the {@code room} they may grow to.
     */
    record AppInfo(String id, String name, String version, String author, String about, int accent, String icon,
        String runtime, String origin, String where, List<Use> uses, List<Use> allowed, boolean background,
        boolean missing, boolean slow, int woke, long eu, long size, long files, long room) {

        /** It as the snapshot and a Lua app have it: what keeps one in an app's state. */
        public static final Codec<AppInfo> CODEC = Records.APP_INFO;
    }

    /** A line of an app's log: {@code time} in world ticks, {@code level} {@code "debug"} to {@code "error"}. */
    record LogLine(long time, String level, String text) {

        /** It as the snapshot and a Lua app have it: what keeps one in an app's state. */
        public static final Codec<LogLine> CODEC = Records.LOG_LINE;
    }

    /**
     * The phone's battery: its {@code charge} of {@code max} EU, how many minutes that lasts on {@code standby} and in
     * a {@code call} (-1 for ever), whether it's {@code charging} and the saver {@code saving}; today's drain by use,
     * most first, the apps' as each app's.
     */
    record Battery(long charge, long max, long standby, long call, boolean charging, boolean saving, List<Share> uses,
        List<Share> apps) {

        /** It as the snapshot and a Lua app have it: what keeps one in an app's state. */
        public static final Codec<Battery> CODEC = Records.BATTERY;
    }

    /** A part of today's drain, in whole percent: a use ({@code "standby"}, {@code "calls"}...) or an app's name. */
    record Share(String name, int share) {

        /** It as the snapshot and a Lua app have it: what keeps one in an app's state. */
        public static final Codec<Share> CODEC = Records.SHARE;
    }

    /** How big a message's data may be, in bytes, how much text a widget shows, and how many digits a number has. */
    record Limits(int message, int text, int digits) {}

    /** One of the app's unread notifications; {@code time} in milliseconds since the epoch. */
    record Notice(String key, String title, String text, long time) {}

    /** The app's files' bytes, and the bytes left on the phone. */
    record Space(long used, long free) {}
}
