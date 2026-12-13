package com.enn3developer.becom.apps;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentText;

import com.enn3developer.becom.BeCom;
import com.enn3developer.becom.api.Use;
import com.enn3developer.becom.apps.builtin.BuiltIns;
import com.enn3developer.becom.data.AppsSavedData;
import com.enn3developer.becom.item.ItemCarriedPhone;
import com.enn3developer.becom.logic.PhoneNumbers;
import com.enn3developer.becom.logic.SignalLevel;
import com.enn3developer.becom.logic.Tunables;
import com.enn3developer.becom.logic.app.Acks;
import com.enn3developer.becom.logic.app.AppLogs;
import com.enn3developer.becom.logic.app.AppManifest;
import com.enn3developer.becom.logic.app.AppMemory;
import com.enn3developer.becom.logic.app.AppPackage;
import com.enn3developer.becom.logic.app.AppStore;
import com.enn3developer.becom.logic.app.AppTimers;
import com.enn3developer.becom.logic.app.AppTree;
import com.enn3developer.becom.logic.app.Clicks;
import com.enn3developer.becom.logic.app.Inbox;
import com.enn3developer.becom.logic.app.Notices;
import com.enn3developer.becom.logic.app.PhoneAppData;
import com.enn3developer.becom.logic.app.PhoneApps;
import com.enn3developer.becom.logic.app.Values;
import com.enn3developer.becom.logic.app.java.DiskFiles;
import com.enn3developer.becom.logic.app.java.JavaApp;
import com.enn3developer.becom.logic.app.java.JavaApps;
import com.enn3developer.becom.logic.app.java.JavaRound;
import com.enn3developer.becom.logic.app.java.JavaWorkers;
import com.enn3developer.becom.logic.phone.PhoneKind;
import com.enn3developer.becom.logic.phone.PhoneRecord;
import com.enn3developer.becom.packet.BeComPackets;
import com.enn3developer.becom.packet.HudPacket;
import com.enn3developer.becom.quest.BeComQuests;
import com.enn3developer.becom.quest.QuestTask;
import com.enn3developer.becom.server.CallService;
import com.enn3developer.becom.server.CarriedPhones;
import com.enn3developer.becom.server.PhoneHandle;
import com.enn3developer.becom.server.PhoneService;
import com.enn3developer.becom.server.RadioService;
import com.enn3developer.becom.server.VideoService;

/**
 * The app host (docs/app-api.md §1.1): every phone's installed apps and what they may use, the app on its screen and
 * what it shows, the messages waiting for its apps and the verdicts their senders wait on, their notifications, logs
 * and timers, and when its apps run: while one is on screen, or, for a background app, when a message waits for it, at
 * most once a while. Its runtimes run a phone's apps a round at a time: BeCom OS all its Lua apps, through
 * {@link #round}, and the Java runtime each Java app on a worker of its own. Only the host touches the world, and it
 * doesn't care which runtime an app is on.
 */
public final class AppHost {

    // How often the apps' daily stats and logs are saved, when nothing else saves them sooner.
    private static final long STATS_SAVE_TICKS = 60 * AppClock.TICKS_PER_SECOND;
    private static final long CHAT_EVERY_TICKS = 5 * AppClock.TICKS_PER_SECOND;
    private static final long STORAGE_READ_TICKS = 5 * AppClock.TICKS_PER_SECOND;
    /** The messages one round hands a runtime; the rest wait for the next. */
    static final int ROUND_MESSAGES = 64;
    // A crash's traceback lines kept in the app's log.
    private static final int TRACE_LINES = 8;
    private static final int MAX_ERROR = 160;
    private static final String[] LEVEL_NAMES = { "none", "low", "medium", "high", "max" };
    private static byte[] schema;

    /** How the open app stands: loading, showing its widgets, unable to run, or crashed. */
    public enum State {
        LOADING,
        RUNNING,
        UNREACHABLE,
        CRASHED
    }

    /** What the app open on a phone shows. */
    public record Screen(String id, State state, AppTree.Node page, long rev, String error) {

        /** No page: the app loads, crashed or can't be reached. */
        static Screen without(String id, State state, String error) {
            return new Screen(id, state, null, 0, error);
        }
    }

    /** A yes or no the app on screen asks its holder (docs/app-api.md §6.2). */
    public record Question(long id, String title, String text) {}

    private final Tunables t;
    private final PhoneService phones;
    private final CarriedPhones carried;
    private final CallService calls;
    private final DataNet net;
    private final Computers computers;
    private final AppClock clock;
    private final Supplier<AppsSavedData> data;
    private final LuaRuntime lua;
    private final JavaRuntime java;
    private final JavaApps registry;
    private final Services services;
    private final SystemUses uses;
    private final AppEffects effects;

    private final Map<Integer, LivePhone> live = new HashMap<>();
    // When each phone's app last got data, in the world's total time, which clients have too: keyed number:id.
    private final Map<String, Long> lastData = new HashMap<>();
    // How much of the phone's storage files take, read from disk now and then: keyed number:id, or number for the
    // whole phone; [bytes, tick read].
    private final Map<String, long[]> storageUsed = new HashMap<>();
    private long questions;
    private boolean statsChanged;
    // A Java round's outbox is being applied: rounds it makes work for go once it has been.
    private boolean applying;

    AppHost(Tunables t, PhoneService phones, CarriedPhones carried, CallService calls, RadioService radio,
        VideoService video, DataNet net, Computers computers, AppClock clock, Supplier<AppsSavedData> data,
        JavaApps registry, MeService me) {
        this.t = t;
        this.phones = phones;
        this.carried = carried;
        this.calls = calls;
        this.net = net;
        this.computers = computers;
        this.clock = clock;
        this.data = data;
        this.lua = new LuaRuntime(t, clock, this);
        this.java = new JavaRuntime(t, registry);
        this.registry = registry;
        this.services = new Services(t, phones, this);
        this.uses = new SystemUses(
            this,
            phones,
            new RadioUse(radio, clock),
            new PeopleUse(phones, calls, this),
            new CallsUse(calls, video, phones, this),
            new SettingsUse(phones, calls, carried, this),
            new AppsUse(t, carried, this),
            new StoreUse(this),
            new MeUse(me, this, clock));
        this.effects = new AppEffects(t, calls, net, clock, this, services, registry, uses);
        carried.setApps(lua::running, this::billed, java::owed);
    }

    /** The App Store, which {@code net.storeSpeed} reads its reach from. */
    void setStore(StoreService store) {
        effects.setStore(store);
        uses.store.setStore(store);
    }

    /** The apps of the store page phone {@code number}'s apps were last shown, whose icons their pages draw. */
    public List<AppStore.Entry> shownInStore(int number) {
        return uses.store.shown(number);
    }

    /** A phone's call changed: its apps with {@code calls} hear it as the tick ends (docs/app-api.md §4.2). */
    public void callChanged(int number) {
        uses.calls.changed(number);
    }

    // region Queries for the phone screen

    public List<PhoneApps.App> installed(int number) {
        PhoneAppData phone = appsOf(number);
        return phone == null ? List.of()
            : phone.apps()
                .all();
    }

    public PhoneApps.App app(int number, String id) {
        PhoneAppData phone = appsOf(number);
        return phone == null ? null
            : phone.apps()
                .get(id);
    }

    /**
     * What's kept of phone {@code number}'s apps, null when nothing is: a carried phone's is made at the first look,
     * with BeCom's own apps on it unless it's rooted (docs/app-api.md §3.4).
     */
    private PhoneAppData appsOf(int number) {
        PhoneAppData kept = data.get()
            .phoneIfAny(number);
        return kept != null || !carried(number) ? kept
            : data.get()
                .phone(number);
    }

    private boolean carried(int number) {
        PhoneRecord record = phones.record(number);
        return record != null && record.kind()
            .carried();
    }

    /** The bytes installed app {@code app} takes of phone {@code number}'s disk (docs/app-api.md §3.5). */
    public int size(int number, PhoneApps.App app) {
        return data.get()
            .apps(number)
            .sizeOf(app);
    }

    /** Whether installed app {@code app} is a mod's whose mod is gone: it stays, greyed out, until the mod is back. */
    public boolean missing(PhoneApps.App app) {
        return java.trouble(app) == JavaRuntime.Trouble.MISSING;
    }

    public Screen screen(int number) {
        LivePhone phone = live.get(number);
        return phone == null ? null : phone.screen;
    }

    /** The question the app on screen asks its holder, or null. */
    public Question question(int number) {
        LivePhone phone = live.get(number);
        LivePhone.Confirm c = phone == null ? null : phone.confirm;
        return c == null ? null : new Question(c.id(), c.title(), c.text());
    }

    /** App {@code id}'s unread notifications on phone {@code number}: its tile's badge (docs/app-api.md §8.7). */
    public int unread(int number, String id) {
        PhoneAppData phone = data.get()
            .phoneIfAny(number);
        return phone == null ? 0
            : phone.notices()
                .count(id);
    }

    /** The home screen's cards: the newest {@code homeNotices} unread notifications of the phone's, newest last. */
    public List<Notices.Notice> cards(int number) {
        PhoneAppData phone = data.get()
            .phoneIfAny(number);
        return phone == null ? List.of()
            : phone.notices()
                .newest(t.homeNotices());
    }

