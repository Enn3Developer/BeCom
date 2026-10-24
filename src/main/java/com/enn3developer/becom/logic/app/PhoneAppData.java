package com.enn3developer.becom.logic.app;

import java.util.List;

/**
 * Everything the host keeps of one phone's apps (docs/app-api.md §1.4): what's installed, their notifications, their
 * logs, their {@code timer.after}s and the messages waiting for them. It all survives sleep, cold starts and server
 * restarts, and an app's share of it goes with the app.
 */
public final class PhoneAppData {

    private final PhoneApps apps = new PhoneApps();
    private final Notices notices = new Notices();
    private final AppLogs logs = new AppLogs();
    private final AppTimers timers = new AppTimers();
    private final Inbox inbox = new Inbox();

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

    public Inbox inbox() {
        return inbox;
    }

    /**
     * Uninstalls an app, and forgets its notifications, its log and its timers. Returns the messages that waited for
     * it, whose senders are owed a verdict; null when it wasn't installed.
     */
    public List<Inbox.Entry> uninstall(String id) {
        if (!apps.uninstall(id)) return null;
        notices.clearAll(id);
        logs.forget(id);
        timers.forget(id);
        return inbox.forget(id);
    }

    /** Whether there's nothing to keep. */
    public boolean isEmpty() {
        return apps.isEmpty() && notices.isEmpty() && logs.isEmpty() && timers.isEmpty() && inbox.isEmpty();
    }
}
