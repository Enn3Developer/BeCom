package com.enn3developer.becom.apps;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import com.enn3developer.becom.BeCom;
import com.enn3developer.becom.logic.Tunables;
import com.enn3developer.becom.logic.app.Everies;
import com.enn3developer.becom.logic.app.PhoneApps;
import com.enn3developer.becom.logic.app.java.JavaApp;
import com.enn3developer.becom.logic.app.java.JavaApps;
import com.enn3developer.becom.logic.app.java.JavaRound;
import com.enn3developer.becom.logic.app.java.JavaWorkers;

/**
 * The runtime for Java apps (docs/app-api.md §1.1, §10.2): the apps mods registered, and the workers their rounds run
 * on, one round of an app at a time. The host builds each round and applies what comes back; this keeps which apps
 * can't run now, a round that hung, and what their phones owe for the messages they handled.
 */
final class JavaRuntime {

    /** Why a Java app can't run: what its holder sees, and what a sender waiting on a message for it hears. */
    enum Trouble {

        /** Its mod isn't loaded: the app is installed, but its code isn't there. */
        MISSING("no_such_app"),
        /** A round of it ran past {@code appHangSeconds}, and hasn't come back. */
        HUNG("crashed");

        final String reason;

        Trouble(String reason) {
            this.reason = reason;
        }
    }

    /**
     * Whose round it is: the phone's, the app at the seq it ran at; whether it took the holder's Back; and the
     * {@code timer.every}s it runs with, a copy that's the app's own once the round is back.
     */
    record Tag(int number, long seq, boolean back, Everies everies) {}

    // How long the server, as it stops, waits for rounds still running.
    private static final long SETTLE_NANOS = TimeUnit.SECONDS.toNanos(1);
    // An app is slow while this many of its last rounds, on any phone, ran past appSlowMillis.
    private static final int SLOW_ROUNDS = 3;
    private static final int SLOW_OF = 10;

    private final Tunables t;
    private final JavaApps registry;
    private final JavaWorkers<Tag> workers;
    private final Set<String> hung = new HashSet<>();
    // EU each phone owes for its Java apps' messages since its battery last paid.
    private final Map<Integer, Long> owed = new HashMap<>();
    // Each app's last SLOW_OF rounds, a bit each, set for one that ran past appSlowMillis.
    private final Map<String, Integer> rounds = new HashMap<>();

    JavaRuntime(Tunables t, JavaApps registry) {
        this.t = t;
        this.registry = registry;
        this.workers = new JavaWorkers<>(t.appThreads(), System::nanoTime, "BeCom app worker");
    }

    /** The code of installed Java app {@code app}, as its mod registered it; null while its mod is gone. */
    JavaApp code(PhoneApps.App app) {
        return app.java() ? registry.get(app.id()) : null;
    }

    /** Whether a mod registered an app as {@code id}: no Lua app may take it. */
    boolean registered(String id) {
        return registry.get(id) != null;
    }

    /** Why {@code app} can't run now; null for one that can, Lua apps included. */
    Trouble trouble(PhoneApps.App app) {
        if (!app.java()) return null;
        if (code(app) == null) return Trouble.MISSING;
        return hung.contains(app.id()) ? Trouble.HUNG : null;
    }

    /** Whether a round of app {@code id} waits or runs, on any phone. */
    boolean busy(String id) {
        return workers.busy(id);
    }

    /** Runs a round of {@code code} on phone {@code number}, its app installed as {@code app}. */
    void submit(int number, PhoneApps.App app, JavaApp code, JavaRound.Input in, boolean back) {
        workers.submit(app.id(), new Tag(number, app.seq(), back, in.everies()), () -> JavaRound.run(code, in));
    }

    /** The rounds that came back since the last tick. */
    List<JavaWorkers.Done<Tag>> finished() {
        return workers.finished();
    }

    /** The rounds that have run past {@code appHangSeconds} since the last call: their apps are hung from now on. */
    List<JavaWorkers.Hung<Tag>> hung() {
        List<JavaWorkers.Hung<Tag>> found = workers.hung(TimeUnit.SECONDS.toNanos(t.appHangSeconds()));
        for (JavaWorkers.Hung<Tag> h : found) hung.add(h.app());
        return found;
    }

    /** A hung round of app {@code id} came back: it can run again. */
    void cameBack(String id) {
        hung.remove(id);
    }

    /** A round of app {@code id} took {@code millis}: whether that was past {@code appSlowMillis}. */
    boolean timed(String id, long millis) {
        boolean slow = millis > t.appSlowMillis();
        rounds.merge(id, slow ? 1 : 0, (last, bit) -> (last << 1 | bit) & ((1 << SLOW_OF) - 1));
        return slow;
    }

    /** Whether app {@code id} keeps running long: {@code SLOW_ROUNDS} of its last {@code SLOW_OF} rounds did. */
    boolean slow(String id) {
        return Integer.bitCount(rounds.getOrDefault(id, 0)) >= SLOW_ROUNDS;
    }

    /** Phone {@code number}'s Java apps handled messages worth {@code eu}, which its battery pays next. */
    void bill(int number, long eu) {
        owed.merge(number, eu, Long::sum);
    }

    /** What phone {@code number} owes for its Java apps' messages, which it pays now. */
    long owed(int number) {
        Long eu = owed.remove(number);
        return eu == null ? 0 : eu;
    }

    /** The server stops: the rounds still running get a moment to come back. Returns those that did. */
    List<JavaWorkers.Done<Tag>> settle() {
        try {
            return workers.settle(SETTLE_NANOS);
        } catch (InterruptedException e) {
            Thread.currentThread()
                .interrupt();
            return workers.finished();
        }
    }

    /** Stops the workers for good: what's left running comes back to nobody. */
    void stop() {
        workers.stop();
        if (!hung.isEmpty()) BeCom.LOG.warn("Phone apps still hung as the server stops: {}", hung);
        hung.clear();
        owed.clear();
        rounds.clear();
    }
}
