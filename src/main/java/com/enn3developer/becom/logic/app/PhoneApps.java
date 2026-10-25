package com.enn3developer.becom.logic.app;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import com.enn3developer.becom.api.Use;

/**
 * The apps installed on one phone, Lua and Java, in install order, and each one's settings: what its holder switched
 * off, and how often it woke today and what it cost. Pure, so the rules are tested without a world.
 * <p>
 * Every install and update gets the next number of the phone's own count, its {@code seq}: a phone's OS that finds an
 * app it has loaded under another number drops it, as it was installed again, updated or uninstalled since.
 */
public final class PhoneApps {

    /**
     * Where an app came from: the App Store, a computer at a position, or the system, which preinstalled it on an
     * unrooted phone (docs/app-api.md §3.4). The system's apps weigh nothing, take no slot, and stay.
     */
    public record Origin(Source source, String where) {

        public enum Source {
            STORE,
            COMPUTER,
            SYSTEM
        }

        public static final Origin STORE = new Origin(Source.STORE, "");
        public static final Origin SYSTEM = new Origin(Source.SYSTEM, "");

        public static Origin computer(String where) {
            return new Origin(Source.COMPUTER, where);
        }

        public boolean store() {
            return source == Source.STORE;
        }

        public boolean system() {
            return source == Source.SYSTEM;
        }
    }

    /** Why an app's next cold start happens, when its runtime can't know it by itself. */
    public static final String INSTALL = "install";
    public static final String UPDATE = "update";
    /** A Java app's: its memory went with the round that crashed it, so the host tells its next start why. */
    public static final String CRASH = "crash";

    /**
     * One installed app. {@code mod} is the id of the mod a Java app is from, and its {@code author} that mod's name;
     * a Lua app has no mod, and its {@code files} are its package, which a Java app's are empty of. {@code denied}
     * holds the bits of the {@link Use}s it says it uses but may not: those its holder switched off in its settings,
     * and the root uses its phone's owner hasn't granted it (docs/app-api.md §7.1). {@code start} is why its next
     * cold start happens, "install", "update" or "crash", until it has started; null after.
     */
    public record App(AppManifest manifest, AppPackage files, String mod, String author, Origin origin, long seq,
        String start, long day, int woke, long euToday, int denied) {

        /** Whether it may use {@code use}: it says so, and its holder didn't switch it off. */
        public boolean allows(Use use) {
            return manifest.uses(use) && (denied & use.bit()) == 0;
        }

        /** Whether it may wake a sleeping phone: it says it uses {@code background}, and its holder left that on. */
        public boolean background() {
            return allows(Use.BACKGROUND);
        }

        /** Whether it runs on the Java runtime: a mod's app. */
        public boolean java() {
            return mod != null;
        }

        public App withAllowed(Use use, boolean on) {
            int bits = on ? denied & ~use.bit() : denied | use.bit();
            return new App(manifest, files, mod, author, origin, seq, start, day, woke, euToday, bits);
        }

        /** It with those of the uses {@code asked} that are in {@code granted} on, and the rest of them off. */
        public App granted(int asked, int granted) {
            int bits = denied & ~asked | asked & ~granted;
            return new App(manifest, files, mod, author, origin, seq, start, day, woke, euToday, bits);
        }

        public String id() {
            return manifest.id();
        }

        /** It has started since it was installed, updated or crashed. */
        public App started() {
            return start == null ? this
                : new App(manifest, files, mod, author, origin, seq, null, day, woke, euToday, denied);
        }

        /** A Java app crashed: its next start says so. */
        public App crashed() {
            return new App(manifest, files, mod, author, origin, seq, CRASH, day, woke, euToday, denied);
        }

        /** Counts a wake on {@code today}, starting over on a new day. */
        public App woke(long today) {
            return today == day
                ? new App(manifest, files, mod, author, origin, seq, start, day, woke + 1, euToday, denied)
                : new App(manifest, files, mod, author, origin, seq, start, today, 1, 0, denied);
        }

        public App used(long today, long eu) {
            return today == day
                ? new App(manifest, files, mod, author, origin, seq, start, day, woke, euToday + eu, denied)
                : new App(manifest, files, mod, author, origin, seq, start, today, 0, eu, denied);
        }
    }

