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

    /** The AE2 network an ME Phone is linked to (docs/app-api.md §6.6). */
    interface Me {

        /** The network's name while it's in range; else why not. */
        Result<String> online();
    }

    /** Mods' services (docs/app-api.md §6.7). */
    interface Mod {

        /** Calls service {@code service} with {@code data}; only a failure comes back, as {@code app.failed}. */
        void call(String service, Value data);

        void call(String service, Value data, Msg<Sys.Answer> result);
    }

    /** The phone's signal: {@code level} 0 to 4, {@code name} {@code "none"} to {@code "max"}. */
    record Signal(int level, String name) {}

    /** How big a message's data may be, in bytes, and how much text a widget shows. */
    record Limits(int message, int text) {}

    /** One of the app's unread notifications; {@code time} in milliseconds since the epoch. */
    record Notice(String key, String title, String text, long time) {}

    /** The app's files' bytes, and the bytes left on the phone. */
    record Space(long used, long free) {}
}