    /** When phone {@code number}'s app {@code id} last got data, in the world's total time; 0 for never. */
    public long lastData(int number, String id) {
        return lastData.getOrDefault(number + ":" + id, 0L);
    }

    /** The bytes phone {@code number}'s app {@code id} keeps in its own storage, as of a few seconds ago. */
    public long storageUsed(int number, String id) {
        return cachedSize(number + ":" + id, () -> PhoneMachine.filesSize(number, id));
    }

    /**
     * The bytes left on phone {@code number}'s disk, as of a few seconds ago: what neither the installed apps nor their
     * files take (docs/app-api.md §3.5).
     */
    public long storageFree(int number) {
        long apps = data.get()
            .apps(number)
            .size();
        long files = cachedSize(Integer.toString(number), () -> PhoneMachine.storageSize(number));
        return Math.max(0, (long) t.phoneStorageKB() * 1024 - apps - files);
    }

    private long cachedSize(String key, Supplier<Long> read) {
        long[] used = storageUsed.get(key);
        if (used == null || clock.ticks() - used[1] > STORAGE_READ_TICKS) {
            used = new long[] { read.get(), clock.ticks() };
            storageUsed.put(key, used);
        }
        return used[0];
    }

    // endregion

    // region The phone screen's actions

    /**
     * The holder opened an app, from its tile or, {@code notice} naming it, one of its home cards: it comes on screen,
     * every notification it has is read, and its phone runs.
     */
    public void open(EntityPlayerMP player, int number, String id, String notice) {
        PhoneApps.App app = app(number, id);
        if (app == null || ringing(number) && !keeps(number, id)) return;
        LivePhone phone = live(number);
        if (phone.foreground != null && !phone.foreground.equals(id)) close(number);
        phone.foreground = id;
        phone.view = null;
        phone.backSent = false;
        phone.screen = Screen.without(id, State.LOADING, "");
        List<Notices.Notice> read = data.get()
            .phone(number)
            .notices()
            .read(id);
        if (!read.isEmpty()) phone.justRead.put(id, read);
        clock.changed();
        JavaRuntime.Trouble trouble = java.trouble(app);
        if (trouble != null) phone.screen = Screen.without(id, State.CRASHED, troubleText(app, trouble));
        else if (!run(number, player, app)) phone.screen = Screen.without(id, State.UNREACHABLE, "");
        Map<Object, Object> open = message("app.open");
        for (Notices.Notice n : read) if (n.key()
            .equals(notice)) open.put("notice", notice);
        enqueue(number, id, Inbox.ON, open, 0, true, null);
    }

    /** What the screen says of a Java app that can't run. */
    private static String troubleText(PhoneApps.App app, JavaRuntime.Trouble trouble) {
        return trouble == JavaRuntime.Trouble.MISSING ? "needs " + app.author() : "hung";
    }

    /** Has phone {@code number} run, for {@code app} on its screen; false when it can't. */
    private boolean run(int number, EntityPlayerMP holder, PhoneApps.App app) {
        if (!mayRun(number, holder)) return false;
        LivePhone phone = live(number);
        phone.awake = true;
        if (app.java() || lua.machine(number) != null) return true;
        phone.luaFailed = lua.start(number, holder) == null;
        return !phone.luaFailed;
    }

    /** The holder left the app, or closed the phone's screen. */
    public void close(int number) {
        LivePhone phone = live.get(number);
        if (phone == null || phone.foreground == null) return;
        String id = phone.foreground;
        phone.foreground = null;
        phone.screen = null;
        phone.view = null;
        phone.backSent = false;
        unask(number, phone, "not_foreground");
        enqueue(number, id, Inbox.ON, message("app.close"), 0, false, null);
        clock.changed();
    }

    /**
     * The holder pressed Back in the app: a question it asked is answered no; otherwise the app hears of it, and its
     * round says whether it stays open (docs/app-api.md §4.4). An app that can't run closes at once.
     */
    public void back(int number) {
        LivePhone phone = live.get(number);
        if (phone == null || phone.foreground == null) return;
        if (phone.confirm != null) {
            answer(number, phone.confirm.id(), false);
            return;
        }
        PhoneApps.App app = app(number, phone.foreground);
        PhoneMachine machine = lua.machine(number);
        boolean runs = app != null && (app.java() || machine != null && machine.ready());
        if (!runs || phone.screen == null || phone.screen.state() != State.RUNNING) {
            if (!keeps(number, phone.foreground)) close(number);
            return;
        }
        enqueue(number, phone.foreground, Inbox.ON, message("app.back"), 0, true, null);
    }

    /** A key pressed in the app, with no text field taking it (docs/app-api.md §4.4). */
    public void key(int number, String typed, int code, boolean shift) {
        LivePhone phone = live.get(number);
        if (phone == null || phone.foreground == null) return;
        Map<Object, Object> key = message("app.key");
        key.put("char", typed);
        key.put("code", (long) code);
        key.put("shift", shift);
        enqueue(number, phone.foreground, Inbox.ON, key, 0, true, null);
    }

    /** A widget of the app on screen was clicked: it sends what it sends, if it still can (docs/app-api.md §4.3). */
    public void event(int number, String id, String widget, String value) {
        LivePhone phone = live.get(number);
        if (phone == null || !id.equals(phone.foreground) || phone.view == null || phone.confirm != null) return;
        Map<Object, Object> msg = Clicks
            .message(phone.view, phone.rev, AppTree.cap(widget, Clicks.MAX_ID), AppTree.cap(value, AppTree.MAX_TEXT));
        if (msg != null) enqueue(number, id, Inbox.ON, msg, 0, true, null);
    }

    /** The holder answered the question {@code id} the app on screen asked. */
    public void answer(int number, long id, boolean yes) {
        LivePhone phone = live.get(number);
        LivePhone.Confirm c = phone == null ? null : phone.confirm;
        if (c == null || c.id() != id) return;
        phone.confirm = null;
        result(number, c.app(), c.result(), "phone.confirm", null, Map.of("yes", yes));
        clock.changed();
    }

    /** Switches what an installed app may use on or off, from its settings page; it hears of it next round. */
    public void setAllowed(int number, String id, Use use, boolean on) {
        PhoneAppData phone = data.get()
            .phoneIfAny(number);
        PhoneApps.App app = phone == null ? null
            : phone.apps()
                .get(id);
        if (app == null || use == null) return;
        phone.apps()
            .replace(app.withAllowed(use, on));
        if (use == Use.NOTIFY && !on) phone.notices()
            .clearAll(id);
        Map<Object, Object> allowed = message("app.allowed");
        allowed.put("use", use.word());
        allowed.put("on", on);
        enqueue(number, id, Inbox.ON, allowed, 0, false, null);
        data.get()
            .markDirty();
        clock.changed();
    }

    public void setBackground(int number, String id, boolean on) {
        setAllowed(number, id, Use.BACKGROUND, on);
    }

    /**
     * Uninstalls an app, and everything kept of it: its files, notifications, log, timers, memory and waiting
     * messages. The system's stay (docs/app-api.md §9.1): false for one of them, or for no such app.
     */
    public boolean uninstall(int number, String id) {
        PhoneAppData phone = data.get()
            .phoneIfAny(number);
        PhoneApps.App app = phone == null ? null
            : phone.apps()
                .get(id);
        if (app == null || system(app)) return false;
        List<Inbox.Entry> waiting = phone.uninstall(id);
        if (waiting == null) return false;
        LivePhone l = live.get(number);
        if (l != null && id.equals(l.foreground)) close(number);
        if (l != null) setHud(l, id, List.of());
        // Their senders hear the app is gone; what the app itself was waiting on has nobody left to tell.
        for (Inbox.Entry entry : waiting) if (entry.ack() != 0) verdict(number, entry.ack(), "no_such_app");
        data.get()
            .acks()
            .forget(number, id);
        services.forget(number, id);
        uses.me.forget(number, id);
        PhoneMachine.forgetFiles(number, id);
        data.get()
            .markDirty();
        clock.changed();
        return true;
    }

    // endregion

    // region Installs

    /**
     * BeCom's own apps go on every unrooted carried phone (docs/app-api.md §3.4, §9.1): those it lacks, made now, as
     * its data is made or the world loads. They're the system's, before every other app. Returns whether any went on.
     */
    boolean preinstall(int number, PhoneAppData kept) {
        if (!carried(number) || rooted(number)) return false;
        List<AppManifest> own = new ArrayList<>();
        String modName = null;
        for (String id : BuiltIns.IDS) {
            JavaApp code = registry.get(id);
            if (code == null) continue;
            own.add(code.asManifest());
            modName = code.modName();
        }
        if (own.isEmpty() || !kept.apps()
            .preinstall(own, BeCom.MODID, modName)) return false;
        data.get()
            .markDirty();
        clock.changed();
        return true;
    }

    /**
     * Installs Lua app {@code files} on phone {@code number}, as {@link PhoneApps#install} says, unless a mod's app has
     * its id; one updated on screen redraws.
     */
    PhoneApps.Installed install(int number, AppPackage files, String author, PhoneApps.Origin origin) {
        AppManifest manifest = AppManifest.parse(files.main());
        if (manifest != null && java.registered(manifest.id())) return PhoneApps.Installed.RESERVED;
        PhoneApps.Installed result = data.get()
            .apps(number)
            .install(files, author, origin, PhoneMachine.storageSize(number));
        return installed(number, manifest, result);
    }