    public enum Installed {
        NEW,
        UPDATED,
        /** The phone holds as many apps as it may, or its disk has no room for this one. */
        FULL,
        NOT_AN_APP,
        TOO_BIG,
        /** An app of that name by someone else is installed: it's left alone, uninstall it first. */
        OTHER_AUTHOR,
        /** A mod's app has that name: a Lua app can't take it (docs/app-api.md §3.3). */
        RESERVED
    }

    private final List<App> apps = new ArrayList<>();
    private AppLimits limits = AppLimits.DEFAULTS;
    // The phone's count of installs and updates, which numbers each one.
    private long seq;

    /** The server's limits, for installs from now on. */
    public void setLimits(AppLimits limits) {
        this.limits = limits;
    }

    /**
     * Installs Lua app {@code files}, replacing one of its id by the same author and keeping that one's settings and
     * place. One by someone else stays: an app named like another must not take its place, nor what its holder
     * allowed it. It must fit the phone's disk with the other apps and {@code stored}, the bytes all apps' files take
     * (docs/app-api.md §3.5).
     */
    public Installed install(AppPackage files, String author, Origin origin, long stored) {
        if (files.malformed() != null) return Installed.NOT_AN_APP;
        if (limits.misfit(files) != null) return Installed.TOO_BIG;
        AppManifest manifest = AppManifest.parse(files.main());
        if (manifest == null) return Installed.NOT_AN_APP;
        return install(manifest, files, null, author, origin, files.size(), stored);
    }

    /**
     * Installs Java app {@code manifest}, mod {@code mod}'s, named {@code modName}, as {@link #install(AppPackage,
     * String, Origin, long)} does a Lua one. It weighs {@code javaAppKB}, whatever its code does.
     */
    public Installed install(AppManifest manifest, String mod, String modName, Origin origin, long stored) {
        return install(manifest, AppPackage.EMPTY, mod, modName, origin, limits.javaAppBytes(), stored);
    }

    private Installed install(AppManifest manifest, AppPackage files, String mod, String author, Origin origin,
        long size, long stored) {
        long others = stored;
        for (App app : apps) if (!app.id()
            .equals(manifest.id())) others += sizeOf(app);
        if (others + size > limits.storageBytes()) return Installed.FULL;
        for (int i = 0; i < apps.size(); i++) {
            App old = apps.get(i);
            if (!old.id()
                .equals(manifest.id())) continue;
            // The same author, and the same runtime: a mod named like a player takes no player's app.
            if (!old.author()
                .equals(author) || !Objects.equals(old.mod(), mod)) return Installed.OTHER_AUTHOR;
            apps.set(i, updated(old, manifest, files));
            return Installed.UPDATED;
        }
        if (slotsTaken() >= limits.appsPerPhone()) return Installed.FULL;
        // Its root uses wait for its phone's owner's grant.
        apps.add(new App(manifest, files, mod, author, origin, ++seq, INSTALL, 0, 0, 0, rootUses(manifest)));
        return Installed.NEW;
    }

    /**
     * The bits of the root uses {@code manifest} says it uses: what only a grant lets an app have (docs/app-api.md §7).
     */
    public static int rootUses(AppManifest manifest) {
        int bits = 0;
        for (Use use : Use.VALUES) if (use.root() && manifest.uses(use)) bits |= use.bit();
        return bits;
    }

