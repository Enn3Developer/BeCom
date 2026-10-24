package com.enn3developer.becom.apps;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ChatComponentTranslation;

import com.enn3developer.becom.BeCom;
import com.enn3developer.becom.data.AppsSavedData;
import com.enn3developer.becom.item.ItemCarriedPhone;
import com.enn3developer.becom.logic.Tunables;
import com.enn3developer.becom.logic.app.AppManifest;
import com.enn3developer.becom.logic.app.AppPackage;
import com.enn3developer.becom.logic.app.AppTree;
import com.enn3developer.becom.logic.app.FlatTree;
import com.enn3developer.becom.logic.app.PhoneApps;
import com.enn3developer.becom.logic.call.CallBook;
import com.enn3developer.becom.server.CallService;
import com.enn3developer.becom.server.CarriedPhones;
import com.enn3developer.becom.server.PhoneHandle;
import com.enn3developer.becom.server.PhoneService;

/**
 * The app host (how phone apps work): every phone's installed apps and what they may use, the app on its screen and
 * what it shows, the data delivered to its apps, its notifications, and when its apps run: while one is on screen,
 * or, for a background app, when data waits for it, at most once a while. The runtimes run apps; only the host
 * touches the world.
 */
public final class AppHost {

    // How often the apps' daily stats are saved, when nothing else saves them sooner.
    private static final long STATS_SAVE_TICKS = 60 * AppClock.TICKS_PER_SECOND;
    private static final int MAX_WAITING = 32;
    private static final long CHAT_EVERY_TICKS = 5 * AppClock.TICKS_PER_SECOND;
    private static final long STORAGE_READ_TICKS = 5 * AppClock.TICKS_PER_SECOND;

    /** How the open app stands: loading, showing its widgets, unable to run, or crashed. */
    public enum State {
        LOADING,
        RUNNING,
        UNREACHABLE,
        CRASHED
    }

    /** What the app open on a phone shows. */
    public record Screen(String id, State state, List<FlatTree.Widget> widgets, String error) {}

    /** The last notification on a phone. */
    public record Notice(String app, String title, String text) {}

    private final Tunables t;
    private final PhoneService phones;
    private final CarriedPhones carried;
    private final CallService calls;
    private final DataNet net;
    private final Computers computers;
    private final AppClock clock;
    private final Supplier<AppsSavedData> data;
    private final LuaRuntime lua;

    private final Map<Integer, String> foreground = new HashMap<>();
    private final Map<Integer, Screen> screens = new HashMap<>();
    private final Map<Integer, Long> activeUntil = new HashMap<>();
    private final Map<Integer, Long> lastWake = new HashMap<>();
    private final Map<Integer, Deque<Object[]>> waiting = new HashMap<>();
    private final Map<Integer, Notice> notices = new HashMap<>();
    private final Map<Integer, Long> lastChat = new HashMap<>();
    // The apps each running machine is awake for, which share what it draws from the battery.
    private final Map<Integer, Set<String>> awake = new HashMap<>();
    // When each phone's app last got data, in the world's total time, which clients have too: keyed number:id.
    private final Map<String, Long> lastData = new HashMap<>();
    // How much of its own storage each app uses, read from disk now and then: keyed number:id, [bytes, tick read].
    private final Map<String, long[]> storageUsed = new HashMap<>();
    private boolean statsChanged;

    AppHost(Tunables t, PhoneService phones, CarriedPhones carried, CallService calls, DataNet net, Computers computers,
        AppClock clock, Supplier<AppsSavedData> data) {
        this.t = t;
        this.phones = phones;
        this.carried = carried;
        this.calls = calls;
        this.net = net;
        this.computers = computers;
        this.clock = clock;
        this.data = data;
        this.lua = new LuaRuntime(t, clock, this);
        carried.setApps(lua::running, this::billed);
    }

    // region Queries for the phone screen

    public List<PhoneApps.App> installed(int number) {
        PhoneApps apps = data.get()
            .appsIfAny(number);
        return apps == null ? List.of() : apps.all();
    }

    public PhoneApps.App app(int number, String id) {
        PhoneApps apps = data.get()
            .appsIfAny(number);
        return apps == null ? null : apps.get(id);
    }

    public Screen screen(int number) {
        return screens.get(number);
    }

    public Notice notice(int number) {
        return notices.get(number);
    }

    /** When phone {@code number}'s app {@code id} last got data, in the world's total time; 0 for never. */
    public long lastData(int number, String id) {
        return lastData.getOrDefault(number + ":" + id, 0L);
    }