    /**
     * Installs mod {@code mod}'s app {@code manifest}, as {@link #install(int, AppPackage, String, PhoneApps.Origin)}.
     */
    PhoneApps.Installed install(int number, AppManifest manifest, String mod, String modName, PhoneApps.Origin origin) {
        PhoneApps.Installed result = data.get()
            .apps(number)
            .install(manifest, mod, modName, origin, PhoneMachine.storageSize(number));
        // Its next round cold-starts it: its memory goes with the version it was.
        if (result == PhoneApps.Installed.UPDATED) kept(number).memory(manifest.id())
            .wipe();
        return installed(number, manifest, result);
    }

    private PhoneApps.Installed installed(int number, AppManifest manifest, PhoneApps.Installed result) {
        if (result != PhoneApps.Installed.NEW && result != PhoneApps.Installed.UPDATED) return result;
        data.get()
            .markDirty();
        clock.changed();
        LivePhone phone = live.get(number);
        // The new version cold starts, and shows itself at once.
        if (phone != null && manifest != null
            && manifest.id()
                .equals(phone.foreground)) {
            phone.view = null;
            phone.screen = Screen.without(phone.foreground, State.LOADING, "");
            enqueue(number, phone.foreground, Inbox.ON, message("app.open"), 0, true, null);
        }
        return result;
    }

    /**
     * The owner of rooted phone {@code number} chose which root uses of {@code asked} app {@code id} has: those in
     * {@code granted} (docs/app-api.md §7.1). It's just installed or updated, so its next start reads them.
     */
    void grant(int number, String id, int asked, int granted) {
        PhoneApps.App app = app(number, id);
        if (app == null || asked == 0) return;
        kept(number).apps()
            .replace(app.granted(asked, granted));
        markDirty();
        clock.changed();
    }

    /**
     * Roots or unroots phone {@code number} (docs/app-api.md §7.1), which wipes it: every app goes, with everything
     * kept of it and the files it kept, and its senders hear so; the phone's calls, blocked list and settings go too.
     * Unrooted, it has BeCom's own apps again, freshly installed; rooted, none at all.
     */
    void root(int number, boolean rooted) {
        PhoneRecord record = phones.record(number);
        if (record == null) return;
        PhoneAppData kept = data.get()
            .phoneIfAny(number);
        if (kept != null) {
            for (Inbox.Entry entry : kept.inbox()
                .take(Integer.MAX_VALUE, id -> true)) if (entry.ack() != 0) verdict(number, entry.ack(), "no_such_app");
            for (PhoneApps.App app : kept.apps()
                .all()) {
                data.get()
                    .acks()
                    .forget(number, app.id());
                services.forget(number, app.id());
            }
        }
        stop(number);
        live.remove(number);
        hudSent.values()
            .removeIf(sent -> sent.number() == number);
        uses.forget(number);
        String key = Integer.toString(number);
        lastData.keySet()
            .removeIf(k -> k.startsWith(key + ":"));
        storageUsed.keySet()
            .removeIf(k -> k.equals(key) || k.startsWith(key + ":"));
        PhoneMachine.forgetStorage(number);
        record.setRooted(rooted);
        record.wipe();
        phones.registry()
            .changed();
        EntityPlayerMP holder = holderOf(number);
        ItemStack stack = holder == null ? null : new PhoneHandle.CarriedPhone(number).stack(holder);
        if (stack != null) {
            ItemCarriedPhone.wipe(stack);
            holder.inventory.markDirty();
            // Its stack shows it's rooted now, not at the next second.
            carried.refresh(holder);
        }
        // Made afresh as any phone's apps are: an unrooted phone's with BeCom's own on it.
        data.get()
            .wipe(number);
        clock.changed();
    }

    /**
     * The world's apps were loaded: each Java app takes its manifest as its mod registered it this time, and one whose
     * version changed is updated, so it cold-starts (docs/app-api.md §1.4).
     */
    void loaded() {
        AppsSavedData saved = data.get();
        boolean updated = false;
        for (int number : List.copyOf(saved.numbers())) {
            PhoneAppData kept = saved.phone(number);
            preinstall(number, kept);
            for (PhoneApps.App app : List.copyOf(
                kept.apps()
                    .all())) {
                JavaApp code = java.code(app);
                if (code == null || !kept.apps()
                    .registered(code.asManifest())) continue;
                kept.memory(app.id())
                    .wipe();
                updated = true;
            }
        }
        if (updated) saved.markDirty();
    }

    // endregion

    // region Lua rounds

    /**
     * BeCom OS is up on a phone: it takes rounds. Returns what its checks go by: the widget schema its {@code ui}
     * constructors check against, and the system's messages its handler trees do.
     */
    byte[] ready(PhoneMachine machine) {
        lua.ready(machine);
        live(machine.number).wakeSent = false;
        wake(machine.number);
        return schema();
    }

    private static synchronized byte[] schema() {
        if (schema == null) schema = Values.encode(Map.of("widgets", AppTree.schema(), "system", AppTree.system()));
        return schema;
    }

    /** An installed app's files by path, which BeCom OS loads it from; null when there's no such app. */
    Map<String, String> source(int number, String id) {
        PhoneApps.App app = app(number, id);
        return app == null || app.java() ? null
            : app.files()
                .files();
    }

    /**
     * BeCom OS's round on phone {@code number} (docs/app-api.md §10.1): applies what its apps did since the last, its
     * outbox, and hands back what waits for them, its inbox, with the snapshot their queries answer from.
     */
    byte[] round(int number, byte[] outbox) {
        LivePhone phone = live(number);
        phone.wakeSent = false;
        try {
            if (Values.decode(outbox) instanceof Map<?, ?>out) {
                loaded(number, phone, out);
                apply(number, phone, out);
                if (phone.backSent) {
                    phone.backSent = false;
                    if (!Boolean.TRUE.equals(out.get("consumed")) && !keeps(number, phone.foreground)) close(number);
                }
            }
        } catch (Values.Malformed e) {
            BeCom.LOG.warn("Phone {}'s BeCom OS sent a round that isn't one: {}", number, e.getMessage());
        }
        byte[] inbox = inbox(number, phone);
        // What one round couldn't take waits for the next, at once.
        wake(number);
        return inbox;
    }

    /** The Lua apps BeCom OS has loaded, which share its machine's draw. */
    private void loaded(int number, LivePhone phone, Map<?, ?> out) {
        if (!(out.get("loaded") instanceof Map<?, ?>loaded)) return;
        PhoneAppData kept = data.get()
            .phone(number);
        Set<String> ids = new HashSet<>();
        for (Object id : loaded.values()) if (id instanceof String s && lua(kept, s)
            && kept.apps()
                .get(s) != null)
            ids.add(s);
        phone.loaded = ids;
    }

    /** What BeCom OS's Lua apps wait for, a round's worth, and the snapshot their queries answer from. */
    private byte[] inbox(int number, LivePhone phone) {
        PhoneAppData kept = data.get()
            .phone(number);
        List<Inbox.Entry> taken = kept.inbox()
            .take(ROUND_MESSAGES, id -> lua(kept, id));
        Map<Object, Object> messages = new LinkedHashMap<>();
        Set<String> opened = new HashSet<>();
        for (Inbox.Entry entry : taken) {
            messages.put((long) messages.size() + 1, wire(entry));
            Object type = entry.message()
                .get("type");
            if ("app.open".equals(type)) opened.add(entry.app());
            if ("app.back".equals(type) && entry.app()
                .equals(phone.foreground)) phone.backSent = true;
        }
        if (!taken.isEmpty()) {
            data.get()
                .markDirty();
            // Its machine stays up a while for what they make it do, as for a wake.
            phone.luaUntil = clock.ticks() + (long) t.appAwakeSeconds() * AppClock.TICKS_PER_SECOND;
        }
        List<PhoneApps.App> apps = new ArrayList<>();
        long javaFiles = 0;
        for (PhoneApps.App app : kept.apps()
            .all()) {
            if (!app.java()) apps.add(app);
            else javaFiles += storageUsed(number, app.id());
        }
        // BeCom OS counts its own apps' files; the Java apps' it's told of.
        long elsewhere = kept.apps()
            .size() + javaFiles;
        Map<Object, Object> inbox = new LinkedHashMap<>();
        inbox.put("snapshot", snapshot(number, phone, kept, apps, opened, elsewhere));
        inbox.put("messages", messages);
        if (!phone.refused.isEmpty()) {
            inbox.put("refused", new LinkedHashMap<>(phone.refused));
            phone.refused.clear();
        }
        try {
            return Values.encode(inbox);
        } catch (Values.Malformed e) {
            // Only plain data goes in; a bug here mustn't jam the phone.
            BeCom.LOG.error("Phone {}'s round couldn't be written: {}", number, e.getMessage());
            return Values.encode(Map.of("snapshot", snapshot(number, phone, kept, apps, Set.of(), elsewhere)));
        }
    }

    // endregion

    // region Java rounds

