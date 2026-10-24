package com.enn3developer.becom.logic.app;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The sends waiting for their receivers' verdicts (docs/app-api.md §5.1): each one's id, who sent it, and what its
 * sender is told when the verdict comes back, or when none has come by its deadline. Ids are the server's own, never
 * reused, so a verdict that comes back late finds nothing and is dropped. Pure, so the rules are tested without a
 * world.
 */
public final class Acks {

    /**
     * A send waiting for its verdict. {@code app} is the sending app, or null when a computer sent it. {@code result}
     * is the message the app named for its result, or null when it named none and hears only of a failure, as
     * {@code app.failed} for {@code effect}. {@code deadline} is in the world's total time.
     */
    public record Pending(long id, int number, String app, Map<Object, Object> result, String effect, long deadline) {}

    private final Map<Long, Pending> pending = new LinkedHashMap<>();
    private long last;

    /** Starts waiting for a send's verdict; returns its id. */
    public long open(int number, String app, Map<Object, Object> result, String effect, long deadline) {
        long id = ++last;
        pending.put(id, new Pending(id, number, app, result, effect, deadline));
        return id;
    }

    /** The send {@code id}, still waiting; null when it isn't. */
    public Pending peek(long id) {
        return pending.get(id);
    }

    /** The send a verdict is for, no longer waiting; null when it isn't waiting: it timed out, or never was. */
    public Pending close(long id) {
        return pending.remove(id);
    }

    /** Takes out every send whose deadline passed by {@code now}, in the order they were sent. */
    public List<Pending> expired(long now) {
        List<Pending> out = new ArrayList<>();
        for (Iterator<Pending> it = pending.values()
            .iterator(); it.hasNext();) {
            Pending p = it.next();
            if (p.deadline() > now) continue;
            out.add(p);
            it.remove();
        }
        return out;
    }

    /** Forgets the sends of a phone's app, or of a computer for a null {@code app}: it went. */
    public void forget(int number, String app) {
        pending.values()
            .removeIf(p -> p.number() == number && (app == null ? p.app() == null : app.equals(p.app())));
    }

    /** Every send still waiting, for saving. */
    public List<Pending> all() {
        return List.copyOf(pending.values());
    }

    /** The last id given, for saving: ids after a restart go on from it. */
    public long last() {
        return last;
    }

    /** A send as it was saved. */
    public void restore(Pending p) {
        pending.put(p.id(), p);
        last = Math.max(last, p.id());
    }

    public void restoreLast(long last) {
        this.last = Math.max(this.last, last);
    }

    public int size() {
        return pending.size();
    }
}