    /** The bytes phone {@code number}'s app {@code id} keeps in its own storage, as of a few seconds ago. */
    public long storageUsed(int number, String id) {
        String key = number + ":" + id;
        long[] used = storageUsed.get(key);
        if (used == null || clock.ticks() - used[1] > STORAGE_READ_TICKS) {
            used = new long[] { PhoneMachine.filesSize(number, id), clock.ticks() };
            storageUsed.put(key, used);
        }
        return used[0];
    }

    /** The bytes each app may keep in its own storage. */
    public int storageLimit() {
        return t.appStorageKB() * 1024;
    }

    // endregion

    // region The phone screen's actions

    /** The holder opened an app: it comes to the foreground, and the machine starts if it isn't running. */
    public void open(EntityPlayerMP player, int number, String id) {
        if (app(number, id) == null) return;
        foreground.put(number, id);
        awake.computeIfAbsent(number, n -> new HashSet<>())
            .add(id);
        screens.put(number, new Screen(id, State.LOADING, List.of(), ""));
        clock.changed();
        PhoneMachine machine = lua.machine(number);
        if (machine == null) machine = start(number, player);
        if (machine == null) {
            screens.put(number, new Screen(id, State.UNREACHABLE, List.of(), ""));
            return;
        }
        lua.push(number, "becom_open", id);
    }

    /** The holder left the app, or closed the phone's screen. */
    public void close(int number) {
        if (foreground.remove(number) == null) return;
        screens.remove(number);
        lua.push(number, "becom_close");
        clock.changed();
    }

    /** A toggle, a button or an input in the open app was used. */
    public void event(int number, String id, String widget, String value) {
        if (!id.equals(foreground.get(number))) return;
        lua.push(
            number,
            "becom_event",
            id,
            AppTree.cap(widget, AppTree.MAX_ID),
            AppTree.cap(value, FlatTree.MAX_TEXT * 4));
    }

    /** Switches what an installed app may use on or off, from its settings page. */
    public void setAllowed(int number, String id, AppManifest.Use use, boolean on) {
        PhoneApps apps = data.get()
            .appsIfAny(number);
        PhoneApps.App app = apps == null ? null : apps.get(id);
        if (app == null || use == null) return;
        apps.replace(app.withAllowed(use, on));
        data.get()
            .markDirty();
        clock.changed();
    }

    public void setBackground(int number, String id, boolean on) {
        PhoneApps apps = data.get()
            .appsIfAny(number);
        PhoneApps.App app = apps == null ? null : apps.get(id);
        if (app == null) return;
        apps.replace(app.withBackground(on));
        data.get()
            .markDirty();
        clock.changed();
    }

    public void uninstall(int number, String id) {
        PhoneApps apps = data.get()
            .appsIfAny(number);
        if (apps == null || !apps.uninstall(id)) return;
        if (id.equals(foreground.get(number))) close(number);
        lua.unload(number, id);
        Set<String> loaded = awake.get(number);
        if (loaded != null) loaded.remove(id);
        PhoneMachine.forgetFiles(number, id);
        data.get()
            .markDirty();
        clock.changed();
    }

    // endregion

    // region Installs

    /** Installs an app on phone {@code number}, as {@link PhoneApps#install} says. */
    PhoneApps.Installed install(int number, AppPackage files, String author, PhoneApps.Origin origin) {
        return data.get()
            .apps(number)
            .install(files, author, origin);
    }

    /** Tells the phone's OS to drop an app it may have loaded: it was installed again or updated. */
    void unload(int number, String id) {
        lua.unload(number, id);
    }

    // endregion

    // region Called by phones' BeCom OS

    void ready(PhoneMachine machine) {
        lua.ready(machine);
    }

    /** A phone's or a computer's signal, as Lua names it. */
    String signal(int number) {
        return net.signal(number);
    }

    /** An installed app's main.lua, which BeCom OS runs. */
    String source(int number, String id) {
        PhoneApps.App app = app(number, id);
        return app == null ? null
            : app.files()
                .main();
    }

    void show(int number, String id, List<FlatTree.Widget> widgets) {
        if (!id.equals(foreground.get(number))) return;
        Screen before = screens.get(number);
        Screen now = new Screen(id, State.RUNNING, widgets, "");
        if (!now.equals(before)) {
            screens.put(number, now);
            clock.changed();
        }
    }

    void crashed(int number, String id, String reason) {
        BeCom.LOG.debug("Phone {}'s app {} crashed: {}", number, id, reason);
        if (id.equals(foreground.get(number))) {
            screens.put(number, new Screen(id, State.CRASHED, List.of(), AppTree.cap(reason, 160)));
            clock.changed();
        }
    }