    /**
     * Hands phone {@code number}'s Java apps what waits for them while it's awake, a round each, to every app whose
     * last round came back: their messages, and the one on screen its {@code timer.every}s due.
     */
    private void dispatch(int number) {
        LivePhone phone = live(number);
        if (!phone.awake || applying) return;
        PhoneAppData kept = data.get()
            .phone(number);
        Set<String> ids = new LinkedHashSet<>(
            kept.inbox()
                .apps(id -> java(kept, id)));
        if (phone.foreground != null && java(kept, phone.foreground)) ids.add(phone.foreground);
        for (String id : ids) submit(number, phone, kept, id);
    }

    /** Every awake phone's Java apps get what waits for them; each tick another phone goes first. */
    private void dispatchAll() {
        List<Integer> awake = new ArrayList<>();
        for (Map.Entry<Integer, LivePhone> entry : live.entrySet())
            if (entry.getValue().awake) awake.add(entry.getKey());
        if (awake.isEmpty()) return;
        // An app's rounds run one at a time on any phone: no phone always takes them first.
        Collections.rotate(awake, (int) (clock.ticks() % awake.size()));
        for (int number : awake) dispatch(number);
    }

    /** A round of Java app {@code id} on phone {@code number}, when it can run and has something to do. */
    private void submit(int number, LivePhone phone, PhoneAppData kept, String id) {
        PhoneApps.App app = kept.apps()
            .get(id);
        JavaApp code = app == null ? null : java.code(app);
        if (code == null || java.trouble(app) != null || java.busy(id)) return;
        File folder = PhoneMachine.dataFolder(number);
        if (folder == null) return;
        AppMemory memory = kept.memory(id);
        double now = (double) clock.worldTime() / AppClock.TICKS_PER_SECOND;
        boolean fire = id.equals(phone.foreground) && memory.shown()
            && memory.everies()
                .next() <= now;
        List<Inbox.Entry> taken = kept.inbox()
            .take(ROUND_MESSAGES, id::equals);
        if (taken.isEmpty() && !fire) return;
        List<Map<?, ?>> messages = new ArrayList<>();
        Set<String> opened = new HashSet<>();
        boolean back = false;
        for (Inbox.Entry entry : taken) {
            // A copy of its own for the worker, plain data through and through, as BeCom OS gets it.
            messages.add((Map<?, ?>) Values.decode(Values.encode(wire(entry))));
            Object type = entry.message()
                .get("type");
            if ("app.open".equals(type)) opened.add(id);
            if ("app.back".equals(type) && id.equals(phone.foreground)) back = true;
        }
        if (!taken.isEmpty()) data.get()
            .markDirty();
        long installed = kept.apps()
            .size();
        Map<?, ?> snapshot = (Map<?, ?>) Values
            .decode(Values.encode(snapshot(number, phone, kept, List.of(app), opened, installed)));
        JavaRound.Input in = new JavaRound.Input(
            snapshot,
            messages,
            memory.state(),
            memory.shown(),
            memory.everies()
                .copy(),
            now,
            fire,
            new DiskFiles(folder, (long) t.phoneStorageKB() * 1024 - installed),
            t.appStateKB() * 1024);
        java.submit(number, app, code, in, back);
    }

    /**
     * A Java app's round came back: its memory first, then its outbox, applied as BeCom OS's are, and what it cost.
     * One that came back after it was reported hung, or that the runtime itself failed, crashed the app instead; one
     * for an app uninstalled or reinstalled since is dropped.
     */
    private void finished(JavaWorkers.Done<JavaRuntime.Tag> done) {
        String id = done.app();
        int number = done.tag()
            .number();
        if (done.late()) java.cameBack(id);
        PhoneAppData kept = data.get()
            .phoneIfAny(number);
        PhoneApps.App app = kept == null ? null
            : kept.apps()
                .get(id);
        if (app == null) {
            // Uninstalled while it ran: what it wrote since goes too.
            PhoneMachine.forgetFiles(number, id);
            return;
        }
        if (app.seq() != done.tag()
            .seq()) return;
        LivePhone phone = live(number);
        AppMemory memory = kept.memory(id);
        if (done.late() || done.error() != null) {
            if (done.error() != null) BeCom.LOG.error("Phone {}'s app {} broke its runtime", number, id, done.error());
            memory.wipe();
            kept.apps()
                .replace(app.crashed());
            data.get()
                .markDirty();
            if (done.late()) log(number, id, AppLogs.Level.WARN, "its hung round came back: it starts afresh");
            else crashed(number, phone, id, "the runtime failed: " + done.error());
            dispatch(number);
            return;
        }
        JavaRound.Output out = done.output();
        memory.setEveries(
            done.tag()
                .everies());
        if (out.crashed()) memory.wipe();
        else if (out.state() != null) memory.setState(out.state());
        memory.setShown(out.shown());
        data.get()
            .markDirty();
        bill(number, kept, id, out.handled());
        long millis = done.nanos() / 1_000_000;
        if (java.timed(id, millis)) {
            log(number, id, AppLogs.Level.WARN, "slow: its round took " + millis + " ms, past " + t.appSlowMillis());
            BeCom.LOG.warn("Phone {}'s app {} took {} ms over a round", number, id, millis);
        }
        applying = true;
        try {
            apply(number, phone, out.outbox());
        } finally {
            applying = false;
        }
        // After what it started: a crash says why its next start comes.
        PhoneApps.App now = kept.apps()
            .get(id);
        if (out.crashed() && now != null) kept.apps()
            .replace(now.crashed());
        if (done.tag()
            .back() && id.equals(phone.foreground)
            && !Boolean.TRUE.equals(
                out.outbox()
                    .get("consumed"))
            && !keeps(number, id)) close(number);
        dispatch(number);
    }

    /** What a Java app's handled messages cost: its share for the Battery page, and its phone's to pay. */
    private void bill(int number, PhoneAppData kept, String id, int handled) {
        long eu = (long) handled * t.appMessageEU();
        PhoneApps.App app = kept.apps()
            .get(id);
        if (eu <= 0 || app == null) return;
        kept.apps()
            .replace(app.used(clock.day(), eu));
        java.bill(number, eu);
        // Stats only: saved with the next change, or within a minute; the screen shows them now.
        statsChanged = true;
        clock.changed();
    }

    /**
     * A Java app's round ran past {@code appHangSeconds} (docs/app-api.md §10.3): it's hung until that round comes
     * back. It shows as crashed on every phone, and what waits for it is answered, as nothing reaches it meanwhile.
     */
    private void hung(String id, int number) {
        BeCom.LOG.error(
            "Phone {}'s app {} hung: its round ran past {} s, and its worker is written off",
            number,
            id,
            t.appHangSeconds());
        log(number, id, AppLogs.Level.ERROR, "hung: its round ran past " + t.appHangSeconds() + " s");
        AppsSavedData saved = data.get();
        for (int n : List.copyOf(saved.numbers())) {
            PhoneAppData kept = saved.phone(n);
            if (kept.apps()
                .get(id) == null) continue;
            for (Inbox.Entry entry : kept.inbox()
                .forget(id)) if (entry.ack() != 0) verdict(n, entry.ack(), JavaRuntime.Trouble.HUNG.reason);
            LivePhone phone = live.get(n);
            if (phone != null && id.equals(phone.foreground)) {
                phone.view = null;
                unask(n, phone, "not_foreground");
                phone.screen = Screen.without(id, State.CRASHED, "hung");
            }
        }
        saved.markDirty();
        clock.changed();
    }

    // endregion

    // region Outboxes

    /** What a runtime's apps did, from its outbox: the same for both runtimes. */
    private void apply(int number, LivePhone phone, Map<?, ?> out) {
        PhoneAppData kept = data.get()
            .phone(number);
        for (Object o : Values.list(out.get("logs"))) {
            if (o instanceof Map<?, ?>line && line.get("app") instanceof String app
                && line.get("text") instanceof String text)
                log(number, app, AppLogs.Level.of(String.valueOf(line.get("level"))), text);
        }
        for (Object o : Values.list(out.get("started"))) {
            PhoneApps.App app = o instanceof String id ? kept.apps()
                .get(id) : null;
            if (app != null && app.start() != null) {
                kept.apps()
                    .replace(app.started());
                data.get()
                    .markDirty();
            }
        }
        for (Object o : Values.list(out.get("crashes"))) {
            if (o instanceof Map<?, ?>crash && crash.get("app") instanceof String app)
                crashed(number, phone, app, String.valueOf(crash.get("trace")));
        }
        for (Object o : Values.list(out.get("evicted"))) {
            if (o instanceof String app) log(number, app, AppLogs.Level.INFO, "evicted: the phone ran low on memory");
        }
        if (out.get("views") instanceof Map<?, ?>views) {
            for (Map.Entry<?, ?> view : views.entrySet())
                if (view.getKey() instanceof String app) show(number, phone, app, view.getValue());
        }
        if (out.get("huds") instanceof Map<?, ?>huds) {
            for (Map.Entry<?, ?> hud : huds.entrySet())
                if (hud.getKey() instanceof String app) hud(number, phone, app, hud.getValue());
        }
        for (Object o : Values.list(out.get("verdicts"))) {
            if (o instanceof Map<?, ?>v && v.get("ack") instanceof Long ack
                && v.get("verdict") instanceof String verdict) verdict(number, ack, verdict);
        }
        for (Object o : Values.list(out.get("effects"))) {
            if (o instanceof Map<?, ?>effect && effect.get("app") instanceof String app
                && kept.apps()
                    .get(app) != null)
                effects.apply(number, app, effect);
        }
    }