    /**
     * Puts the system's apps, mod {@code mod}'s, named {@code modName}, before every other, in the order given: those
     * the phone lacks are installed past any limit, as they take neither room nor a slot (docs/app-api.md §3.5).
     * Returns whether any was.
     */
    public boolean preinstall(List<AppManifest> system, String mod, String modName) {
        boolean any = false;
        for (int i = 0; i < system.size(); i++) {
            AppManifest manifest = system.get(i);
            if (get(manifest.id()) != null) continue;
            apps.add(
                Math.min(i, apps.size()),
                new App(manifest, AppPackage.EMPTY, mod, modName, Origin.SYSTEM, ++seq, INSTALL, 0, 0, 0, 0));
            any = true;
        }
        return any;
    }

    /** The slots of {@code appsPerPhone} the installed apps take: all but the system's. */
    private int slotsTaken() {
        int taken = 0;
        for (App app : apps) if (!app.origin()
            .system()) taken++;
        return taken;
    }

    private App updated(App old, AppManifest manifest, AppPackage files) {
        return new App(
            manifest,
            files,
            old.mod(),
            old.author(),
            old.origin(),
            ++seq,
            UPDATE,
            old.day(),
            old.woke(),
            old.euToday(),
            deniedAfter(old, manifest));
    }

    /**
     * What {@code old} may not use once {@code manifest} is its own: what it may not now, and a root use it didn't say
     * it uses before, which waits for a grant as a new app's do. The system's hold all theirs (docs/app-api.md §9.1).
     */
    private static int deniedAfter(App old, AppManifest manifest) {
        if (old.origin()
            .system()) return old.denied();
        return old.denied() | rootUses(manifest) & ~rootUses(old.manifest());
    }

    /**
     * Java app {@code manifest} as its mod registered it this run: one installed under an older version updates, and
     * cold-starts; one whose version is the same only takes the manifest. Returns whether it updated.
     */
    public boolean registered(AppManifest manifest) {
        for (int i = 0; i < apps.size(); i++) {
            App old = apps.get(i);
            if (!old.java() || !old.id()
                .equals(manifest.id())) continue;
            boolean update = !old.manifest()
                .version()
                .equals(manifest.version());
            apps.set(
                i,
                update ? updated(old, manifest, old.files())
                    : new App(
                        manifest,
                        old.files(),
                        old.mod(),
                        old.author(),
                        old.origin(),
                        old.seq(),
                        old.start(),
                        old.day(),
                        old.woke(),
                        old.euToday(),
                        deniedAfter(old, manifest)));
            return update;
        }
        return false;
    }

    /** An app as it was saved. */
    public void restore(App app) {
        seq = Math.max(seq, app.seq());
        boolean fits = app.origin()
            .system() || slotsTaken() < AppLimits.MAX_APPS_PER_PHONE;
        if (fits && get(app.id()) == null) apps.add(app);
    }

    /** The phone's count of installs and updates so far. */
    public long seq() {
        return seq;
    }

    /** The count as it was saved, which may be past every app still installed. */
    public void restoreSeq(long seq) {
        this.seq = Math.max(this.seq, seq);
    }

    public App get(String id) {
        for (App app : apps) if (app.id()
            .equals(id)) return app;
        return null;
    }

    public void replace(App app) {
        for (int i = 0; i < apps.size(); i++) if (apps.get(i)
            .id()
            .equals(app.id())) apps.set(i, app);
    }

    public boolean uninstall(String id) {
        return apps.removeIf(
            app -> app.id()
                .equals(id));
    }

    public List<App> all() {
        return Collections.unmodifiableList(apps);
    }

    /**
     * The bytes {@code app} takes of the phone's disk: a Lua app its package's, a Java app {@code javaAppKB}, the
     * system's none.
     */
    public int sizeOf(App app) {
        if (app.origin()
            .system()) return 0;
        return app.java() ? limits.javaAppBytes()
            : app.files()
                .size();
    }

    /** The bytes the installed apps take of the phone's disk. */
    public long size() {
        long bytes = 0;
        for (App app : apps) bytes += sizeOf(app);
        return bytes;
    }

    public boolean isEmpty() {
        return apps.isEmpty();
    }
}