    /** Null when phone {@code number}'s app {@code id} says it uses {@code use}, else why not. */
    String permit(int number, String id, AppManifest.Use use) {
        PhoneApps.App app = app(number, id);
        if (app == null) return "no such app";
        if (!app.manifest()
            .uses(use)) return "not allowed: the app doesn't say --@uses " + use.word();
        return app.allows(use) ? null : "not allowed: switched off in the app's settings";
    }

    /** Sends an app's data by number, as {@link DataNet#send} does. */
    String send(int from, String app, int to, byte[] bytes) {
        return net.send(from, app, to, bytes);
    }

    void notify(int number, String id, String title, String text) {
        PhoneApps.App app = app(number, id);
        if (app == null || !app.allows(AppManifest.Use.NOTIFY)) return;
        Notice notice = new Notice(
            app.manifest()
                .name(),
            AppTree.cap(title, FlatTree.MAX_TEXT),
            AppTree.cap(text, FlatTree.MAX_TEXT));
        notices.put(number, notice);
        clock.changed();
        EntityPlayerMP holder = holderOf(number);
        long ticks = clock.ticks();
        // The notice stays on the phone; chat gets one now and then, so an app can't flood it.
        if (holder != null && ticks - lastChat.getOrDefault(number, Long.MIN_VALUE / 2) >= CHAT_EVERY_TICKS) {
            lastChat.put(number, ticks);
            holder.addChatComponentMessage(
                new ChatComponentTranslation("becom.apps.notice", notice.app(), notice.title(), notice.text()));
        }
    }

    /**
     * The app on screen calls a number. Checked here, not just by the OS: only the app the holder is looking at may
     * dial, and never while the phone is in a call, where a dial would add someone to it unheard.
     */
    boolean dial(PhoneMachine machine, String id, int to) {
        if (!id.equals(foreground.get(machine.number))) return false;
        if (permit(machine.number, id, AppManifest.Use.CALL) != null) return false;
        if (calls.book()
            .callOfPhone(machine.number) != null) return false;
        EntityPlayerMP holder = holderOf(machine.number);
        return holder != null && calls.dialCarried(holder, machine.number, to) == CallBook.DialResult.RINGING;
    }

    /** What the app on screen sees through the phone's camera: the block the holder looks at, or null. */
    Map<String, Object> camera(PhoneMachine machine, String id) {
        if (!id.equals(foreground.get(machine.number))) return null;
        if (permit(machine.number, id, AppManifest.Use.CAMERA) != null) return null;
        EntityPlayerMP holder = holderOf(machine.number);
        return holder == null ? null : PhoneCamera.look(holder);
    }

    // endregion

    // region Data for apps

    /** Data arrived for {@code d.to()}: a computer takes it, an app on a phone gets it now or when it next wakes. */
    void deliver(DataNet.Delivery d) {
        BecomCard computer = computers.card(d.to());
        if (computer != null) {
            computer.signal("becom_message", d.from(), d.app(), d.data());
            return;
        }
        PhoneApps.App app = app(d.to(), d.app());
        if (app == null || !app.allows(AppManifest.Use.NET)) return;
        Object[] signal = { "becom_message", d.app(), d.from(), d.data() };
        lastData.put(d.to() + ":" + d.app(), clock.worldTime());
        if (d.app()
            .equals(foreground.get(d.to()))) clock.changed();
        PhoneMachine machine = lua.machine(d.to());
        if (machine != null) {
            // Delivered to a running machine, without keeping it up longer: a stream of messages mustn't hold a
            // phone's apps awake on its battery. Once it stops, the rest wait for the next wake.
            if (machine.ready() && activeUntil.getOrDefault(d.to(), 0L) > clock.ticks()
                || foreground.containsKey(d.to())) {
                awake.computeIfAbsent(d.to(), n -> new HashSet<>())
                    .add(d.app());
                lua.push(d.to(), signal);
                return;
            }
        }
        // Not running: a background app wakes for it, at most once a minute; it waits until then.
        if (!app.background()) return;
        Deque<Object[]> w = waiting.computeIfAbsent(d.to(), n -> new ArrayDeque<>());
        if (w.size() < MAX_WAITING) w.add(signal);
    }

    // endregion

    // region Running

    /** A running machine's second of battery, shared by the apps loaded on it. */
    private void billed(int number, long eu) {
        Set<String> loaded = awake.get(number);
        PhoneApps apps = data.get()
            .appsIfAny(number);
        if (apps == null || loaded == null || loaded.isEmpty()) return;
        long share = eu / loaded.size();
        for (String id : loaded) {
            PhoneApps.App app = apps.get(id);
            if (app != null) apps.replace(app.used(clock.day(), share));
        }
        // Stats only: saved with the next change, or within a minute; the screen shows them now.
        statsChanged = true;
        clock.changed();
    }