    /** The app on screen drew: its tree, checked, is what the phone shows now. One that isn't a tree crashes it. */
    private void show(int number, LivePhone phone, String id, Object tree) {
        PhoneApps.App app = app(number, id);
        if (app == null || !id.equals(phone.foreground)) return;
        AppTree.Node page;
        try {
            page = AppTree.page(
                tree,
                app.manifest()
                    .name(),
                allowed(number, app));
        } catch (AppTree.Invalid e) {
            refuse(number, phone, id, "view: " + e.getMessage());
            return;
        }
        phone.view = page;
        phone.rev++;
        Screen now = new Screen(id, State.RUNNING, page, phone.rev, "");
        if (!now.equals(phone.screen)) {
            phone.screen = now;
            clock.changed();
        }
    }

    /** An app's HUD panels, checked, kept for the phone's holder (docs/app-api.md §8.6). */
    private void hud(int number, LivePhone phone, String id, Object panels) {
        PhoneApps.App app = app(number, id);
        if (app == null || !app.allows(Use.HUD)) return;
        try {
            List<AppTree.Node> checked = AppTree.hud(panels instanceof Map<?, ?> ? panels : null, allowed(number, app));
            setHud(phone, id, checked);
        } catch (AppTree.Invalid e) {
            refuse(number, phone, id, "hud: " + e.getMessage());
        }
    }

    /**
     * A surface the app made isn't one: it crashes, as one that threw. BeCom OS is told to drop a Lua app; a Java
     * app's memory goes here and now.
     */
    private void refuse(int number, LivePhone phone, String id, String why) {
        PhoneAppData kept = kept(number);
        PhoneApps.App app = kept.apps()
            .get(id);
        if (app != null && app.java()) {
            kept.memory(id)
                .wipe();
            kept.apps()
                .replace(app.crashed());
            markDirty();
        } else {
            phone.refused.put(id, AppTree.cap(why, MAX_ERROR));
        }
        setHud(phone, id, List.of());
        crashed(number, phone, id, why);
    }

    private void crashed(int number, LivePhone phone, String id, String trace) {
        String[] lines = trace.split("\n");
        for (int i = 0; i < Math.min(lines.length, TRACE_LINES); i++)
            log(number, id, AppLogs.Level.ERROR, lines[i].trim());
        BeCom.LOG.debug("Phone {}'s app {} crashed: {}", number, id, trace);
        if (!id.equals(phone.foreground)) return;
        phone.view = null;
        unask(number, phone, "not_foreground");
        phone.screen = Screen.without(id, State.CRASHED, AppTree.cap(lines[0], MAX_ERROR));
        clock.changed();
    }

    /** A message as a round hands it over: whose, which tree's, the table, and its ack and effect when it has them. */
    private static Map<Object, Object> wire(Inbox.Entry entry) {
        Map<Object, Object> m = new LinkedHashMap<>();
        m.put("app", entry.app());
        m.put("tree", entry.tree());
        m.put("msg", entry.message());
        if (entry.ack() != 0) m.put("ack", entry.ack());
        if (entry.effect() != null) m.put("effect", entry.effect());
        return m;
    }

    /**
     * What the queries of a runtime's apps answer from this round (docs/app-api.md §6): {@code apps} are the ones it
     * runs, and {@code elsewhere} the bytes of the phone's disk it doesn't count itself.
     */
    private Map<Object, Object> snapshot(int number, LivePhone phone, PhoneAppData kept, List<PhoneApps.App> apps,
        Set<String> opened, long elsewhere) {
        Map<Object, Object> s = new LinkedHashMap<>();
        s.put("number", (long) number);
        s.put("time", clock.worldTime());
        SignalLevel level = net.levelOf(number);
        s.put("signal", Map.of("level", (long) level.ordinal(), "name", LEVEL_NAMES[level.ordinal()]));
        s.put("rooted", rooted(number));
        if (phone.foreground != null) s.put("foreground", phone.foreground);
        s.put(
            "limits",
            Map.of(
                "message",
                (long) t.appMessageKB() * 1024,
                "text",
                (long) AppTree.MAX_TEXT,
                "digits",
                (long) PhoneNumbers.DIGITS));
        s.put("storage", Map.of("capacity", (long) t.phoneStorageKB() * 1024, "apps", elsewhere));
        Map<Object, Object> entries = new LinkedHashMap<>();
        for (PhoneApps.App app : apps) {
            Map<Object, Object> a = new LinkedHashMap<>();
            a.put("seq", app.seq());
            if (app.start() != null) a.put("start", app.start());
            Map<Object, Object> uses = new LinkedHashMap<>();
            for (Use use : allowed(number, app)) uses.put(use.word(), true);
            a.put("uses", uses);
            List<Notices.Notice> notices = new ArrayList<>();
            if (opened.contains(app.id())) {
                List<Notices.Notice> read = phone.justRead.remove(app.id());
                if (read != null) notices.addAll(read);
            }
            notices.addAll(
                kept.notices()
                    .of(app.id()));
            Map<Object, Object> list = new LinkedHashMap<>();
            for (Notices.Notice n : notices) list.put(
                (long) list.size() + 1,
                Map.of("key", n.key(), "title", n.title(), "text", n.text(), "time", n.time()));
            a.put("notices", list);
            entries.put(app.id(), a);
        }
        s.put("apps", entries);
        uses.snapshot(number, s, apps);
        return s;
    }

    /** Whether app {@code id} on the phone is BeCom OS's to run: a Lua app, or none, which it answers for. */
    private static boolean lua(PhoneAppData kept, String id) {
        PhoneApps.App app = kept.apps()
            .get(id);
        return app == null || !app.java();
    }

    private static boolean java(PhoneAppData kept, String id) {
        PhoneApps.App app = kept.apps()
            .get(id);
        return app != null && app.java();
    }

    // endregion

    // region Messages and verdicts

    /**
     * Queues a message for an app's next round, and has its phone run it now if it's awake. Past what a phone holds
     * it's dropped, and the app's log says so. A Java app that can't run takes nothing: its sender hears why at once.
     */
    void enqueue(int number, String app, String tree, Map<Object, Object> message, long ack, boolean wakes,
        String effect) {
        PhoneApps.App target = app(number, app);
        JavaRuntime.Trouble trouble = target == null ? null : java.trouble(target);
        if (trouble != null) {
            if (ack != 0) verdict(number, ack, trouble.reason);
            return;
        }
        PhoneAppData kept = data.get()
            .phone(number);
        if (!kept.inbox()
            .add(new Inbox.Entry(app, tree, message, ack, wakes, effect))) {
            log(number, app, AppLogs.Level.WARN, "dropped " + message.get("type") + ": too many messages waiting");
            return;
        }
        data.get()
            .markDirty();
        wake(number);
    }

    /**
     * Tells an app how an effect went: its result message with {@code ok}, a {@code reason} when it failed and
     * {@code extra} when it didn't; or, when it named no result message, {@code app.failed} for a failure only.
     */
    void result(int number, String app, Map<Object, Object> result, String effect, String reason,
        Map<String, Object> extra) {
        if (app(number, app) == null) return;
        Map<Object, Object> msg;
        if (result != null) {
            msg = new LinkedHashMap<>(result);
            msg.put("ok", reason == null);
            if (reason != null) msg.put("reason", reason);
            else if (extra != null) msg.putAll(extra);
        } else if (reason != null) {
            msg = message("app.failed");
            msg.put("effect", effect);
            msg.put("reason", reason);
        } else {
            return;
        }
        enqueue(number, app, Inbox.ON, msg, 0, true, null);
    }

    /**
     * A receiver's verdict on send {@code ack}, given on phone {@code number}: a send from the same phone hears now;
     * one from elsewhere hears once it has come back over the network (docs/app-api.md §5.1).
     */
    private void verdict(int number, long ack, String verdict) {
        Acks.Pending pending = data.get()
            .acks()
            .peek(ack);
        if (pending == null) return;
        if ("phone.send".equals(pending.effect())) heard(ack, verdict);
        else net.verdict(number, pending.number(), ack, verdict);
    }

    /** A verdict reached whoever sent {@code ack}: an app gets its result, a computer {@code becom_sent}. */
    private void heard(long ack, String verdict) {
        Acks.Pending pending = data.get()
            .acks()
            .close(ack);
        if (pending == null) return;
        String reason = "ok".equals(verdict) ? null : verdict;
        if (pending.app() == null) {
            BecomCard card = computers.card(pending.number());
            if (card != null) card.signal("becom_sent", ack, reason == null, reason);
            return;
        }
        result(pending.number(), pending.app(), pending.result(), pending.effect(), reason, null);
    }

    /**
     * Opens a send from phone {@code number}'s app (null for a computer), waiting for its verdict until
     * {@code appAckSeconds} from now; returns its id.
     */
    long openAck(int number, String app, Map<Object, Object> result, String effect) {
        long id = data.get()
            .acks()
            .open(
                number,
                app,
                result,
                effect,
                clock.worldTime() + (long) t.appAckSeconds() * AppClock.TICKS_PER_SECOND);
        data.get()
            .markDirty();
        return id;
    }

    void closeAck(long id) {
        data.get()
            .acks()
            .close(id);
    }

