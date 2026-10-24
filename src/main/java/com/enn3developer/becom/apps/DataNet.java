package com.enn3developer.becom.apps;

import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.Consumer;

import com.enn3developer.becom.logic.LevelScale;
import com.enn3developer.becom.logic.SignalLevel;
import com.enn3developer.becom.logic.Tunables;
import com.enn3developer.becom.logic.app.AppTree;
import com.enn3developer.becom.logic.app.DataLink;
import com.enn3developer.becom.logic.net.CallGraph;
import com.enn3developer.becom.logic.phone.PhoneKind;
import com.enn3developer.becom.logic.phone.PhoneRecord;
import com.enn3developer.becom.server.CallService;
import com.enn3developer.becom.server.CarriedPhones;
import com.enn3developer.becom.server.NetworkService;
import com.enn3developer.becom.server.PhoneService;

/**
 * How apps' data moves (joining a computer to BeCom): what apps and computers send each other by number, each message
 * taking its size at the route's rate, the rate of its slowest part; and how much of each link data takes, sends and
 * downloads alike, so calls and other data see what's left.
 */
public final class DataNet {

    private static final int MAX_IN_FLIGHT = 4096;
    // How far behind a sender's queue may fall before it's told the network is busy.
    private static final long MAX_BACKLOG_TICKS = 60 * AppClock.TICKS_PER_SECOND;

    /** Data on its way to an app or a computer, due at {@code due}. */
    record Delivery(long due, long order, int to, String app, int from, byte[] data) {}

    /** A stream of data taking {@code rate} KB/s of each link of {@code route}: a download, for as long as it lasts. */
    record Stream(int rate, CallGraph.DataRoute route) {

        int on(Object link) {
            return route.links()
                .contains(link) ? rate : 0;
        }
    }

    /** A sender's stream until {@code until}: {@code rate} KB/s over {@code route}'s links. */
    private record Sending(long until, int rate, CallGraph.DataRoute route) {

        int on(Object link) {
            return route.links()
                .contains(link) ? rate : 0;
        }
    }

    private final Tunables t;
    private final LevelScale levels;
    private final PhoneService phones;
    private final CarriedPhones carried;
    private final CallService calls;
    private final NetworkService network;
    private final Computers computers;
    private final Mirrors mirrors;
    private final AppClock clock;

    private final PriorityQueue<Delivery> deliveries = new PriorityQueue<>(
        (a, b) -> a.due != b.due ? Long.compare(a.due, b.due) : Long.compare(a.order, b.order));
    // Each sender's stream: its messages go one after another, at the rate its route had free when it last sent.
    private final Map<Integer, Sending> sending = new HashMap<>();
    // The streams that last until they're closed: downloads.
    private final Set<Stream> streams = Collections.newSetFromMap(new IdentityHashMap<>());
    private long order;

    DataNet(Tunables t, PhoneService phones, CarriedPhones carried, CallService calls, NetworkService network,
        Computers computers, Mirrors mirrors, AppClock clock) {
        this.t = t;
        this.levels = t.levelScale();
        this.phones = phones;
        this.carried = carried;
        this.calls = calls;
        this.network = network;
        this.computers = computers;
        this.mirrors = mirrors;
        this.clock = clock;
    }

    /**
     * Sends {@code data} from {@code from}'s app {@code app} to {@code to}: null once it's on its way, else why not.
     * It takes its size at the route's rate, the rate of its slowest part.
     */
    public String send(int from, String app, int to, byte[] data) {
        long ticks = clock.ticks();
        int bytes = data.length;
        if (bytes > t.appMessageKB() * 1024) return "too big";
        PhoneRecord target = to < 0 ? null : phones.record(to);
        if (target == null) return "no such number";
        if (!target.kind()
            .carried() && target.kind() != PhoneKind.COMPUTER)
            return "it can't take data: only phones and computers do";
        if (deliveries.size() >= MAX_IN_FLIGHT) return "network busy";
        // Data takes what calls leave, less what other senders take; this sender's own stream gives way to its new one.
        Sending last = sending.get(from);
        Sending own = last != null && last.until() > ticks ? last : null;
        CallGraph.DataRoute path = calls.dataRoute(from, to, link -> dataOn(link) - (own == null ? 0 : own.on(link)));
        SignalLevel route = levels.levelOf(path.width());
        if (route == SignalLevel.NONE) return "no signal";
        if (path.free() <= 0) return "network busy";
        int rate = Math.min(Math.min(DataLink.rate(rateOf(from), rateOf(to)), t.radioRate(route)), path.free());
        int ticksTaken = DataLink.ticks(bytes, rate);
        if (ticksTaken < 0) return "no signal";
        // A sender's messages queue behind each other, so the rate holds however fast it sends.
        long due = Math.max(own == null ? ticks : own.until(), ticks) + ticksTaken;
        if (due - ticks > MAX_BACKLOG_TICKS) return "network busy";
        sending.put(from, new Sending(due, rate, path));
        deliveries.add(new Delivery(due, order++, to, AppTree.cap(app, AppTree.MAX_ID), from, data));
        return null;
    }

