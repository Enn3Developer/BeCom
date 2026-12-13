package com.enn3developer.becom.apps;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import net.minecraft.entity.player.EntityPlayerMP;

import com.enn3developer.becom.BeCom;
import com.enn3developer.becom.data.AppsSavedData;
import com.enn3developer.becom.logic.LevelScale;
import com.enn3developer.becom.logic.SignalLevel;
import com.enn3developer.becom.logic.Tunables;
import com.enn3developer.becom.logic.app.AppStore;
import com.enn3developer.becom.logic.app.DataLink;
import com.enn3developer.becom.logic.app.PhoneApps;
import com.enn3developer.becom.logic.app.java.JavaApp;
import com.enn3developer.becom.logic.net.CallGraph;
import com.enn3developer.becom.logic.phone.PhoneRecord;
import com.enn3developer.becom.quest.BeComQuests;
import com.enn3developer.becom.quest.QuestTask;
import com.enn3developer.becom.server.CallService;
import com.enn3developer.becom.server.Ownership;
import com.enn3developer.becom.server.PhoneService;

/**
 * The App Store on the server (how phone apps work): its apps, which each phone's owner sees and searches, the
 * mirrors that serve it, and the downloads that bring an app down through the mirror a phone reaches best, at its
 * route's rate, installing it once it's all there.
 */
public final class StoreService {

    /** Which store tab a phone shows: the most installed, the newest, or what it has installed. */
    public enum StoreTab {

        POPULAR,
        NEW,
        INSTALLED
    }

    /**
     * The best way from a phone or computer to the App Store: the mirror and the route to it, the KB/s that route has
     * free, and its level.
     */
    public record Reach(int mirror, int rate, SignalLevel level, CallGraph.DataRoute route) {}

    /** A store app on its way to a phone: from {@code mirror}, started at {@code from}, done at {@code until}. */
    private record Download(String id, int mirror, long from, long until, DataNet.Stream stream) {

        double progress(long now) {
            return until <= from ? 1 : Math.max(0, Math.min(1, (now - from) / (double) (until - from)));
        }
    }

    private final Tunables t;
    private final LevelScale levels;
    private final PhoneService phones;
    private final CallService calls;
    private final DataNet net;
    private final Mirrors mirrors;
    private final AppClock clock;
    private final Supplier<AppsSavedData> data;
    private AppHost host;

    // Each phone's download, one at a time; and each phone's or computer's reach, worked out once a second.
    private final Map<Integer, Download> downloads = new HashMap<>();
    private final Map<Integer, Reach> reaches = new HashMap<>();
    private final Map<Integer, Long> reachedAt = new HashMap<>();
    // Downloads each mirror has served on the day in [0], as [day, count].
    private final Map<Integer, long[]> served = new HashMap<>();

    StoreService(Tunables t, PhoneService phones, CallService calls, DataNet net, Mirrors mirrors, AppClock clock,
        Supplier<AppsSavedData> data) {
        this.t = t;
        this.levels = t.levelScale();
        this.phones = phones;
        this.calls = calls;
        this.net = net;
        this.mirrors = mirrors;
        this.clock = clock;
        this.data = data;
    }

    /** The phones' apps, where a finished download installs. */
    void setHost(AppHost host) {
        this.host = host;
    }

    public AppStore store() {
        return data.get()
            .store();
    }

    /**
     * The world's store was loaded: the mods' apps registered this time are listed, and those whose mods are gone
     * aren't (docs/app-api.md §3.4).
     */
    void listMods(Collection<JavaApp> apps) {
        Set<String> listed = new HashSet<>();
        long now = System.currentTimeMillis();
        for (JavaApp app : apps) {
            AppStore.Entry before = store().get(app.id());
            if (before != null && !before.java()) BeCom.LOG.warn(
                "The App Store's {} by {} gives way to {}'s app of that id",
                app.id(),
                before.authorName(),
                app.modName());
            if (store().listMod(app.asManifest(), app.mod(), app.modName(), now)) listed.add(app.id());
        }
        store().unlistMods(listed);
        data.get()
            .markDirty();
    }

    /** Hides an app from the store for everyone, or shows it again; false when there's no such app. */
    public boolean moderate(String id, boolean hidden) {
        boolean done = store().setHidden(id, hidden);
        if (done) data.get()
            .markDirty();
        return done;
    }