    private PhoneMachine start(int number, EntityPlayerMP holder) {
        if (!mayRun(number, holder)) return null;
        PhoneMachine machine = lua.start(number, holder);
        // A machine woken from its sleep remembers what was on screen then; the host says what is now.
        if (machine != null && machine.resumed() && !foreground.containsKey(number)) lua.push(number, "becom_close");
        return machine;
    }

    /** Stops a phone's machine for good: it crashed, never booted, or has no apps left. */
    private void stop(int number) {
        activeUntil.remove(number);
        awake.remove(number);
        lua.stop(number);
    }

    /** Puts a phone's machine to sleep, keeping its apps' Lua; it tries again next second while that can't be done. */
    private void sleep(int number) {
        if (!lua.suspend(number)) return;
        activeUntil.remove(number);
        awake.remove(number);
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

    /** One tick of every running machine. */
    void updateMachines() {
        lua.update(this::holderOf);
    }

    /** Saves the apps' daily stats now and then, when nothing else saved them sooner. */
    void saveStats() {
        if (statsChanged && clock.ticks() % STATS_SAVE_TICKS == 0) {
            statsChanged = false;
            data.get()
                .markDirty();
        }
    }

    /**
     * Once a second: a phone whose apps may not run stops, a machine that stopped or never booted shows its app
     * crashed, a background app with data waiting wakes at most once a while, and a machine with nothing to do stops.
     */
    void everySecond() {
        long ticks = clock.ticks();
        Set<Integer> numbers = new HashSet<>(lua.numbers());
        numbers.addAll(waiting.keySet());
        for (int number : numbers) {
            EntityPlayerMP holder = holderOf(number);
            PhoneMachine machine = lua.machine(number);
            if (!mayRun(number, holder)) {
                // Put away, switched off or flat, it sleeps; with no apps left there's nothing to keep.
                if (machine != null) {
                    if (installed(number).isEmpty()) stop(number);
                    else sleep(number);
                }
                if (foreground.containsKey(number)) {
                    String id = foreground.get(number);
                    screens.put(number, new Screen(id, State.UNREACHABLE, List.of(), ""));
                    clock.changed();
                }
                waiting.remove(number);
                continue;
            }
            if (machine != null && !machine.running()) {
                // It stopped: an error in BeCom OS, or no room for it.
                String error = machine.lastError();
                stop(number);
                String id = foreground.get(number);
                if (id != null) {
                    screens.put(
                        number,
                        new Screen(id, State.CRASHED, List.of(), AppTree.cap(error == null ? "stopped" : error, 160)));
                    clock.changed();
                }
                continue;
            }
            if (lua.bootTimedOut(number)) {
                stop(number);
                String id = foreground.get(number);
                if (id != null) screens.put(number, new Screen(id, State.CRASHED, List.of(), "didn't boot"));
                clock.changed();
                continue;
            }
            boolean saving = carried.saving(number);
            Deque<Object[]> w = waiting.get(number);
            if (w != null && !w.isEmpty()
                && !saving
                && ticks - lastWake.getOrDefault(number, Long.MIN_VALUE / 2)
                    >= (long) t.appWakeSeconds() * AppClock.TICKS_PER_SECOND) {
                if (machine == null) machine = start(number, holder);
                if (machine != null) {
                    lastWake.put(number, ticks);
                    activeUntil.put(number, ticks + (long) t.appAwakeSeconds() * AppClock.TICKS_PER_SECOND);
                    Set<String> woken = new HashSet<>();
                    for (Object[] signal : w) {
                        lua.push(number, signal);
                        woken.add((String) signal[1]);
                    }
                    waiting.remove(number);
                    clock.changed();
                    awake.computeIfAbsent(number, n -> new HashSet<>())
                        .addAll(woken);
                    for (String id : woken) {
                        PhoneApps.App app = app(number, id);
                        if (app != null) data.get()
                            .apps(number)
                            .replace(app.woke(clock.day()));
                    }
                    data.get()
                        .markDirty();
                }
            }
            boolean busy = foreground.containsKey(number) || activeUntil.getOrDefault(number, 0L) > ticks && !saving;
            if (machine != null && !busy) sleep(number);
        }
    }

    /** Forgets the apps and the files of phones whose numbers are gone. */
    void forgetGonePhones() {
        AppsSavedData apps = data.get();
        for (int number : List.copyOf(apps.numbers())) {
            if (phones.record(number) != null) continue;
            apps.forget(number);
            PhoneMachine.forgetStorage(number);
        }
    }

    /** The server stops: every phone's machine sleeps, to wake as it was when the server starts again. */
    void stopAll() {
        lua.suspendAll();
        activeUntil.clear();
        awake.clear();
        foreground.clear();
        screens.clear();
        waiting.clear();
    }

    // endregion
}
