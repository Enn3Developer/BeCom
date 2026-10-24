package com.enn3developer.becom.logic.app;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One phone's notifications (docs/app-api.md §8.7): what each app posted, kept by the host rather than the app, so its
 * badge shows whether it runs or not. A notification is unread until it's read: the holder opens its app, or the app
 * takes it back. There is no read list; a read one is gone. Pure, so the rules are tested without a world.
 */
public final class Notices {

    /** One notification: {@code time} is when it was posted or last replaced, in milliseconds. */
    public record Notice(String app, String key, String title, String text, long time) {}

    private final Map<String, Map<String, Notice>> byApp = new LinkedHashMap<>();
    private int perApp = 20;

    /** At most this many per app; posting past it drops the oldest. */
    public void setPerApp(int perApp) {
        this.perApp = Math.max(1, perApp);
    }

    /**
     * Posts a notification, or replaces the one with its key, still unread: a replacement is the app's newest. True
     * when the key is new, which is when the holder's chat hears of it.
     */
    public boolean post(String app, String key, String title, String text, long time) {
        Map<String, Notice> notices = byApp.computeIfAbsent(app, a -> new LinkedHashMap<>());
        boolean fresh = notices.remove(key) == null;
        notices.put(key, new Notice(app, key, title, text, time));
        while (notices.size() > perApp) {
            String oldest = notices.keySet()
                .iterator()
                .next();
            notices.remove(oldest);
        }
        return fresh;
    }

    /** Takes one back; false when there was none. */
    public boolean clear(String app, String key) {
        Map<String, Notice> notices = byApp.get(app);
        if (notices == null || notices.remove(key) == null) return false;
        if (notices.isEmpty()) byApp.remove(app);
        return true;
    }

    /** Takes all of an app's back: it cleared them, was uninstalled, or may no longer notify. */
    public boolean clearAll(String app) {
        return byApp.remove(app) != null;
    }

    /** The holder opened the app: every notification it has is read, and gone. Returns them, oldest first. */
    public List<Notice> read(String app) {
        Map<String, Notice> notices = byApp.remove(app);
        return notices == null ? List.of() : List.copyOf(notices.values());
    }

    /** An app's unread notifications, oldest first. */
    public List<Notice> of(String app) {
        Map<String, Notice> notices = byApp.get(app);
        return notices == null ? List.of() : List.copyOf(notices.values());
    }

    public int count(String app) {
        Map<String, Notice> notices = byApp.get(app);
        return notices == null ? 0 : notices.size();
    }

    /** The newest {@code n} across all apps, for the home screen: newest last. */
    public List<Notice> newest(int n) {
        List<Notice> all = all();
        all.sort(Comparator.comparingLong(Notice::time));
        return Collections.unmodifiableList(new ArrayList<>(all.subList(Math.max(0, all.size() - n), all.size())));
    }

    /** Every notification, each app's oldest first: what's saved. */
    public List<Notice> all() {
        List<Notice> out = new ArrayList<>();
        for (Map<String, Notice> notices : byApp.values()) out.addAll(notices.values());
        return out;
    }

    /** A notification as it was saved, after the app's others. */
    public void restore(Notice notice) {
        byApp.computeIfAbsent(notice.app(), a -> new LinkedHashMap<>())
            .put(notice.key(), notice);
    }

    public boolean isEmpty() {
        return byApp.isEmpty();
    }
}