    /** Takes an app out of the store for good: its id can't be published again. Phones that have it keep it. */
    public boolean removeFromStore(String id) {
        boolean done = store().remove(id);
        if (done) data.get()
            .markDirty();
        return done;
    }

    /** Whether the owner of phone {@code number} sees {@code entry}: a team's app is for its author's team. */
    public boolean sees(int number, AppStore.Entry entry) {
        if (!entry.team()) return true;
        PhoneRecord record = phones.record(number);
        return record != null && Ownership.sameTeam(entry.author(), record.owner());
    }

    /**
     * The holder reports a store app to the operators, once each, {@code why} in the server's log: null when it's
     * reported, else a reason code.
     */
    public String report(EntityPlayerMP player, int number, String id, String why) {
        AppStore.Entry entry = store().get(id);
        if (entry == null || !sees(number, entry)) return "no_such_app";
        if (!store().report(id, player.getUniqueID())) return "refused";
        data.get()
            .markDirty();
        BeCom.LOG.info(
            "{} reported the store app {} by {}{}",
            player.getCommandSenderName(),
            id,
            entry.authorName(),
            why == null || why.isEmpty() ? "" : ": " + why);
        Chat.tell(player, "becom.apps.reported", entry.name());
        return null;
    }

    /** A page's worth of the store: as many apps as a query answers with. */
    public static final int PAGE_ROWS = 5;

    /**
     * What phone {@code number} finds in the store on {@code tab} for {@code text}: on the installed tab what it has
     * from the store, {@code installed}, still in it; else what its owner sees, the most installed or the newest first.
     */
    public List<AppStore.Entry> find(int number, String text, StoreTab tab, Set<String> installed) {
        if (tab == StoreTab.INSTALLED) {
            List<AppStore.Entry> found = new ArrayList<>();
            for (AppStore.Entry e : store().search(text, AppStore.Order.POPULAR, e -> sees(number, e)))
                if (installed.contains(e.id())) found.add(e);
            return found;
        }
        return store()
            .search(text, tab == StoreTab.NEW ? AppStore.Order.NEW : AppStore.Order.POPULAR, e -> sees(number, e));
    }

    /**
     * Downloads an app from the App Store, through the mirror the phone reaches best, at its route's rate: it installs
     * when it's all there. Null when it started, else a reason code.
     */
    public String installFromStore(EntityPlayerMP player, int number, String id) {
        AppStore.Entry entry = store().get(id);
        if (entry == null || entry.hidden() && !player.mcServer.getConfigurationManager()
            .func_152596_g(player.getGameProfile())) return "no_such_app";
        if (!sees(number, entry)) return "no_such_app";
        if (downloads.containsKey(number)) return "busy";
        Reach reach = reachNow(number, ownerOf(number));
        if (reach == null) return "no_mirror";
        long ticks = clock.ticks();
        int ticksTaken = Math.max(1, DataLink.ticks(store().sizeOf(entry), reach.rate()));
        downloads.put(
            number,
            new Download(id, reach.mirror(), ticks, ticks + ticksTaken, net.open(reach.rate(), reach.route())));
        long[] count = served.computeIfAbsent(reach.mirror(), m -> new long[2]);
        if (count[0] != clock.day()) {
            count[0] = clock.day();
            count[1] = 0;
        }
        count[1]++;
        clock.changed();
        return null;
    }

    /** A download is all there: it installs, as it is in the store now. */
    private void finishDownload(int number, String id) {
        EntityPlayerMP player = host.holderOf(number);
        AppStore.Entry entry = store().get(id);
        if (player == null || entry == null || !sees(number, entry)) return;
        // Hidden while it came down: only an operator still gets it, as only they could start it.
        if (entry.hidden() && !player.mcServer.getConfigurationManager()
            .func_152596_g(player.getGameProfile())) return;
        PhoneApps.Installed result = entry.java()
            ? host.install(number, entry.manifest(), entry.mod(), entry.authorName(), PhoneApps.Origin.STORE)
            : host.install(number, entry.files(), entry.authorName(), PhoneApps.Origin.STORE);
        Chat.tell(
            player,
            "becom.apps.installed." + result.name()
                .toLowerCase(Locale.ROOT),
            entry.name(),
            t.appsPerPhone());
        // Only a first install counts for the store's ranking, not installing the same app again.
        if (result == PhoneApps.Installed.NEW) store().installed(id);
        if (result == PhoneApps.Installed.NEW || result == PhoneApps.Installed.UPDATED) {
            BeComQuests.complete(QuestTask.APP_INSTALL, java.util.List.of(player.getUniqueID()));
        }
        data.get()
            .markDirty();
        clock.changed();
    }