    /** Something arrived over the network: a message for a computer or an app, or a verdict on a send. */
    void deliver(DataNet.Delivery d) {
        switch (d.packet()) {
            case DataNet.Message m -> receive(d.to(), d.from(), m);
            case DataNet.Verdict v -> heard(v.ack(), v.verdict());
        }
    }

    private void receive(int to, int from, DataNet.Message m) {
        PhoneRecord sender = phones.record(from);
        String kind = sender != null && sender.kind() == PhoneKind.COMPUTER ? "computer" : "phone";
        BecomCard card = computers.card(to);
        if (card != null) {
            card.received(from, kind, m);
            if (sender != null && sender.kind()
                .carried()) completeComputerData(from);
            return;
        }
        int dot = m.name()
            .indexOf('.');
        String id = dot < 0 ? ""
            : m.name()
                .substring(0, dot);
        PhoneApps.App app = app(to, id);
        if (app == null) {
            net.verdict(to, from, m.ack(), "no_such_app");
            return;
        }
        if (!allowed(to, app).contains(Use.NET)) {
            net.verdict(to, from, m.ack(), "refused");
            return;
        }
        Map<Object, Object> address = new LinkedHashMap<>();
        address.put("number", (long) from);
        address.put("kind", kind);
        if (m.app() != null) address.put("app", m.app());
        Map<Object, Object> msg = new LinkedHashMap<>();
        msg.put("type", m.name());
        msg.put("from", address);
        msg.put("data", new Values.Raw(m.data()));
        lastData.put(to + ":" + id, clock.worldTime());
        LivePhone phone = live.get(to);
        if (phone != null && id.equals(phone.foreground)) clock.changed();
        enqueue(to, id, Inbox.REMOTE, msg, m.ack(), true, null);
        if (sender != null && sender.kind() == PhoneKind.COMPUTER) completeComputerData(to);
    }

    private void completeComputerData(int phoneNumber) {
        Set<UUID> players = new HashSet<>();
        EntityPlayerMP holder = holderOf(phoneNumber);
        if (holder != null) players.add(holder.getUniqueID());
        PhoneRecord record = phones.record(phoneNumber);
        if (record != null && record.owner() != null) players.add(record.owner());
        if (!players.isEmpty()) BeComQuests.complete(QuestTask.COMPUTER_DATA, players);
    }

    /**
     * A computer sends message {@code name} to {@code to}: the send's id, which its {@code becom_sent} names, or a
     * reason code it can't go.
     */
    Object sendFrom(int computer, int to, String name, byte[] encoded) {
        long ack = openAck(computer, null, null, "send");
        String reason = net.send(computer, null, to, name, encoded, ack);
        if (reason == null) return ack;
        closeAck(ack);
        return reason;
    }

    /** A computer's program took a message: that is its verdict, which goes back to the sender. */
    void taken(int computer, int from, long ack) {
        net.verdict(computer, from, ack, "ok");
    }

    // endregion

    // region What the apps may do

    /**
     * What app {@code app} on phone {@code number} may use now: what it says it uses, less what was switched off. A
     * root use needs more: on an unrooted phone only BeCom's own apps have theirs; on a rooted one an app has those
     * its owner granted, while the server allows root (docs/app-api.md §7).
     */
    Set<Use> allowed(int number, PhoneApps.App app) {
        boolean roots = system(app) || grants(number);
        Set<Use> uses = new HashSet<>();
        for (Use use : Use.VALUES) if (app.allows(use) && (roots || !use.root())) uses.add(use);
        return uses;
    }

    /**
     * Whether apps on phone {@code number} may be granted root uses, by its owner: it's rooted, and the server allows
     * root (docs/app-api.md §7.1).
     */
    boolean grants(int number) {
        return rooted(number) && t.allowRoot();
    }

    /** Whether phone {@code number} is rooted (docs/app-api.md §7.1). */
    boolean rooted(int number) {
        PhoneRecord record = phones.record(number);
        return record != null && record.rooted();
    }

    /** Whether {@code app} is the system's: BeCom's own, preinstalled, which stays and weighs nothing. */
    static boolean system(PhoneApps.App app) {
        return app.origin()
            .system();
    }

    /** Whether any app on phone {@code number} may use {@code use}. */
    boolean anyAllowed(int number, Use use) {
        for (PhoneApps.App app : installed(number)) if (allowed(number, app).contains(use)) return true;
        return false;
    }

    /** Whether installed {@code app} has rounds that keep running long (docs/app-api.md §10.3). */
    boolean slow(PhoneApps.App app) {
        return app.java() && java.slow(app.id());
    }

    /**
     * The phone's call app (docs/app-api.md §9.3), null for none: BeCom's Phone on an unrooted phone, and on a rooted
     * one what a Settings app chose; either only while it's installed and may use {@code calls}.
     */
    String callApp(int number) {
        PhoneRecord record = phones.record(number);
        PhoneApps.App app = app(number, record != null && record.rooted() ? record.callApp() : BuiltIns.DIALER);
        return app != null && allowed(number, app).contains(Use.CALLS) ? app.id() : null;
    }

    /** Whether phone {@code number} rings for a call: it has a call app to take it (docs/app-api.md §9.3). */
    public boolean takesCalls(int number) {
        return callApp(number) != null;
    }

    /** Whether a call rings phone {@code number}, which has a call app to take it. */
    private boolean ringing(int number) {
        return uses.calls.stands(number, "ringing_in") && callApp(number) != null;
    }

    /**
     * Whether app {@code id} keeps phone {@code number}'s screen whatever Back does: its call app, while a call rings.
     */
    private boolean keeps(int number, String id) {
        return id != null && id.equals(callApp(number)) && ringing(number);
    }

    /**
     * Phone {@code number}'s call rang, went out or connected (docs/app-api.md §9.3): its call app comes on its open
     * screen, over whatever is there, and hears of a ring, {@code incoming}, wherever it is.
     */
    void callCame(int number, Map<Object, Object> incoming) {
        String id = callApp(number);
        if (id == null) return;
        bringCallApp(number, id);
        if (incoming != null) {
            callNews(number);
            enqueue(number, id, Inbox.ON, incoming, 0, true, null);
        }
    }

    /** Call app {@code id} comes on phone {@code number}'s screen while it's open, unless it's there already. */
    private void bringCallApp(int number, String id) {
        LivePhone phone = live(number);
        EntityPlayerMP holder = holderOf(number);
        if (holder == null || !carried.screenShown(number) || id.equals(phone.foreground)) return;
        open(holder, number, id, "");
        phone.brought++;
    }

    /** Phone {@code number}'s screen opened: during a call, it opens on its call app. */
    public void screenOpened(int number) {
        String id = callApp(number);
        if (id != null && uses.calls.inCall(number)) bringCallApp(number, id);
    }

    /** How many times the shell brought an app on phone {@code number}'s screen by itself: its screen follows. */
    public long brought(int number) {
        LivePhone phone = live.get(number);
        return phone == null ? 0 : phone.brought;
    }

    /**
     * The Phone key (docs/app-api.md §9.3): while a call rings or runs on a phone the player carries, it's that
     * phone's call app's, as {@code calls.key}; with no call app it does nothing. False when no carried phone's call
     * has it, and the key does what it does without one.
     */
    public boolean callKey(EntityPlayerMP player, boolean sneak) {
        int number = calls.keyedPhone(player, sneak);
        if (number < 0) return false;
        String id = callApp(number);
        if (id == null) return true;
        Map<Object, Object> key = message("calls.key");
        key.put("sneak", sneak);
        callNews(number);
        enqueue(number, id, Inbox.ON, key, 0, true, null);
        return true;
    }

    /**
     * Phone {@code number}'s call app has news of its call: the phone runs it now, as it does while any waits for it
     * ({@link #tend}). A call app needs no {@code background} for its call.
     */
    private void callNews(int number) {
        LivePhone phone = live(number);
        if (!phone.awake && mayRun(number, holderOf(number))) phone.awake = true;
    }

    /** Today, as the apps' daily counts go by. */
    long day() {
        return clock.day();
    }

    boolean allows(int number, String id, Use use) {
        PhoneApps.App app = app(number, id);
        return app != null && allowed(number, app).contains(use);
    }

    /** The app on phone {@code number}'s screen, or null. */
    public String foreground(int number) {
        LivePhone phone = live.get(number);
        return phone == null ? null : phone.foreground;
    }

    /** Puts the app on screen's question to its holder; false while another is up. */
    boolean ask(int number, String app, String title, String text, Map<Object, Object> result) {
        LivePhone phone = live(number);
        if (phone.confirm != null) return false;
        phone.confirm = new LivePhone.Confirm(++questions, app, title, text, result);
        clock.changed();
        return true;
    }

    /** Takes back the question on screen, its app told why. */
    private void unask(int number, LivePhone phone, String reason) {
        LivePhone.Confirm c = phone.confirm;
        if (c == null) return;
        phone.confirm = null;
        result(number, c.app(), c.result(), "phone.confirm", reason, null);
    }

    PhoneAppData kept(int number) {
        return data.get()
            .phone(number);
    }

    /** What the host keeps of phone {@code number}'s apps, or null while it keeps nothing. */
    PhoneAppData keptIfAny(int number) {
        return data.get()
            .phoneIfAny(number);
    }

    void markDirty() {
        data.get()
            .markDirty();
    }

