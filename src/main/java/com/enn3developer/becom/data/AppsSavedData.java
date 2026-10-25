package com.enn3developer.becom.data;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.storage.MapStorage;
import net.minecraftforge.common.util.Constants;

import com.enn3developer.becom.logic.app.Acks;
import com.enn3developer.becom.logic.app.AppLimits;
import com.enn3developer.becom.logic.app.AppLogs;
import com.enn3developer.becom.logic.app.AppManifest;
import com.enn3developer.becom.logic.app.AppMemory;
import com.enn3developer.becom.logic.app.AppPackage;
import com.enn3developer.becom.logic.app.AppStore;
import com.enn3developer.becom.logic.app.AppTimers;
import com.enn3developer.becom.logic.app.Everies;
import com.enn3developer.becom.logic.app.Inbox;
import com.enn3developer.becom.logic.app.Notices;
import com.enn3developer.becom.logic.app.PhoneAppData;
import com.enn3developer.becom.logic.app.PhoneApps;
import com.enn3developer.becom.logic.app.Values;
import com.enn3developer.becom.logic.me.MeWatches;

/**
 * Phone apps, kept with the Overworld: everything the app host keeps of every phone's apps (installed apps and their
 * settings, notifications, logs, timers, the messages waiting for them, Java apps' memories), the sends waiting for
 * verdicts, and the server-wide App Store. A Lua app's files are kept here, not on the phone's own storage, so a
 * phone's OpenComputers machine can stop whenever it's put away and lose nothing; a Java app's manifest is, so it's
 * still listed when its mod is gone. What's plain data is kept in its own encoding (Values).
 */
public final class AppsSavedData extends WorldSavedData {

    public static final String NAME = "becom_apps";

    private final Map<Integer, PhoneAppData> phones = new HashMap<>();
    private final Acks acks = new Acks();
    private final AppStore store = new AppStore();
    // The day, of the world's total time, each BeCom Card computer last ran: one gone long enough loses its number.
    private final Map<Integer, Long> seen = new HashMap<>();

    public AppsSavedData(String name) {
        super(name);
    }

    public static AppsSavedData get(World world) {
        MapStorage storage = world.mapStorage;
        AppsSavedData data = (AppsSavedData) storage.loadData(AppsSavedData.class, NAME);
        if (data == null) {
            data = new AppsSavedData(NAME);
            storage.setData(NAME, data);
        }
        return data;
    }

    private AppLimits limits = AppLimits.DEFAULTS;

    /** The server's limits, for the store and every phone. */
    public void setLimits(AppLimits limits) {
        this.limits = limits;
        store.setLimits(limits);
        for (PhoneAppData phone : phones.values()) phone.apps()
            .setLimits(limits);
    }

    private BiConsumer<Integer, PhoneAppData> made = (number, phone) -> {};

    /** Hands {@code made} each phone's data made from now on, by its number, before anything else is kept in it. */
    public void onMade(BiConsumer<Integer, PhoneAppData> made) {
        this.made = made;
    }

    /** What's kept of the apps on {@code number}, made on first use. */
    public PhoneAppData phone(int number) {
        PhoneAppData phone = phones.get(number);
        if (phone == null) {
            phone = fresh(number);
            made.accept(number, phone);
        }
        return phone;
    }

    // A phone's data as it's made, saved or new.
    private PhoneAppData fresh(int number) {
        PhoneAppData phone = new PhoneAppData();
        phone.apps()
            .setLimits(limits);
        phones.put(number, phone);
        return phone;
    }

    /** What's kept of the apps on {@code number}, or null when nothing is. */
    public PhoneAppData phoneIfAny(int number) {
        return phones.get(number);
    }

    /** The apps installed on {@code number}, made on first use. */
    public PhoneApps apps(int number) {
        return phone(number).apps();
    }

    /** The sends of every phone's apps and every computer waiting for their verdicts. */
    public Acks acks() {
        return acks;
    }

    public AppStore store() {
        return store;
    }

    /**
     * Starts phone {@code number}'s apps over (docs/app-api.md §7.1): nothing of them is kept but the count of its
     * installs, which goes on, so nothing an app did before is taken for one installed since. Its data is made afresh,
     * as any phone's is.
     */
    public void wipe(int number) {
        PhoneAppData old = phones.remove(number);
        PhoneAppData phone = fresh(number);
        if (old != null) phone.apps()
            .restoreSeq(
                old.apps()
                    .seq());
        made.accept(number, phone);
        markDirty();
    }

