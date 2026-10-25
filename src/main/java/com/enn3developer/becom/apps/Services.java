package com.enn3developer.becom.apps;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

import com.enn3developer.becom.BeCom;
import com.enn3developer.becom.api.Reason;
import com.enn3developer.becom.api.Result;
import com.enn3developer.becom.api.Service;
import com.enn3developer.becom.api.ServiceCall;
import com.enn3developer.becom.api.Value;
import com.enn3developer.becom.logic.Tunables;
import com.enn3developer.becom.logic.phone.PhoneRecord;
import com.enn3developer.becom.server.Ownership;
import com.enn3developer.becom.server.PhoneService;

/**
 * Mods' services, as apps call them with {@code mod.call} (docs/app-api.md §6.7): on the server thread, each app's
 * calls on a phone in the order it made them, at most one a tick, and each timed. An answer is the app's result
 * message, its {@code data} what the service gave; a service that throws answers {@code crashed}.
 */
final class Services {

    /** Calls one app may have waiting on a phone; one past it is answered {@code busy}. */
    static final int PER_APP = 64;

    private record Call(int number, String app, String name, Service service, Value data, Map<Object, Object> result) {}

    private record Caller(int number, String app, EntityPlayer holder, boolean manages, Value data)
        implements ServiceCall {}

    private final Tunables t;
    private final PhoneService phones;
    private final AppHost host;
    // Each phone's app's calls, keyed number:app, in the order they came.
    private final Map<String, Deque<Call>> waiting = new LinkedHashMap<>();

    Services(Tunables t, PhoneService phones, AppHost host) {
        this.t = t;
        this.phones = phones;
        this.host = host;
    }

    /** Queues phone {@code number}'s app's call of {@code service}; false when it has {@link #PER_APP} waiting. */
    boolean call(int number, String app, String name, Service service, Object data, Map<Object, Object> result) {
        Deque<Call> calls = waiting.computeIfAbsent(number + ":" + app, k -> new ArrayDeque<>());
        if (calls.size() >= PER_APP) return false;
        calls.add(new Call(number, app, name, service, Value.of(data), result));
        return true;
    }

    /** One tick: each app with calls waiting has its next one answered. */
    void tick() {
        for (Iterator<Deque<Call>> it = waiting.values()
            .iterator(); it.hasNext();) {
            Deque<Call> calls = it.next();
            Call call = calls.poll();
            if (calls.isEmpty()) it.remove();
            if (call != null) run(call);
        }
    }

    private void run(Call call) {
        // Uninstalled since it called: there's nobody to answer.
        if (host.app(call.number(), call.app()) == null) return;
        EntityPlayerMP holder = host.holderOf(call.number());
        PhoneRecord record = phones.record(call.number());
        boolean manages = holder != null && record != null && Ownership.mayManage(holder, record.owner());
        long start = System.nanoTime();
        Result<Value> answer;
        try {
            answer = call.service()
                .call(new Caller(call.number(), call.app(), holder, manages, call.data()));
            if (answer == null) throw new IllegalStateException("it answered null, not a Result");
        } catch (Throwable e) {
            // What the JVM can't go on from is the server's to hear of; a mod's mistake is its caller's answer.
            if (e instanceof VirtualMachineError && !(e instanceof StackOverflowError)) throw (VirtualMachineError) e;
            BeCom.LOG.error("Service {} failed phone {}'s app {}", call.name(), call.number(), call.app(), e);
            answer = Result.fail(Reason.CRASHED);
        }
        long millis = (System.nanoTime() - start) / 1_000_000;
        if (millis > t.appSlowMillis()) BeCom.LOG
            .warn("Service {} took {} ms of the server's tick, past {}", call.name(), millis, t.appSlowMillis());
        if (!answer.isOk()) {
            host.result(
                call.number(),
                call.app(),
                call.result(),
                "mod.call",
                answer.reason()
                    .code(),
                null);
            return;
        }
        Map<String, Object> extra = new LinkedHashMap<>();
        Value data = answer.value();
        if (data != null && !data.isNil()) extra.put("data", data.plain());
        host.result(call.number(), call.app(), call.result(), "mod.call", null, extra);
    }

    /** Forgets the calls of a phone's app: it was uninstalled. */
    void forget(int number, String app) {
        waiting.remove(number + ":" + app);
    }

    /** The server stops: what waits is dropped. */
    void clear() {
        waiting.clear();
    }
}