    /** Posts a notification; a new key also reaches the holder's chat, now and then, so an app can't flood it. */
    void notify(int number, String id, String key, String title, String text) {
        PhoneAppData kept = kept(number);
        kept.notices()
            .setPerApp(t.appNotices());
        boolean fresh = kept.notices()
            .post(id, key, title, text, System.currentTimeMillis());
        data.get()
            .markDirty();
        clock.changed();
        EntityPlayerMP holder = holderOf(number);
        LivePhone phone = live(number);
        long ticks = clock.ticks();
        if (!fresh || holder == null || ticks - phone.lastChat < CHAT_EVERY_TICKS) return;
        phone.lastChat = ticks;
        PhoneApps.App app = app(number, id);
        String name = app == null ? id
            : app.manifest()
                .name();
        holder.addChatComponentMessage(
            new ChatComponentText("[" + name + "] " + title + (text.isEmpty() ? "" : ": " + text)));
    }

    void clearNotices(int number, String id, String key) {
        PhoneAppData kept = kept(number);
        boolean cleared = key == null ? kept.notices()
            .clearAll(id)
            : kept.notices()
                .clear(id, key);
        if (!cleared) return;
        data.get()
            .markDirty();
        clock.changed();
    }

    /** Adds a line to an app's log, kept until it's next saved with the rest. */
    void log(int number, String id, AppLogs.Level level, String text) {
        PhoneAppData kept = data.get()
            .phoneIfAny(number);
        if (kept == null || kept.apps()
            .get(id) == null) return;
        kept.logs()
            .setLines(t.appLogLines());
        kept.logs()
            .add(id, clock.worldTime(), level, text);
        statsChanged = true;
    }

    // endregion

    // region Running

    /** A running machine's second of battery, shared by the Lua apps loaded on it. */
    private void billed(int number, long eu) {
        LivePhone phone = live.get(number);
        PhoneAppData kept = data.get()
            .phoneIfAny(number);
        if (phone == null || kept == null || phone.loaded.isEmpty()) return;
        long share = eu / phone.loaded.size();
        for (String id : phone.loaded) {
            PhoneApps.App app = kept.apps()
                .get(id);
            if (app != null) kept.apps()
                .replace(app.used(clock.day(), share));
        }
        // Stats only: saved with the next change, or within a minute; the screen shows them now.
        statsChanged = true;
        clock.changed();
    }

    private LivePhone live(int number) {
        return live.computeIfAbsent(number, n -> new LivePhone());
    }

    /**
     * Tells a phone's runtimes what waits for them: BeCom OS once until its round comes, when its machine is up and
     * Lua apps' messages wait; the Java apps whose last rounds came back, while the phone is awake.
     */
    private void wake(int number) {
        LivePhone phone = live(number);
        PhoneAppData kept = data.get()
            .phone(number);
        if (!phone.wakeSent && !kept.inbox()
            .apps(id -> lua(kept, id))
            .isEmpty() && lua.wake(number)) phone.wakeSent = true;
        dispatch(number);
    }

    /** Stops a phone's machine for good: it crashed, never booted, or has no apps left. */
    private void stop(int number) {
        LivePhone phone = live(number);
        phone.loaded = Set.of();
        phone.wakeSent = false;
        phone.luaUntil = 0;
        lua.stop(number);
    }

    /** Puts a phone's machine to sleep, keeping its apps' Lua; it tries again next second while that can't be done. */
    private void sleep(int number) {
        if (!lua.suspend(number)) return;
        LivePhone phone = live(number);
        phone.loaded = Set.of();
        phone.wakeSent = false;
        phone.luaUntil = 0;
    }

    /** Whether a phone's apps may run: carried by someone online, switched on and charged, with apps on it. */
    private boolean mayRun(int number, EntityPlayerMP holder) {
        if (holder == null || installed(number).isEmpty()) return false;
        var stack = new PhoneHandle.CarriedPhone(number).stack(holder);
        return stack != null && ItemCarriedPhone.working(stack);
    }

    EntityPlayerMP holderOf(int number) {
        UUID id = carried.holderOf(number);
        return id != null && calls.onlinePlayer(id) instanceof EntityPlayerMP mp ? mp : null;
    }

    /**
     * One tick of every running machine, and of the Java apps: what came back is applied, and what waits goes; then
     * what mods posted to apps since, and each app's next service call.
     */
    void updateMachines() {
        lua.update(this::holderOf);
        for (JavaWorkers.Done<JavaRuntime.Tag> done : java.finished()) finished(done);
        for (JavaApps.Posted p : registry.posted()) posted(p);
        services.tick();
        uses.calls.tell();
        dispatchAll();
        sendHuds();
    }

    /** An app's HUD panels are {@code panels} now, none to drop them. */
    private static void setHud(LivePhone phone, String id, List<AppTree.Node> panels) {
        boolean changed = panels.isEmpty() ? phone.huds.remove(id) != null : !panels.equals(phone.huds.put(id, panels));
        if (changed) phone.hudRev++;
    }

    // What each player's HUD was last sent as: the phone it shows, that phone's HUD's revision, and its corner.
    private record HudSent(int number, long rev, String corner) {}

    private final Map<UUID, HudSent> hudSent = new HashMap<>();

    /**
     * Each player's HUD shows the apps' panels of the first phone they carry (docs/app-api.md §8.6), sent when that
     * phone, its panels or its corner change. Panels stack with the call app's first, then by install order, each
     * app's in the order it returned them.
     */
    private void sendHuds() {
        Set<UUID> online = new HashSet<>();
        for (EntityPlayerMP player : carried.players()) {
            UUID id = player.getUniqueID();
            online.add(id);
            List<Integer> carriedBy = carried.carriedBy(id);
            int number = carriedBy.isEmpty() ? -1 : carriedBy.get(0);
            LivePhone phone = number < 0 ? null : live.get(number);
            PhoneRecord record = number < 0 ? null : phones.record(number);
            String corner = record == null ? PhoneRecord.DEFAULT_CORNER : record.videoCorner();
            HudSent now = new HudSent(number, phone == null ? 0 : phone.hudRev, corner);
            if (now.equals(hudSent.put(id, now))) continue;
            List<HudPacket.Panels> panels = new ArrayList<>();
            if (phone != null) {
                List<PhoneApps.App> apps = new ArrayList<>(
                    kept(number).apps()
                        .all());
                String callApp = callApp(number);
                apps.sort(
                    (a, b) -> Boolean.compare(
                        !a.id()
                            .equals(callApp),
                        !b.id()
                            .equals(callApp)));
                for (PhoneApps.App app : apps) {
                    List<AppTree.Node> hud = phone.huds.get(app.id());
                    if (hud != null) panels.add(
                        new HudPacket.Panels(
                            app.id(),
                            app.manifest()
                                .accent(),
                            hud));
                }
            }
            BeComPackets.send(new HudPacket(number, corner, panels), player);
        }
        hudSent.keySet()
            .retainAll(online);
    }

    /**
     * A message a mod posted to an app (docs/app-api.md §6.7): into its {@code inbox.phone}, from the phone, with no
     * app. A phone without the app hears nothing of it.
     */
    private void posted(JavaApps.Posted p) {
        String id = p.type()
            .substring(
                0,
                p.type()
                    .indexOf('.'));
        if (app(p.number(), id) == null) return;
        byte[] data = Values.encode(p.data());
        if (data.length > t.appMessageKB() * 1024) {
            BeCom.LOG.warn(
                "A mod posted {} to phone {}: its data is {} bytes, past {} KB",
                p.type(),
                p.number(),
                data.length,
                t.appMessageKB());
            return;
        }
        Map<Object, Object> from = new LinkedHashMap<>();
        from.put("number", (long) p.number());
        from.put("kind", "phone");
        Map<Object, Object> msg = new LinkedHashMap<>();
        msg.put("type", p.type());
        msg.put("from", from);
        msg.put("data", new Values.Raw(data));
        enqueue(p.number(), id, Inbox.PHONE, msg, 0, true, null);
    }

    /** Saves the apps' daily stats and logs now and then, when nothing else saved them sooner. */
    void saveStats() {
        if (statsChanged && clock.ticks() % STATS_SAVE_TICKS == 0) {
            statsChanged = false;
            data.get()
                .markDirty();
        }
    }

