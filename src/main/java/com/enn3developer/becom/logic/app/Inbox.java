package com.enn3developer.becom.logic.app;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * The messages waiting for one phone's apps (docs/app-api.md §1.1, §5): what its next rounds hand its runtimes, in the
 * order they came. Each round takes its own apps' messages: BeCom OS's all its Lua apps', a Java app's its own. A
 * message for an app with {@code background} wakes a sleeping phone; the rest wait for its next wake. Pure, so the
 * rules are tested without a world.
 */
public final class Inbox {

    /** The handler trees a message lands in (docs/app-api.md §4). */
    public static final String ON = "on";
    public static final String PHONE = "phone";
    public static final String REMOTE = "remote";

    /** Messages one phone holds; one past it is dropped, and its sender hears nothing back. */
    public static final int MAX = 256;

    /**
     * A message for {@code app}'s {@code tree}: {@code message} is the table its handler gets, with its {@code type};
     * {@code ack} the send whose verdict its sender waits on, 0 for none. {@code wakes} is false for what isn't worth
     * waking a phone for, as a signal reading; {@code effect} names the effect it's the result of for a timer's firing
     * ({@code "timer.after"}), so a firing nobody handles still comes back as {@code app.failed}; null otherwise.
     */
    public record Entry(String app, String tree, Map<Object, Object> message, long ack, boolean wakes, String effect) {}

    private final Deque<Entry> entries = new ArrayDeque<>();

    /** Queues a message; false when the phone holds {@link #MAX} already, and it's dropped. */
    public boolean add(Entry entry) {
        if (entries.size() >= MAX) return false;
        entries.addLast(entry);
        return true;
    }

    /** Takes out the first {@code max} messages for the apps {@code which} takes, in order. */
    public List<Entry> take(int max, Predicate<String> which) {
        List<Entry> out = new ArrayList<>();
        for (Iterator<Entry> it = entries.iterator(); it.hasNext() && out.size() < max;) {
            Entry entry = it.next();
            if (!which.test(entry.app())) continue;
            out.add(entry);
            it.remove();
        }
        return out;
    }

    /** The apps with a message waiting, of those {@code which} takes, in the order their first message came. */
    public List<String> apps(Predicate<String> which) {
        List<String> out = new ArrayList<>();
        for (Entry entry : entries) {
            if (which.test(entry.app()) && !out.contains(entry.app())) out.add(entry.app());
        }
        return out;
    }

    /**
     * The apps with a message waiting that wakes a sleeping phone: one that may wake it, for an app that may, as
     * {@code background} says.
     */
    public List<String> waking(Predicate<String> background) {
        List<String> out = new ArrayList<>();
        for (Entry entry : entries) {
            if (entry.wakes() && background.test(entry.app()) && !out.contains(entry.app())) out.add(entry.app());
        }
        return out;
    }

    /**
     * Takes out what waits for {@code app} of message {@code type} that nobody waits on: news of the system's, which
     * the latest replaces. Returns whether any was.
     */
    public boolean drop(String app, String type) {
        return entries.removeIf(
            entry -> entry.ack() == 0 && entry.app()
                .equals(app)
                && type.equals(
                    entry.message()
                        .get("type")));
    }

    /** Takes out an app's messages: it was uninstalled. Returns them, for their senders' verdicts. */
    public List<Entry> forget(String app) {
        List<Entry> out = new ArrayList<>();
        entries.removeIf(entry -> {
            if (!entry.app()
                .equals(app)) return false;
            out.add(entry);
            return true;
        });
        return out;
    }

    /** Every message waiting, in order, for saving. */
    public List<Entry> all() {
        return List.copyOf(entries);
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    public int size() {
        return entries.size();
    }
}