    /** Forgets a phone's apps: its number is gone. */
    public void forget(int number) {
        if (phones.remove(number) != null | seen.remove(number) != null) markDirty();
    }

    /** The numbers that have anything of apps kept. */
    public java.util.Set<Integer> numbers() {
        return java.util.Collections.unmodifiableSet(phones.keySet());
    }

    /** The numbers of the computers whose last run is kept. */
    public java.util.Set<Integer> seenNumbers() {
        return java.util.Collections.unmodifiableSet(seen.keySet());
    }

    /** A computer with {@code number} ran on {@code day}. */
    public void seen(int number, long day) {
        Long before = seen.put(number, day);
        if (before == null || before != day) markDirty();
    }

    /** The day a computer with {@code number} last ran, or null when it never did since this was kept. */
    public Long seenOn(int number) {
        return seen.get(number);
    }

    @Override
    public boolean isDirty() {
        return super.isDirty();
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        NBTTagList list = nbt.getTagList("phones", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound phone = list.getCompoundTagAt(i);
            int number = phone.getInteger("number");
            PhoneAppData kept = phones.containsKey(number) ? phones.get(number) : fresh(number);
            PhoneApps apps = kept.apps();
            apps.restoreSeq(phone.getLong("seq"));
            NBTTagList installed = phone.getTagList("apps", Constants.NBT.TAG_COMPOUND);
            for (int j = 0; j < installed.tagCount(); j++) {
                NBTTagCompound tag = installed.getCompoundTagAt(j);
                String mod = tag.hasKey("mod") ? tag.getString("mod") : null;
                AppPackage files = mod == null ? files(tag) : AppPackage.EMPTY;
                AppManifest manifest = mod == null ? AppManifest.parse(files.main())
                    : manifest(tag.getCompoundTag("manifest"));
                if (manifest == null) continue;
                apps.restore(
                    new PhoneApps.App(
                        manifest,
                        files,
                        mod,
                        tag.getString("author"),
                        origin(tag),
                        tag.getLong("seq"),
                        tag.getString("start")
                            .isEmpty() ? null : tag.getString("start"),
                        tag.getLong("day"),
                        tag.getInteger("woke"),
                        tag.getLong("eu"),
                        tag.getInteger("denied")));
            }
            restoreKept(kept, phone);
        }
        for (Object o : Values.list(decoded(nbt, "acks"))) {
            if (!(o instanceof Map<?, ?>p) || !(p.get("id") instanceof Long id)
                || !(p.get("number") instanceof Long number)
                || !(p.get("effect") instanceof String effect)
                || !(p.get("deadline") instanceof Long deadline)) continue;
            acks.restore(
                new Acks.Pending(
                    id,
                    (int) (long) number,
                    p.get("app") instanceof String app ? app : null,
                    table(p.get("result")),
                    effect,
                    deadline));
        }
        acks.restoreLast(nbt.getLong("ackLast"));
        NBTTagList entries = nbt.getTagList("store", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < entries.tagCount(); i++) {
            NBTTagCompound tag = entries.getCompoundTagAt(i);
            String mod = tag.hasKey("mod") ? tag.getString("mod") : null;
            AppPackage files = mod == null ? files(tag) : AppPackage.EMPTY;
            AppManifest manifest = mod == null ? AppManifest.parse(files.main())
                : manifest(tag.getCompoundTag("manifest"));
            if (manifest == null) continue;
            store.restore(
                new AppStore.Entry(
                    manifest,
                    files,
                    mod,
                    mod == null ? new UUID(tag.getLong("authorMost"), tag.getLong("authorLeast")) : null,
                    tag.getString("authorName"),
                    tag.getLong("published"),
                    tag.getInteger("installs"),
                    tag.getBoolean("hidden"),
                    tag.getBoolean("team")));
        }
        NBTTagList removed = nbt.getTagList("removed", Constants.NBT.TAG_STRING);
        for (int i = 0; i < removed.tagCount(); i++) store.restoreRemoved(removed.getStringTagAt(i));
        NBTTagList reports = nbt.getTagList("reports", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < reports.tagCount(); i++) {
            NBTTagCompound tag = reports.getCompoundTagAt(i);
            store.restoreReport(tag.getString("id"), new UUID(tag.getLong("most"), tag.getLong("least")));
        }
        NBTTagList computers = nbt.getTagList("seen", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < computers.tagCount(); i++) {
            NBTTagCompound tag = computers.getCompoundTagAt(i);
            seen.put(tag.getInteger("number"), tag.getLong("day"));
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        NBTTagList list = new NBTTagList();
        for (Map.Entry<Integer, PhoneAppData> entry : phones.entrySet()) {
            PhoneAppData kept = entry.getValue();
            if (kept.isEmpty()) continue;
            NBTTagCompound phone = new NBTTagCompound();
            phone.setInteger("number", entry.getKey());
            phone.setLong(
                "seq",
                kept.apps()
                    .seq());
            NBTTagList installed = new NBTTagList();
            for (PhoneApps.App app : kept.apps()
                .all()) {
                NBTTagCompound tag = new NBTTagCompound();
                if (app.java()) {
                    tag.setString("mod", app.mod());
                    tag.setTag("manifest", manifest(app.manifest()));
                } else {
                    files(tag, app.files());
                }
                tag.setString("author", app.author());
                tag.setBoolean(
                    "store",
                    app.origin()
                        .store());
                tag.setBoolean(
                    "system",
                    app.origin()
                        .system());
                tag.setString(
                    "where",
                    app.origin()
                        .where());
                tag.setLong("seq", app.seq());
                if (app.start() != null) tag.setString("start", app.start());
                tag.setLong("day", app.day());
                tag.setInteger("woke", app.woke());
                tag.setLong("eu", app.euToday());
                tag.setInteger("denied", app.denied());
                installed.appendTag(tag);
            }
            phone.setTag("apps", installed);
            saveKept(kept, phone);
            list.appendTag(phone);
        }
        nbt.setTag("phones", list);
        Map<Object, Object> pending = new LinkedHashMap<>();
        for (Acks.Pending p : acks.all()) {
            Map<Object, Object> tag = new LinkedHashMap<>();
            tag.put("id", p.id());
            tag.put("number", (long) p.number());
            if (p.app() != null) tag.put("app", p.app());
            if (p.result() != null) tag.put("result", p.result());
            tag.put("effect", p.effect());
            tag.put("deadline", p.deadline());
            pending.put((long) pending.size() + 1, tag);
        }
        nbt.setByteArray("acks", Values.encode(pending));
        nbt.setLong("ackLast", acks.last());
        NBTTagList entries = new NBTTagList();
        for (AppStore.Entry e : store.all()) {
            NBTTagCompound tag = new NBTTagCompound();
            if (e.java()) {
                tag.setString("mod", e.mod());
                tag.setTag("manifest", manifest(e.manifest()));
            } else {
                files(tag, e.files());
                tag.setLong(
                    "authorMost",
                    e.author()
                        .getMostSignificantBits());
                tag.setLong(
                    "authorLeast",
                    e.author()
                        .getLeastSignificantBits());
            }
            tag.setString("authorName", e.authorName());
            tag.setLong("published", e.published());
            tag.setInteger("installs", e.installs());
            tag.setBoolean("hidden", e.hidden());
            tag.setBoolean("team", e.team());
            entries.appendTag(tag);
        }
        nbt.setTag("store", entries);
        NBTTagList removed = new NBTTagList();
        for (String id : store.removed()) removed.appendTag(new net.minecraft.nbt.NBTTagString(id));
        nbt.setTag("removed", removed);
        NBTTagList reports = new NBTTagList();
        for (Map.Entry<String, java.util.Set<UUID>> entry : store.reports()
            .entrySet()) {
            for (UUID player : entry.getValue()) {
                NBTTagCompound tag = new NBTTagCompound();
                tag.setString("id", entry.getKey());
                tag.setLong("most", player.getMostSignificantBits());
                tag.setLong("least", player.getLeastSignificantBits());
                reports.appendTag(tag);
            }
        }
        nbt.setTag("reports", reports);
        NBTTagList computers = new NBTTagList();
        for (Map.Entry<Integer, Long> entry : seen.entrySet()) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("number", entry.getKey());
            tag.setLong("day", entry.getValue());
            computers.appendTag(tag);
        }
        nbt.setTag("seen", computers);
    }