    // region Mirrors

    /** A working mirror on cable says so each tick, with whose it is and whether it serves its owner's team alone. */
    public void mirrorHeard(int number, UUID owner, boolean locked) {
        mirrorHeard(number, owner, locked, 0);
    }

    /** A working mirror says so each tick, as above, and serves at {@code rate} KB/s, or its cable's at 0. */
    public void mirrorHeard(int number, UUID owner, boolean locked, int rate) {
        mirrors.heard(number, owner, locked, rate);
    }

    /** A mirror was broken: what it was serving stops. */
    public void mirrorGone(int number) {
        mirrors.gone(number);
        served.remove(number);
        checkDownloads();
    }

    /** What a mirror serves: [downloads now, downloads today]. */
    public int[] mirrorLoad(int number) {
        int now = 0;
        for (Download download : downloads.values()) if (download.mirror() == number) now++;
        long[] count = served.get(number);
        return new int[] { now, count == null || count[0] != clock.day() ? 0 : (int) count[1] };
    }

    /** How a phone reaches the App Store, as of the last second: null when no working mirror is in reach. */
    public Reach reach(int number) {
        long ticks = clock.ticks();
        Long at = reachedAt.get(number);
        if (at == null || ticks - at >= AppClock.TICKS_PER_SECOND) {
            reachedAt.put(number, ticks);
            Reach reach = reachNow(number, ownerOf(number));
            if (reach == null) reaches.remove(number);
            else reaches.put(number, reach);
        }
        return reaches.get(number);
    }

    /** How far a phone's download is, 0 to 1, and which app it is; null when it isn't downloading. */
    public Map.Entry<String, Double> download(int number) {
        Download download = downloads.get(number);
        return download == null ? null : Map.entry(download.id(), download.progress(clock.ticks()));
    }

    /**
     * The mirror {@code number} reaches fastest now, serving {@code user}, and its route; null for none. Data already
     * on the way takes its share of each link.
     */
    Reach reachNow(int number, UUID user) {
        Reach best = null;
        for (Map.Entry<Integer, Mirrors.Mirror> entry : mirrors.all()
            .entrySet()) {
            Mirrors.Mirror mirror = entry.getValue();
            if (mirror.locked() && !Ownership.sameTeam(mirror.owner(), user)) continue;
            int at = entry.getKey();
            CallGraph.DataRoute path = calls.dataRoute(number, at, net::dataOn);
            if (!path.routed()) continue;
            SignalLevel level = levels.levelOf(path.width());
            if (level == SignalLevel.NONE) continue;
            int rate = Math
                .min(Math.min(DataLink.rate(net.rateOf(number), net.rateOf(at)), t.radioRate(level)), path.free());
            if (rate > 0 && (best == null || rate > best.rate())) best = new Reach(at, rate, level, path);
        }
        return best;
    }

    private UUID ownerOf(int number) {
        PhoneRecord record = phones.record(number);
        return record == null ? null : record.owner();
    }

    /** Forgets the mirrors that went quiet. */
    void expireMirrors() {
        mirrors.expire();
    }

    /** Finishes the downloads that are all there, and stops those whose mirror or route to it is gone. */
    void checkDownloads() {
        long ticks = clock.ticks();
        for (Iterator<Map.Entry<Integer, Download>> it = downloads.entrySet()
            .iterator(); it.hasNext();) {
            Map.Entry<Integer, Download> entry = it.next();
            int number = entry.getKey();
            Download download = entry.getValue();
            boolean lost = !mirrors.has(download.mirror())
                || levels.levelOf(calls.width(number, download.mirror())) == SignalLevel.NONE;
            if (lost) {
                it.remove();
                net.close(download.stream());
                EntityPlayerMP holder = host.holderOf(number);
                if (holder != null) Chat.tell(holder, "becom.apps.download_lost");
                clock.changed();
            } else if (download.until() <= ticks) {
                it.remove();
                net.close(download.stream());
                finishDownload(number, download.id());
                clock.changed();
            }
        }
    }

    // endregion
}
