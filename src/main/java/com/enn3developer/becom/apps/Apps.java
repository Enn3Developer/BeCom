package com.enn3developer.becom.apps;

import net.minecraft.server.MinecraftServer;

import com.enn3developer.becom.data.AppsSavedData;
import com.enn3developer.becom.logic.Tunables;
import com.enn3developer.becom.logic.app.AppLimits;
import com.enn3developer.becom.logic.app.java.JavaApps;
import com.enn3developer.becom.server.CallService;
import com.enn3developer.becom.server.CarriedPhones;
import com.enn3developer.becom.server.MeGrids;
import com.enn3developer.becom.server.NetworkService;
import com.enn3developer.becom.server.PhoneService;
import com.enn3developer.becom.server.RadioService;
import com.enn3developer.becom.server.VideoService;

/**
 * Phone apps on the server (how phone apps work): the app host and its runtimes, the data apps and computers send each
 * other, the computers with a BeCom Card and what they ask of phones, and the App Store. Made with the server's other
 * services, and ticked with them, each part in its turn.
 */
public final class Apps {

    public final AppHost host;
    public final DataNet net;
    public final StoreService store;
    public final Computers computers;
    public final Offers offers;
    final MeService me;

    private final AppClock clock;
    private final JavaApps registry = JavaApps.registry();
    private AppsSavedData data = new AppsSavedData(AppsSavedData.NAME);
    private final Tunables t;
    private long prunedOn = -1;

    public Apps(MinecraftServer server, Tunables t, PhoneService phones, CarriedPhones carried, CallService calls,
        RadioService radio, VideoService video, NetworkService network, MeGrids meGrids) {
        this.t = t;
        this.clock = new AppClock(server);
        Mirrors mirrors = new Mirrors(clock);
        this.me = new MeService(t, clock);
        this.computers = new Computers(t, phones, carried, calls, network, meGrids, clock, () -> data);
        this.net = new DataNet(t, phones, carried, calls, network, computers, mirrors, clock);
        this.host = new AppHost(
            t,
            phones,
            carried,
            calls,
            radio,
            video,
            net,
            computers,
            clock,
            () -> data,
            registry,
            me);
        this.store = new StoreService(t, phones, calls, net, mirrors, clock, () -> data);
        store.setHost(host);
        host.setStore(store);
        this.offers = new Offers(t, phones, carried, calls, computers, store, host, registry, clock, () -> data);
    }

    public void attach(AppsSavedData data) {
        this.data = data;
        data.setLimits(AppLimits.of(t));
        data.onMade(host::preinstall);
        host.loaded();
        store.listMods(registry.all());
    }

    /** Goes up whenever anything a phone screen shows of apps changes. */
    public long version() {
        return clock.version() + data.store()
            .version();
    }

    public void tick() {
        clock.tick();
        net.deliverDue(host::deliver);
        host.updateMachines();
        me.tick();
        if (clock.ticks() % AppClock.TICKS_PER_SECOND == 0) everySecond();
    }

    private void everySecond() {
        long today = clock.totalDay();
        if (today != prunedOn) {
            prunedOn = today;
            prune(today);
        }
        offers.expire();
        net.expire();
        store.expireMirrors();
        store.checkDownloads();
        host.saveStats();
        host.everySecond();
    }

    /**
     * Once a day: a computer that hasn't run for {@code computerForgetDays} gives its number back, and the apps and
     * files of numbers that no longer exist go.
     */
    private void prune(long today) {
        computers.forgetStale(today);
        host.forgetGonePhones();
        computers.forgetGoneSeen();
    }

    public void stopAll() {
        host.stopAll();
        net.clear();
        offers.clear();
    }
}