    // A file is up to 64 KB of UTF-8: too big for an NBT string, which writeUTF caps at 65,535 bytes, failing the
    // whole save. As bytes it has no such limit.
    private static void files(NBTTagCompound tag, AppPackage files) {
        NBTTagList list = new NBTTagList();
        for (Map.Entry<String, String> file : files.files()
            .entrySet()) {
            NBTTagCompound one = new NBTTagCompound();
            one.setString("path", file.getKey());
            one.setByteArray(
                "source",
                file.getValue()
                    .getBytes(StandardCharsets.UTF_8));
            list.appendTag(one);
        }
        tag.setTag("files", list);
    }

    private static NBTTagCompound manifest(AppManifest m) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("id", m.id());
        tag.setString("name", m.name());
        tag.setString("version", m.version());
        tag.setInteger("accent", m.accent());
        tag.setString("icon", m.icon());
        tag.setString("about", m.about());
        tag.setInteger("uses", m.uses());
        return tag;
    }

    /** A Java app's manifest as it was saved; null for one that doesn't read. */
    private static PhoneApps.Origin origin(NBTTagCompound tag) {
        if (tag.getBoolean("system")) return PhoneApps.Origin.SYSTEM;
        return tag.getBoolean("store") ? PhoneApps.Origin.STORE : PhoneApps.Origin.computer(tag.getString("where"));
    }

    private static AppManifest manifest(NBTTagCompound tag) {
        String id = tag.getString("id");
        if (AppManifest.badId(id) != null) return null;
        return new AppManifest(
            id,
            tag.getString("name"),
            tag.getString("version"),
            tag.getInteger("accent"),
            tag.getString("icon"),
            tag.getString("about"),
            tag.getInteger("uses"));
    }

    private static AppPackage files(NBTTagCompound tag) {
        Map<String, String> files = new HashMap<>();
        NBTTagList list = tag.getTagList("files", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound one = list.getCompoundTagAt(i);
            files.put(one.getString("path"), new String(one.getByteArray("source"), StandardCharsets.UTF_8));
        }
        return new AppPackage(files);
    }

    // region What's plain data

    /** A phone's notifications, logs, timers, waiting messages and Java apps' memories, each in its own encoding. */
    private static void saveKept(PhoneAppData kept, NBTTagCompound phone) {
        Map<Object, Object> notices = new LinkedHashMap<>();
        for (Notices.Notice n : kept.notices()
            .all()) {
            Map<Object, Object> tag = new LinkedHashMap<>();
            tag.put("app", n.app());
            tag.put("key", n.key());
            tag.put("title", n.title());
            tag.put("text", n.text());
            tag.put("time", n.time());
            notices.put((long) notices.size() + 1, tag);
        }
        phone.setByteArray("notices", Values.encode(notices));
        Map<Object, Object> logs = new LinkedHashMap<>();
        for (Map.Entry<String, List<AppLogs.Line>> log : kept.logs()
            .all()
            .entrySet()) {
            Map<Object, Object> lines = new LinkedHashMap<>();
            for (AppLogs.Line line : log.getValue()) {
                Map<Object, Object> tag = new LinkedHashMap<>();
                tag.put("time", line.time());
                tag.put(
                    "level",
                    line.level()
                        .word());
                tag.put("text", line.text());
                lines.put((long) lines.size() + 1, tag);
            }
            logs.put(log.getKey(), lines);
        }
        phone.setByteArray("logs", Values.encode(logs));
        Map<Object, Object> timers = new LinkedHashMap<>();
        for (AppTimers.Timer timer : kept.timers()
            .all()) {
            Map<Object, Object> tag = new LinkedHashMap<>();
            tag.put("app", timer.app());
            tag.put("key", timer.key());
            tag.put("due", timer.due());
            tag.put("msg", timer.message());
            timers.put((long) timers.size() + 1, tag);
        }
        phone.setByteArray("timers", Values.encode(timers));
        Map<Object, Object> watches = new LinkedHashMap<>();
        for (MeWatches.Watch watch : kept.watches()
            .all()) {
            Map<Object, Object> tag = new LinkedHashMap<>();
            tag.put("app", watch.app());
            tag.put("key", watch.key());
            tag.put("what", watch.what());
            tag.put("below", watch.below());
            tag.put("limit", watch.limit());
            tag.put("msg", watch.message());
            tag.put("armed", watch.armed());
            watches.put((long) watches.size() + 1, tag);
        }
        phone.setByteArray("watches", Values.encode(watches));
        Map<Object, Object> inbox = new LinkedHashMap<>();
        for (Inbox.Entry entry : kept.inbox()
            .all()) {
            Map<Object, Object> tag = new LinkedHashMap<>();
            tag.put("app", entry.app());
            tag.put("tree", entry.tree());
            tag.put("msg", entry.message());
            tag.put("ack", entry.ack());
            tag.put("wakes", entry.wakes());
            if (entry.effect() != null) tag.put("effect", entry.effect());
            inbox.put((long) inbox.size() + 1, tag);
        }
        phone.setByteArray("inbox", Values.encode(inbox));
        NBTTagList memories = new NBTTagList();
        for (Map.Entry<String, AppMemory> entry : kept.memories()
            .entrySet()) {
            AppMemory memory = entry.getValue();
            if (memory.isEmpty()) continue;
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("app", entry.getKey());
            if (memory.state() != null) tag.setByteArray("state", memory.state());
            tag.setBoolean("shown", memory.shown());
            Map<Object, Object> everies = new LinkedHashMap<>();
            for (Everies.Every every : memory.everies()
                .all()) {
                Map<Object, Object> t = new LinkedHashMap<>();
                t.put("key", every.key());
                t.put("seconds", every.seconds());
                t.put("msg", every.msg());
                t.put("due", every.due());
                everies.put((long) everies.size() + 1, t);
            }
            tag.setByteArray("everies", Values.encode(everies));
            memories.appendTag(tag);
        }
        phone.setTag("memories", memories);
    }

    /** What {@link #saveKept} kept; anything that doesn't read is left out. */
    private static void restoreKept(PhoneAppData kept, NBTTagCompound phone) {
        for (Object o : Values.list(decoded(phone, "notices"))) {
            if (o instanceof Map<?, ?>n && n.get("app") instanceof String app
                && n.get("key") instanceof String key
                && n.get("title") instanceof String title
                && n.get("text") instanceof String text
                && n.get("time") instanceof Long time)
                kept.notices()
                    .restore(new Notices.Notice(app, key, title, text, time));
        }
        if (decoded(phone, "logs") instanceof Map<?, ?>logs) {
            for (Map.Entry<?, ?> log : logs.entrySet()) {
                if (!(log.getKey() instanceof String app)) continue;
                for (Object o : Values.list(log.getValue())) {
                    if (o instanceof Map<?, ?>l && l.get("time") instanceof Long time
                        && l.get("text") instanceof String text)
                        kept.logs()
                            .restore(
                                app,
                                new AppLogs.Line(time, AppLogs.Level.of(String.valueOf(l.get("level"))), text));
                }
            }
        }
        for (Object o : Values.list(decoded(phone, "timers"))) {
            if (o instanceof Map<?, ?>tm && tm.get("app") instanceof String app
                && tm.get("key") instanceof String key
                && tm.get("due") instanceof Long due
                && table(tm.get("msg")) != null)
                kept.timers()
                    .restore(new AppTimers.Timer(app, key, due, table(tm.get("msg"))));
        }
        for (Object o : Values.list(decoded(phone, "watches"))) {
            if (o instanceof Map<?, ?>w && w.get("app") instanceof String app
                && w.get("key") instanceof String key
                && w.get("what") instanceof String what
                && w.get("below") instanceof Boolean below
                && w.get("limit") instanceof Long limit
                && table(w.get("msg")) != null
                && w.get("armed") instanceof Boolean armed)
                kept.watches()
                    .restore(new MeWatches.Watch(app, key, what, below, limit, table(w.get("msg")), armed));
        }
        for (Object o : Values.list(decoded(phone, "inbox"))) {
            if (o instanceof Map<?, ?>e && e.get("app") instanceof String app
                && e.get("tree") instanceof String tree
                && table(e.get("msg")) != null
                && e.get("ack") instanceof Long ack)
                kept.inbox()
                    .add(
                        new Inbox.Entry(
                            app,
                            tree,
                            table(e.get("msg")),
                            ack,
                            Boolean.TRUE.equals(e.get("wakes")),
                            e.get("effect") instanceof String effect ? effect : null));
        }
        NBTTagList memories = phone.getTagList("memories", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < memories.tagCount(); i++) {
            NBTTagCompound tag = memories.getCompoundTagAt(i);
            PhoneApps.App app = kept.apps()
                .get(tag.getString("app"));
            if (app == null || !app.java()) continue;
            AppMemory memory = kept.memory(app.id());
            if (tag.hasKey("state")) memory.setState(tag.getByteArray("state"));
            memory.setShown(tag.getBoolean("shown"));
            for (Object o : Values.list(decoded(tag, "everies"))) {
                if (o instanceof Map<?, ?>t && t.get("key") instanceof String key
                    && t.get("seconds") instanceof Number seconds
                    && table(t.get("msg")) != null
                    && t.get("due") instanceof Number due)
                    memory.everies()
                        .restore(new Everies.Every(key, seconds.doubleValue(), table(t.get("msg")), due.doubleValue()));
            }
        }
    }

    private static Object decoded(NBTTagCompound tag, String key) {
        if (!tag.hasKey(key)) return null;
        try {
            return Values.decode(tag.getByteArray(key));
        } catch (Values.Malformed e) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<Object, Object> table(Object o) {
        return o instanceof Map<?, ?>m ? (Map<Object, Object>) m : null;
    }

    // endregion
}
