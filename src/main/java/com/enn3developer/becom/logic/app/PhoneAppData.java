package com.enn3developer.becom.logic.app;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.enn3developer.becom.logic.me.MeWatches;

/**
 * Everything the host keeps of one phone's apps (docs/app-api.md §1.4): what's installed, their notifications, their
 * logs, their {@code timer.after}s and {@code me.watch}es, the messages waiting for them, and its Java apps' memories.
 * It all survives sleep and server restarts, all but the memories survive cold starts, and an app's share of it goes
 * with the app.
 */
public final class PhoneAppData {

    private final PhoneApps apps = new PhoneApps();
    private final Notices notices = new Notices();
    private final AppLogs logs = new AppLogs();
    private final AppTimers timers = new AppTimers();
    private final MeWatches watches = new MeWatches();
    private final Inbox inbox = new Inbox();
    private final Map<String, AppMemory> memories = new LinkedHashMap<>();

    public PhoneApps apps() {
        return apps;
    }

    public Notices notices() {
        return notices;
    }

    public AppLogs logs() {
        return logs;
    }

    public AppTimers timers() {
        return timers;
    }

    public MeWatches watches() {
        return watches;
    }

    public Inbox inbox() {
        return inbox;
    }

    /** Java app {@code id}'s memory, made empty on first use. */
    public AppMemory memory(String id) {
        return memories.computeIfAbsent(id, i -> new AppMemory());
    }

    /** The Java apps' memories, by app, for saving. */
    public Map<String, AppMemory> memories() {
        return Collections.unmodifiableMap(memories);
    }

    /**
     * Uninstalls an app, and forgets its notifications, its log, its timers, its watches and its memory. Returns the
     * messages that waited for it, whose senders are owed a verdict; null when it wasn't installed.
     */
    public List<Inbox.Entry> uninstall(String id) {
        if (!apps.uninstall(id)) return null;
        notices.clearAll(id);
        logs.forget(id);
        timers.forget(id);
        watches.forget(id);
        memories.remove(id);
        return inbox.forget(id);
    }

    /** Whether there's nothing to keep. */
    public boolean isEmpty() {
        return apps.isEmpty() && notices.isEmpty()
            && logs.isEmpty()
            && timers.isEmpty()
            && watches.isEmpty()
            && inbox.isEmpty()
            && memories.isEmpty();
    }
}
