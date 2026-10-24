package com.enn3developer.becom.apps;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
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
 * The runtime for Lua apps (how phone apps work): each phone's OpenComputers machine, which runs all its Lua apps under
 * BeCom OS. It runs when the app host says, and sleeps instead of stopping: a sleeping machine keeps its Lua, and the
 * phone's next machine wakes from it. It hands the OS the host's signals, holding them until the OS is up.
 */
final class LuaRuntime {

    // A machine that hasn't booted after this long gives up: the phone shows it crashed.
    private static final long BOOT_TICKS = 15 * AppClock.TICKS_PER_SECOND;
    private static final int MAX_QUEUED = 32;
    // How long the server waits for a machine running Lua to stop running it, so it can sleep as the server stops.
    private static final long SLEEP_WAIT_NANOS = TimeUnit.MILLISECONDS.toNanos(25);
    private static final int SLEEP_TRIES = 40;

    private final Tunables t;
    private final AppClock clock;
    private final AppHost host;

    private final Map<Integer, PhoneMachine> machines = new HashMap<>();
    private final Map<Integer, Long> started = new HashMap<>();
    private final Map<Integer, Deque<Object[]>> queued = new HashMap<>();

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
            PhoneMachine machine = new PhoneMachine(number, holder, host, (long) t.phoneStorageKB() * 1024, saved);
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
            if (machine.resumed()) for (String id : MachineStates.unloads(saved)) push(number, "becom_unload", id);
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
        queued.remove(number);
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

    /** BeCom OS is up: it takes the signals that waited for it. */
    void ready(PhoneMachine machine) {
        machine.setReady();
        Deque<Object[]> signals = queued.remove(machine.number);
        if (signals != null) for (Object[] signal : signals) send(machine, signal);
    }

    /**
     * Tells phone {@code number}'s OS to drop an app it may have loaded: it was installed again, updated or
     * uninstalled. A sleeping machine drops it as it wakes.
     */
    void unload(int number, String id) {
        if (machines.containsKey(number)) push(number, "becom_unload", id);
        else MachineStates.unloadOnWake(number, id);
    }

    /** Hands the phone's OS a signal now, or once it's up. */
    void push(int number, Object... signal) {
        PhoneMachine machine = machines.get(number);
        if (machine != null && machine.ready()) {
            send(machine, signal);
            return;
        }
        if (machine == null) return;
        Deque<Object[]> q = queued.computeIfAbsent(number, n -> new ArrayDeque<>());
        if (q.size() < MAX_QUEUED) q.add(signal);
    }

    private static void send(PhoneMachine machine, Object[] signal) {
        Object[] args = new Object[signal.length - 1];
        System.arraycopy(signal, 1, args, 0, args.length);
        machine.signal((String) signal[0], args);
    }
}