    /**
     * Once a second: timers that are due fire, sends that waited too long time out, a Java round that ran too long
     * hangs its app, a phone whose apps may not run sleeps, a machine that stopped or never booted shows its app
     * crashed, a background app with a message waiting wakes its phone at most once a while, the apps hear of a new
     * signal level, and a machine with nothing to do sleeps.
     */
    void everySecond() {
        long now = clock.worldTime();
        AppsSavedData saved = data.get();
        for (int number : List.copyOf(saved.numbers())) {
            PhoneAppData kept = saved.phone(number);
            AppTimers timers = kept.timers();
            if (timers.next() > now) continue;
            // A Java app that can't run keeps its timers until it can.
            List<AppTimers.Timer> due = timers.due(now, id -> {
                PhoneApps.App app = kept.apps()
                    .get(id);
                return app == null || java.trouble(app) == null;
            });
            for (AppTimers.Timer timer : due)
                enqueue(number, timer.app(), Inbox.ON, new LinkedHashMap<>(timer.message()), 0, true, "timer.after");
            if (!due.isEmpty()) saved.markDirty();
        }
        for (Acks.Pending pending : saved.acks()
            .expired(now)) {
            saved.markDirty();
            if (pending.app() == null) {
                BecomCard card = computers.card(pending.number());
                if (card != null) card.signal("becom_sent", pending.id(), false, "timeout");
            } else {
                result(pending.number(), pending.app(), pending.result(), pending.effect(), "timeout", null);
            }
        }
        for (JavaWorkers.Hung<JavaRuntime.Tag> h : java.hung()) hung(
            h.app(),
            h.tag()
                .number());
        long ticks = clock.ticks();
        Set<Integer> numbers = new HashSet<>(lua.numbers());
        for (Map.Entry<Integer, LivePhone> entry : live.entrySet())
            if (entry.getValue().awake || entry.getValue().foreground != null) numbers.add(entry.getKey());
        for (int number : saved.numbers()) if (!saved.phone(number)
            .inbox()
            .isEmpty()) numbers.add(number);
        for (int number : numbers) tend(number, ticks);
        // What changed for the phones carried now, for their apps that may hear of it.
        for (EntityPlayerMP player : carried.players()) for (int number : carried.carriedBy(player.getUniqueID())) {
            LivePhone phone = live.get(number);
            uses.everySecond(number, phone != null && phone.awake);
        }
    }

    /**
     * A phone's second (docs/app-api.md §1.3): whether it may run its apps at all, whether a background app's message
     * wakes it, whether it's awake, and whether its machine runs: only while it's awake, and a Lua app is on screen, or
     * Lua apps' messages wait, or BeCom OS took some a moment ago. A phone awake only for Java apps never boots OC.
     * It's
     * awake while its call app has messages waiting, as a call's news is (docs/app-api.md §9.3).
     */
    private void tend(int number, long ticks) {
        LivePhone phone = live(number);
        EntityPlayerMP holder = holderOf(number);
        PhoneMachine machine = lua.machine(number);
        PhoneAppData kept = data.get()
            .phone(number);
        if (!mayRun(number, holder)) {
            // Put away, switched off or flat, it sleeps; with no apps left there's nothing to keep.
            phone.awake = false;
            phone.activeUntil = 0;
            phone.luaFailed = false;
            if (machine != null) {
                if (kept.apps()
                    .isEmpty()) stop(number);
                else sleep(number);
            }
            if (phone.foreground != null && (phone.screen == null || phone.screen.state() != State.UNREACHABLE)) {
                phone.screen = Screen.without(phone.foreground, State.UNREACHABLE, "");
                phone.view = null;
                clock.changed();
            }
            return;
        }
        if (machine != null && !machine.running()) {
            // It stopped: an error in BeCom OS, or no room for it.
            String error = machine.lastError();
            luaFailed(number, phone, kept, error == null ? "stopped" : error);
            machine = null;
        } else if (lua.bootTimedOut(number)) {
            luaFailed(number, phone, kept, "didn't boot");
            machine = null;
        }
        boolean saving = carried.saving(number);
        List<String> waking = kept.inbox()
            .waking(id -> {
                PhoneApps.App app = kept.apps()
                    .get(id);
                return app != null && app.background() && java.trouble(app) == null;
            });
        if (!waking.isEmpty() && !saving
            && ticks - phone.lastWake >= (long) t.appWakeSeconds() * AppClock.TICKS_PER_SECOND) {
            phone.lastWake = ticks;
            phone.activeUntil = ticks + (long) t.appAwakeSeconds() * AppClock.TICKS_PER_SECOND;
            for (String id : waking) {
                PhoneApps.App app = kept.apps()
                    .get(id);
                if (app != null) kept.apps()
                    .replace(app.woke(clock.day()));
            }
            data.get()
                .markDirty();
            clock.changed();
        }
        String callApp = callApp(number);
        boolean callWaits = callApp != null && !kept.inbox()
            .apps(callApp::equals)
            .isEmpty();
        phone.awake = phone.foreground != null || phone.activeUntil > ticks && !saving || callWaits;
        if (!phone.awake) phone.luaFailed = false;
        boolean luaWork = phone.awake && !phone.luaFailed
            && (phone.foreground != null && lua(kept, phone.foreground) || !kept.inbox()
                .apps(id -> lua(kept, id))
                .isEmpty() || phone.luaUntil > ticks);
        if (luaWork && machine == null) {
            machine = lua.start(number, holder);
            if (machine == null) luaFailed(number, phone, kept, "didn't start");
        }
        if (phone.awake) {
            signalChanged(number, phone, kept);
            wake(number);
        }
        if (machine != null && !luaWork) sleep(number);
    }

    /**
     * Its machine stopped, or never booted: it stays down until the phone has slept or a Lua app is opened, and the
     * Lua app on screen shows why.
     */
    private void luaFailed(int number, LivePhone phone, PhoneAppData kept, String why) {
        stop(number);
        phone.luaFailed = true;
        if (phone.foreground == null || !lua(kept, phone.foreground)) return;
        phone.view = null;
        phone.screen = Screen.without(phone.foreground, State.CRASHED, AppTree.cap(why, MAX_ERROR));
        clock.changed();
    }

    /**
     * The apps hear when the phone's signal level changes (docs/app-api.md §4.2): the Lua apps BeCom OS has loaded, and
     * the Java apps that have started.
     */
    private void signalChanged(int number, LivePhone phone, PhoneAppData kept) {
        SignalLevel level = net.levelOf(number);
        if (level.ordinal() == phone.signal) return;
        boolean first = phone.signal < 0;
        phone.signal = level.ordinal();
        if (first) return;
        for (String id : running(phone, kept)) {
            Map<Object, Object> msg = message("phone.signal");
            msg.put("level", (long) level.ordinal());
            msg.put("name", LEVEL_NAMES[level.ordinal()]);
            enqueue(number, id, Inbox.ON, msg, 0, false, null);
        }
    }

    /** The apps running on a phone: the Lua apps BeCom OS has loaded, and the Java apps that have started. */
    private static Set<String> running(LivePhone phone, PhoneAppData kept) {
        Set<String> running = new LinkedHashSet<>(phone.loaded);
        for (Map.Entry<String, AppMemory> memory : kept.memories()
            .entrySet())
            if (memory.getValue()
                .started()) running.add(memory.getKey());
        return running;
    }

    /**
     * The system's news for the apps on phone {@code number} with {@code use} (docs/app-api.md §4.2), that something
     * changed: the apps running hear it, and one with background wherever it is, which wakes the phone; the rest look
     * when they next start. The call app hears of its call wherever it is, and runs for it (docs/app-api.md §9.3). A
     * Java app that doesn't handle it isn't run for it, and news still waiting for an app gives way to the latest.
     */
    void tell(int number, Use use, Map<Object, Object> msg) {
        PhoneAppData kept = data.get()
            .phoneIfAny(number);
        if (kept == null) return;
        Set<String> running = running(live(number), kept);
        String type = (String) msg.get("type");
        String callApp = use == Use.CALLS ? callApp(number) : null;
        for (PhoneApps.App app : List.copyOf(
            kept.apps()
                .all())) {
            boolean call = app.id()
                .equals(callApp);
            if (!allowed(number, app).contains(use) || !running.contains(app.id()) && !app.background() && !call)
                continue;
            JavaApp code = java.code(app);
            if (app.java() && (code == null || !code.handles(type))) continue;
            kept.inbox()
                .drop(app.id(), type);
            if (call) callNews(number);
            enqueue(number, app.id(), Inbox.ON, new LinkedHashMap<>(msg), 0, app.background(), null);
        }
    }

    /**
     * The system's news for app {@code app} alone, while it may use {@code use}: it waits for the app wherever it is,
     * waking the phone for one with background. A Java app that doesn't handle it isn't run for it.
     */
    void post(int number, String app, Use use, Map<Object, Object> msg) {
        PhoneApps.App target = app(number, app);
        if (target == null || !allowed(number, target).contains(use)) return;
        JavaApp code = java.code(target);
        if (target.java() && (code == null || !code.handles((String) msg.get("type")))) return;
        enqueue(number, app, Inbox.ON, msg, 0, true, null);
    }

    /** Forgets the apps and the files of phones whose numbers are gone. */
    void forgetGonePhones() {
        AppsSavedData apps = data.get();
        for (int number : List.copyOf(apps.numbers())) {
            if (phones.record(number) != null) continue;
            apps.forget(number);
            live.remove(number);
            uses.forget(number);
            PhoneMachine.forgetStorage(number);
        }
    }

    /**
     * The server stops: every phone's machine sleeps, to wake as it was when the server starts again, and the Java
     * rounds still running get a moment to come back, so what they did is kept.
     */
    void stopAll() {
        lua.suspendAll();
        // Nothing new goes to the workers from here on.
        for (LivePhone phone : live.values()) phone.awake = false;
        for (JavaWorkers.Done<JavaRuntime.Tag> done : java.settle()) finished(done);
        java.stop();
        services.clear();
        // What mods post with no server running reaches nobody.
        registry.posted();
        live.clear();
        hudSent.clear();
    }

    // endregion

    /** A message of the system's, with nothing but its type yet. */
    static Map<Object, Object> message(String type) {
        Map<Object, Object> m = new LinkedHashMap<>();
        m.put("type", type);
        return m;
    }
}