    /** Hands over every delivery that's due by now, in order. */
    void deliverDue(Consumer<Delivery> to) {
        long ticks = clock.ticks();
        while (!deliveries.isEmpty() && deliveries.peek()
            .due() <= ticks) to.accept(deliveries.poll());
    }

    /** Opens a stream that takes its share of each link until it's closed. */
    Stream open(int rate, CallGraph.DataRoute route) {
        Stream stream = new Stream(rate, route);
        streams.add(stream);
        return stream;
    }

    void close(Stream stream) {
        streams.remove(stream);
    }

    /** The KB/s data takes of a link now. */
    public int dataOn(Object link) {
        long ticks = clock.ticks();
        int kbps = 0;
        for (Sending stream : sending.values()) if (stream.until() > ticks) kbps += stream.on(link);
        for (Stream stream : streams) kbps += stream.on(link);
        return kbps;
    }

    /** The KB/s data takes through a vertex now, and over how many routes: [KB/s, routes]. */
    public int[] dataAt(Object vertex) {
        long ticks = clock.ticks();
        int kbps = 0, routes = 0;
        for (Sending stream : sending.values()) {
            if (stream.until() <= ticks || !stream.route()
                .vertices()
                .contains(vertex)) continue;
            kbps += stream.rate();
            routes++;
        }
        for (Stream stream : streams) {
            if (!stream.route()
                .vertices()
                .contains(vertex)) continue;
            kbps += stream.rate();
            routes++;
        }
        return new int[] { kbps, routes };
    }

    /** What an end carries: a radio's by its level, a wired device's by its cable. */
    int rateOf(int number) {
        PhoneRecord record = phones.record(number);
        if (record == null) return 0;
        if (record.kind()
            .carried()) {
            return t.radioRate(
                carried.serviceOf(number)
                    .level());
        }
        if (record.kind() == PhoneKind.COMPUTER) {
            BecomCard card = computers.card(number);
            if (card == null) return 0;
            if (card.wired()) return network.cableRate(number);
            return t.radioRate(carried.levelOf(computers.entries(number)));
        }
        int mirror = mirrors.rate(number);
        if (mirror > 0) return mirror;
        return network.cableRate(number);
    }

    private SignalLevel levelOf(int number) {
        PhoneRecord record = phones.record(number);
        if (record == null) return SignalLevel.NONE;
        if (record.kind()
            .carried()) {
            return carried.serviceOf(number)
                .level();
        }
        if (record.kind() == PhoneKind.COMPUTER) {
            BecomCard card = computers.card(number);
            if (card == null) return SignalLevel.NONE;
            if (card.wired()) return network.cableRate(number) > 0 ? SignalLevel.MAX : SignalLevel.NONE;
            return carried.levelOf(computers.entries(number));
        }
        if (mirrors.rate(number) > 0) return SignalLevel.MAX;
        return network.cableRate(number) > 0 ? SignalLevel.MAX : SignalLevel.NONE;
    }

    /** A phone's or a computer's signal, as Lua names it. */
    public String signal(int number) {
        return levelOf(number).name()
            .toLowerCase(Locale.ROOT);
    }

    /** Forgets the senders whose streams ran out. */
    void expire() {
        long ticks = clock.ticks();
        sending.values()
            .removeIf(stream -> stream.until() <= ticks);
    }

    void clear() {
        deliveries.clear();
    }
}
