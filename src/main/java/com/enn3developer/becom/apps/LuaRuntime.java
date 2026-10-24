package com.enn3developer.becom.apps;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.function.IntFunction;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;

import com.enn3developer.becom.BeCom;
import com.enn3developer.becom.logic.Tunables;

/**
 * The runtime for Lua apps (docs/app-api.md §1.2): each phone's OpenComputers machine, which runs all its Lua apps
 * under BeCom OS, a round at a time through {@code becom.round}. It runs when the app host says, and sleeps instead of
 * stopping: a sleeping machine keeps its Lua, and the phone's next machine wakes from it. The host's one signal is
 * {@code becom_wake}: a round waits.
 */
final class LuaRuntime {

    // A machine that hasn't booted after this long gives up: the phone shows it crashed.
    private static final long BOOT_TICKS = 15 * AppClock.TICKS_PER_SECOND;
    // How long the server waits for a machine running Lua to stop running it, so it can sleep as the server stops.
    private static final long SLEEP_WAIT_NANOS = TimeUnit.MILLISECONDS.toNanos(25);
    private static final int SLEEP_TRIES = 40;

    private final Tunables t;
    private final AppClock clock;
    private final AppHost host;

    private final Map<Integer, PhoneMachine> machines = new HashMap<>();
    private final Map<Integer, Long> started = new HashMap<>();

    LuaRuntime(Tunables t, AppClock clock, AppHost host) {
        this.t = t;
        this.clock = clock;
        this.host = host;
    }

    boolean running(int number) {
        return machines.containsKey(number);
    }

    /** Phone {@code number}'s machine, or null when it isn't running. */
    PhoneMachine machine(int number) {
        return machines.get(number);
    }

    /** The numbers of the phones whose machines run. */
    Set<Integer> numbers() {
        return machines.keySet();
    }

    /** Starts phone {@code number}'s machine, waking it from its sleep if it has one; null when it won't. */
    PhoneMachine start(int number, EntityPlayerMP holder) {
        try {
            NBTTagCompound saved = MachineStates.load(number);
            // Woken or not, the sleep is used up: a machine that fails or crashes starts afresh, not from it.
            MachineStates.discard(number);
            // Twice the phone's share: BeCom OS keeps apps' files within the share itself, counting their bytes as the
            // host does, and OC's own count, which also charges every file and folder, is only the backstop.
            PhoneMachine machine = new PhoneMachine(number, holder, host, 2L * t.phoneStorageKB() * 1024, saved);
            if (!machine.start()) {
                BeCom.LOG.warn(
                    "Phone {}'s OpenComputers machine didn't start: {} (parts {})",
                    number,
                    machine.lastError(),
                    machine.describe());
                machine.stop();
                return null;
            }
            machines.put(number, machine);
            started.put(number, clock.ticks());
            return machine;
        } catch (RuntimeException | LinkageError e) {
            BeCom.LOG.error("Phone {}'s OpenComputers machine didn't start", number, e);
            return null;
        }
    }

    /**
     * Puts phone {@code number}'s machine to sleep, keeping its Lua for its next machine; false while it runs Lua this
     * very moment, so the host tries again.
     */
    boolean suspend(int number) {
        PhoneMachine machine = machines.get(number);
        if (machine == null) return true;
        NBTTagCompound state = machine.suspend();
        if (state == null) return false;
        MachineStates.save(number, state);
        stop(number);
        return true;
    }

    /** Stops phone {@code number}'s machine for good: it starts afresh next time. */
    void stop(int number) {
        PhoneMachine machine = machines.remove(number);
        started.remove(number);
        if (machine == null) return;
        try {
            machine.stop();
        } catch (RuntimeException e) {
            BeCom.LOG.warn("Phone {}'s machine didn't stop cleanly", number, e);
        }
    }

    /**
     * The server stops: every machine sleeps, so the phones' apps wake as they were when it starts again. One running
     * Lua right then gets a moment to finish; one that doesn't starts afresh.
     */
    void suspendAll() {
        for (int number : new ArrayList<>(machines.keySet())) {
            boolean slept = suspend(number);
            for (int tries = 0; !slept && tries < SLEEP_TRIES; tries++) {
                LockSupport.parkNanos(SLEEP_WAIT_NANOS);
                slept = suspend(number);
            }
            if (!slept) stop(number);
        }
    }

    /** Whether a running machine hasn't booted in time. */
    boolean bootTimedOut(int number) {
        PhoneMachine machine = machines.get(number);
        return machine != null && !machine.ready()
            && clock.ticks() - started.getOrDefault(number, clock.ticks()) > BOOT_TICKS;
    }

    /** One tick of every machine whose holder is online. */
    void update(IntFunction<EntityPlayerMP> holderOf) {
        for (Map.Entry<Integer, PhoneMachine> entry : machines.entrySet()) {
            int number = entry.getKey();
            PhoneMachine machine = entry.getValue();
            EntityPlayerMP holder = holderOf.apply(number);
            if (holder == null) continue;
            try {
                machine.update(holder);
            } catch (RuntimeException e) {
                BeCom.LOG.warn("Phone {}'s machine failed", number, e);
            }
        }
    }

    /** BeCom OS is up: it takes rounds. */
    void ready(PhoneMachine machine) {
        machine.setReady();
    }

    /** Tells phone {@code number}'s OS a round waits; false while it has no machine up to hear it. */
    boolean wake(int number) {
        PhoneMachine machine = machines.get(number);
        return machine != null && machine.ready() && machine.signal("becom_wake");
    }
}
