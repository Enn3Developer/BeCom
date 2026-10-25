package com.enn3developer.becom.apps.builtin;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import com.enn3developer.becom.api.AppContext;
import com.enn3developer.becom.api.Codec;
import com.enn3developer.becom.api.Handlers;
import com.enn3developer.becom.api.Key;
import com.enn3developer.becom.api.Keyed;
import com.enn3developer.becom.api.Manifest;
import com.enn3developer.becom.api.Msg;
import com.enn3developer.becom.api.Page;
import com.enn3developer.becom.api.PhoneApp;
import com.enn3developer.becom.api.Result;
import com.enn3developer.becom.api.State;
import com.enn3developer.becom.api.Style;
import com.enn3developer.becom.api.Sys;
import com.enn3developer.becom.api.Tone;
import com.enn3developer.becom.api.Ui;
import com.enn3developer.becom.api.Use;

/**
 * Settings (docs/app-api.md §9.1): the phone's switches, its battery, where the video window stands, a rooted phone's
 * call app, who's blocked, and its apps: each one's switches, what it cost today, its log, and Uninstall. Whoever holds
 * the phone sees its switches and battery; only its owner and their team change anything, and only they see its apps.
 */
final class SettingsApp implements PhoneApp {

    static final String ID = "becom_settings";

    private static final List<String> CORNERS = List.of("top_left", "top_right", "bottom_left", "bottom_right");

    /** An app as the Apps page lists it: its id, its name and version, and who made it, from where. */
    private record Listed(String id, String name, String version, String from, boolean system) {}

    private static final Codec<Listed> LISTED_APP = Codec.object(
        Listed::new,
        Codec.field("id", Codec.STRING, Listed::id),
        Codec.field("name", Codec.STRING, Listed::name),
        Codec.field("version", Codec.STRING, Listed::version),
        Codec.field("from", Codec.STRING, Listed::from),
        Codec.field("system", Codec.BOOL, Listed::system));

    // The page up: "" for Settings itself, "battery", "video", "call_app", "blocked", "apps", or APP's "app" and
    // "log".
    private static final Key<String> PAGE = Key.of("page", Codec.STRING, "");
    private static final Key<String> APP = Key.of("app", Codec.STRING, "");
    // What the pages show, as last read. The blocked list and the apps are null while the holder may not change the
    // phone: they're its owner's and their team's.
    private static final Key<AppContext.PhoneSettings> SETTINGS = Key
        .of("settings", AppContext.PhoneSettings.CODEC, null);
    private static final Key<AppContext.Battery> BATTERY = Key.of("battery", AppContext.Battery.CODEC, null);
    private static final Key<List<AppContext.Blocked>> BLOCKED = Key
        .of("blocked", Codec.list(AppContext.Blocked.CODEC), null);
    private static final Key<List<Listed>> LISTED = Key.of("listed", Codec.list(LISTED_APP), null);
    // The apps that may take calls, which a rooted phone's call app is one of.
    private static final Key<List<Listed>> CALLERS = Key.of("callers", Codec.list(LISTED_APP), List.of());
    private static final Key<AppContext.AppInfo> DETAIL = Key.of("detail", AppContext.AppInfo.CODEC, null);
    private static final Key<List<AppContext.LogLine>> LOG = Key
        .of("log", Codec.list(AppContext.LogLine.CODEC), List.of());
    private static final Key<Boolean> ROOTED = Key.of("rooted", Codec.BOOL, false);
    // Whom the holder was asked about unblocking.
    private static final Key<String> UNBLOCKING = Key.of("unblocking", Codec.STRING, "");

    private static final Msg<Void> READ = Msg.on(ID, "read");
    // Each change's result: it's in the next round's snapshot, so the page reads it at once.
    private static final Msg<Sys.Done> DONE = Msg.on(ID, "done", Sys.DONE);
    private static final Msg<String> OPEN = Msg.on(ID, "open", Codec.STRING);
    private static final Msg<String> OPEN_APP = Msg.on(ID, "open_app", Codec.STRING);
    private static final Msg<Void> OPEN_LOG = Msg.on(ID, "open_log");
    private static final Msg<Keyed<Boolean>> SWITCH = Msg.on(ID, "switch", Keyed.of(Codec.BOOL));
    private static final Msg<String> CORNER = Msg.on(ID, "corner", Codec.STRING);
    private static final Msg<String> CALL_APP = Msg.on(ID, "call_app", Codec.STRING);
    private static final Msg<String> UNBLOCK = Msg.on(ID, "unblock", Codec.STRING);
    private static final Msg<Sys.Confirmed> UNBLOCK_SURE = Msg.on(ID, "unblock_sure", Sys.CONFIRMED);
    private static final Msg<Keyed<Boolean>> ALLOW = Msg.on(ID, "allow", Keyed.of(Codec.BOOL));
    private static final Msg<Boolean> BACKGROUND = Msg.on(ID, "background", Codec.BOOL);
    private static final Msg<Void> UNINSTALL = Msg.on(ID, "uninstall");
    private static final Msg<Sys.Confirmed> UNINSTALL_SURE = Msg.on(ID, "uninstall_sure", Sys.CONFIRMED);

    @Override
    public Manifest manifest() {
        return Manifest.builder(ID, "Settings")
            .about("The phone's switches, its battery, who's blocked, and its apps.")
            .accent(0x5a5d62)
            .uses(Use.SETTINGS, Use.APPS)
            .icon("...ff...", ".ffffff.", ".ffffff.", "fff..fff", "fff..fff", ".ffffff.", ".ffffff.", "...ff...")
            .build();
    }

    @Override
    public void handlers(Handlers h) {
        h.handle(Sys.APP_OPEN, (ctx, state, msg) -> {
            ctx.timer()
                .every(Duration.ofSeconds(1), READ, "read");
            go(ctx, state, "");
        });
        h.handle(READ, (ctx, state, msg) -> read(ctx, state));
        h.handle(DONE, (ctx, state, msg) -> read(ctx, state));
        h.handle(Sys.SETTINGS_CHANGED, (ctx, state, msg) -> read(ctx, state));
        h.handle(Sys.APPS_CHANGED, (ctx, state, msg) -> read(ctx, state));
        h.handle(Sys.APP_BACK, (ctx, state, msg) -> {
            String up = switch (state.get(PAGE)) {
                case "" -> null;
                case "app" -> "apps";
                case "log" -> "app";
                default -> "";
            };
            if (up == null) return;
            ctx.phone()
                .consume();
            go(ctx, state, up);
        });
        h.handle(OPEN, (ctx, state, msg) -> go(ctx, state, msg.data()));
        h.handle(OPEN_APP, (ctx, state, msg) -> {
            state.write()
                .set(APP, msg.data());
            go(ctx, state, "app");
        });
        h.handle(OPEN_LOG, (ctx, state, msg) -> go(ctx, state, "log"));
        h.handle(
            SWITCH,
            (ctx, state, msg) -> ctx.settings()
                .set(
                    msg.data()
                        .key(),
                    msg.data()
                        .value(),
                    DONE));
        h.handle(
            CORNER,
            (ctx, state, msg) -> ctx.settings()
                .set("video_corner", msg.data(), DONE));
        h.handle(
            CALL_APP,
            (ctx, state, msg) -> ctx.settings()
                .set("call_app", msg.data(), DONE));
        h.handle(UNBLOCK, (ctx, state, msg) -> {
            String name = "them";
            for (AppContext.Blocked b : listOrEmpty(state.get(BLOCKED))) if (b.player()
                .equals(msg.data())) name = b.name();
            state.write()
                .set(UNBLOCKING, msg.data());
            ctx.phone()
                .confirm("Unblock " + name + "?", "They can call this phone again.", UNBLOCK_SURE);
        });
        h.handle(UNBLOCK_SURE, (ctx, state, msg) -> {
            String player = state.get(UNBLOCKING);
            state.write()
                .remove(UNBLOCKING);
            if (yes(msg.data()) && !player.isEmpty()) ctx.settings()
                .unblock(player, DONE);
        });
        h.handle(ALLOW, (ctx, state, msg) -> {
            Use use = Use.of(
                msg.data()
                    .key());
            if (use != null) ctx.apps()
                .allow(
                    state.get(APP),
                    use,
                    msg.data()
                        .value(),
                    DONE);
        });
        h.handle(
            BACKGROUND,
            (ctx, state, msg) -> ctx.apps()
                .background(state.get(APP), msg.data(), DONE));
        h.handle(UNINSTALL, (ctx, state, msg) -> {
            AppContext.AppInfo app = state.get(DETAIL);
            if (app != null) ctx.phone()
                .confirm("Uninstall " + app.name() + "?", "Its files on the phone go with it.", UNINSTALL_SURE);
        });
        h.handle(UNINSTALL_SURE, (ctx, state, msg) -> {
            if (!yes(msg.data())) return;
            ctx.apps()
                .uninstall(state.get(APP), DONE);
            go(ctx, state, "apps");
        });
    }

    private static boolean yes(Sys.Confirmed answer) {
        return answer.ok() && answer.yes();
    }

    private static <T> List<T> listOrEmpty(List<T> list) {
        return list == null ? List.of() : list;
    }

    private static void go(AppContext ctx, State state, String page) {
        States.keep(state, PAGE, page);
        read(ctx, state);
    }

    private static void read(AppContext ctx, State state) {
        String page = state.get(PAGE);
        String app = state.get(APP);
        States.keep(
            state,
            SETTINGS,
            ctx.settings()
                .get()
                .orElse(null));
        States.keep(
            state,
            BATTERY,
            ctx.apps()
                .battery()
                .orElse(null));
        States.keep(
            state,
            BLOCKED,
            ctx.settings()
                .blocked()
                .orElse(null));
        Result<List<AppContext.AppInfo>> apps = ctx.apps()
            .list();
        List<Listed> listed = null;
        List<Listed> callers = new ArrayList<>();
        AppContext.AppInfo detail = null;
        if (apps.isOk()) {
            listed = new ArrayList<>();
            for (AppContext.AppInfo a : apps.value()) {
                Listed one = new Listed(a.id(), a.name(), a.version(), from(a, false), system(a));
                listed.add(one);
                if (a.allowed()
                    .contains(Use.CALLS)) callers.add(one);
                if (a.id()
                    .equals(app) && (page.equals("app") || page.equals("log"))) detail = a;
            }
        }
        States.keep(state, LISTED, listed);
        States.keep(state, CALLERS, callers);
        States.keep(state, DETAIL, detail);
        States.keep(
            state,
            LOG,
            detail != null && page.equals("log") ? ctx.apps()
                .log(app)
                .orElse(List.of()) : List.of());
        States.keep(
            state,
            ROOTED,
            ctx.phone()
                .rooted());
    }

    private static boolean system(AppContext.AppInfo app) {
        return app.origin()
            .equals("system");
    }

    /** "by Alice, from the App Store", "by Alice, from a computer" (and where, {@code where}), or "BeCom's own". */
    private static String from(AppContext.AppInfo app, boolean where) {
        return switch (app.origin()) {
            case "system" -> "BeCom's own";
            case "store" -> "by " + app.author() + ", from the App Store";
            default -> "by " + app.author() + ", from a computer" + (where ? " at " + app.where() : "");
        };
    }

    // region The pages

    @Override
    public Page view(State state) {
        return switch (state.get(PAGE)) {
            case "battery" -> battery(state);
            case "video" -> video(state);
            case "call_app" -> callApp(state);
            case "blocked" -> blocked(state);
            case "apps" -> apps(state);
            case "app" -> app(state);
            case "log" -> log(state);
            default -> settings(state);
        };
    }

    /** Whether the holder may change the phone: its owner, or of their team. */
    private static boolean manages(State state) {
        return state.get(BLOCKED) != null;
    }

    private static int percent(AppContext.Battery b) {
        return b.max() <= 0 ? 0 : (int) Math.min(100, b.charge() * 100 / b.max());
    }

    private static Page settings(State state) {
        AppContext.PhoneSettings s = state.get(SETTINGS);
        AppContext.Battery b = state.get(BATTERY);
        boolean manages = manages(state);
        Ui.Section phone = Ui.section("This phone");
        Ui.Section calls = Ui.section("Calls");
        if (s != null) {
            phone.add(
                Ui.toggle("Silent")
                    .value(s.silent())
                    .on(SWITCH, "silent")
                    .enabled(manages),
                Ui.toggle("Do not disturb")
                    .value(s.dnd())
                    .on(SWITCH, "dnd")
                    .enabled(manages),
                Ui.toggle("Unlisted")
                    .sub("Hidden from others' Contacts")
                    .value(s.hidden())
                    .on(SWITCH, "hidden")
                    .enabled(manages));
            calls.add(
                Ui.entry("Video window")
                    .sub(Words.corner(s.videoCorner()))
                    .chevron(true)
                    .on(OPEN, "video"));
        }
        if (b != null) phone.add(
            Ui.entry("Battery")
                .sub(percent(b) + "% " + Words.duration(b.standby()) + " left")
                .chevron(true)
                .on(OPEN, "battery"));
        // An unrooted phone's call app is always Phone; a rooted one's is the holder's choice (docs/app-api.md §9.3).
        if (s != null && manages && state.get(ROOTED)) calls.add(
            Ui.entry("Call app")
                .sub(callAppName(state, s.callApp()))
                .chevron(true)
                .on(OPEN, "call_app"));
        if (manages) calls.add(
            Ui.entry("Blocked")
                .chevron(true)
                .count(
                    state.get(BLOCKED)
                        .size())
                .on(OPEN, "blocked"));
        Page page = Ui.page("Settings", phone, calls);
        List<Listed> listed = state.get(LISTED);
        if (listed == null) return page;
        // Only what the holder put on the phone: BeCom's own are always there.
        List<String> names = new ArrayList<>();
        for (Listed app : listed) if (!app.system()) names.add(app.name());
        return page.add(
            Ui.section(
                "Apps",
                Ui.entry("Installed apps")
                    .sub(
                        names.isEmpty() ? "No apps installed"
                            : names.size() + " installed: " + String.join(", ", names))
                    .chevron(true)
                    .on(OPEN, "apps")));
    }

    private static Page battery(State state) {
        AppContext.Battery b = state.get(BATTERY);
        AppContext.PhoneSettings s = state.get(SETTINGS);
        if (b == null) return Ui.page(
            "Settings › Battery",
            Ui.text("Hold the phone to see its battery.")
                .tone(Tone.DIM));
        int percent = percent(b);
        Page page = Ui.page(
            "Settings › Battery",
            Ui.big(percent + "%")
                .sub(Words.eu(b.charge()) + " of " + Words.eu(b.max()) + " EU"),
            Ui.progress(percent / 100.0)
                .tone(b.saving() ? Tone.WARN : Tone.GOOD),
            Ui.text("About " + Words.duration(b.standby()) + " on standby, " + Words.duration(b.call()) + " in calls"));
        if (b.charging()) page.add(
            Ui.text("Charging")
                .small(true)
                .tone(Tone.GOOD));
        // Most first; the apps' share as each app's own, by name, when there's any.
        Ui.Section used = Ui.section("Used today");
        for (AppContext.Share use : b.uses()) {
            if (use.name()
                .equals("apps")
                && !b.apps()
                    .isEmpty()) {
                for (AppContext.Share app : b.apps()) used.add(share(app.name(), app.share(), Tone.PLAIN));
                continue;
            }
            used.add(share(useName(use.name()), use.share(), useTone(use.name())));
        }
        page.add(used);
        if (s == null) return page;
        boolean manages = manages(state);
        return page.add(
            Ui.section(
                "Saving",
                Ui.toggle("Battery saver")
                    .sub("No background apps or video. On by itself when the battery runs low")
                    .value(s.saver())
                    .on(SWITCH, "saver")
                    .enabled(manages)
                    .padded(true),
                Ui.toggle("Warn me")
                    .sub("When the battery runs low")
                    .value(s.warns())
                    .on(SWITCH, "warns")
                    .enabled(manages)
                    .padded(true)));
    }

    private static Ui.Share share(String name, int share, Tone tone) {
        return Ui.share(name, Math.min(100, Math.max(0, share)) / 100.0)
            .label(share + "%")
            .tone(tone);
    }

    private static String useName(String use) {
        return switch (use) {
            case "standby" -> "Standby";
            case "calls" -> "Calls";
            case "video" -> "Video";
            case "screen" -> "Screen";
            case "apps" -> "Apps";
            default -> use;
        };
    }

    private static Tone useTone(String use) {
        return switch (use) {
            case "standby" -> Tone.DIM;
            case "calls" -> Tone.GOOD;
            case "video" -> Tone.INFO;
            case "screen" -> Tone.WARN;
            default -> Tone.PLAIN;
        };
    }

    private static Page video(State state) {
        AppContext.PhoneSettings s = state.get(SETTINGS);
        List<Ui.Option> options = new ArrayList<>();
        for (String corner : CORNERS) options.add(Ui.option(corner, Words.corner(corner)));
        Ui.Choice choice = Ui.choice(options.toArray(new Ui.Option[0]))
            .columns(2)
            .on(CORNER)
            .enabled(manages(state));
        if (s != null) choice.value(s.videoCorner());
        return Ui.page(
            "Settings › Video window",
            Ui.text("Where the video window and the call's notice stand on your screen, during a call.")
                .tone(Tone.DIM),
            choice);
    }

    /** The call app's name, as the apps that may take calls have it: "None" for none. */
    private static String callAppName(State state, String id) {
        if (id.isEmpty()) return "None";
        for (Listed app : state.get(CALLERS)) if (app.id()
            .equals(id)) return app.name();
        return id;
    }

    private static Page callApp(State state) {
        AppContext.PhoneSettings s = state.get(SETTINGS);
        List<Ui.Option> options = new ArrayList<>();
        options.add(Ui.option("", "None"));
        for (Listed app : state.get(CALLERS)) options.add(Ui.option(app.id(), app.name()));
        Ui.Choice choice = Ui.choice(options.toArray(new Ui.Option[0]))
            .on(CALL_APP)
            .enabled(manages(state));
        if (s != null) choice.value(s.callApp());
        return Ui.page(
            "Settings › Call app",
            Ui.text(
                "The app that rings for calls, takes them and shows them, of those allowed the call. With none, calls "
                    + "to this phone don't ring: their callers hear it's unreachable, and they're missed calls.")
                .tone(Tone.DIM),
            choice);
    }

    private static Page blocked(State state) {
        List<AppContext.Blocked> blocked = listOrEmpty(state.get(BLOCKED));
        if (blocked.isEmpty()) return Ui.page(
            "Settings › Blocked",
            Ui.text("Nobody is blocked.")
                .tone(Tone.DIM));
        List<Ui.Widget<?>> rows = new ArrayList<>();
        for (AppContext.Blocked b : blocked) {
            Ui.Entry row = Ui.entry(b.name())
                .key(b.player())
                .sub("Tap to unblock")
                .on(UNBLOCK, b.player());
            if (Words.player(b.name())) row.player(b.name());
            rows.add(row);
        }
        return Ui.page(
            "Settings › Blocked",
            Ui.list(rows)
                .rows(5)
                .paged(true));
    }

    private static Page apps(State state) {
        List<Ui.Widget<?>> rows = new ArrayList<>();
        for (Listed app : listOrEmpty(state.get(LISTED))) rows.add(
            Ui.entry(app.name() + " " + app.version())
                .key(app.id())
                .app(app.id())
                .sub(app.from())
                .chevron(true)
                .on(OPEN_APP, app.id()));
        return Ui.page(
            "Settings › Apps",
            Ui.list(rows)
                .rows(6)
                .paged(true));
    }

    private static Page app(State state) {
        AppContext.AppInfo app = state.get(DETAIL);
        if (app == null) return Ui.page(
            "Settings",
            Ui.text("This app isn't here any more.")
                .tone(Tone.DIM));
        AppContext.Battery b = state.get(BATTERY);
        boolean rooted = state.get(ROOTED);
        Page page = Ui.page(
            "Settings › " + app.name(),
            Ui.entry(app.name() + " " + app.version())
                .app(app.id())
                .sub(from(app, true)));
        if (app.missing()) page.add(
            Ui.text("Its mod isn't here, so it can't run.")
                .tone(Tone.BAD));
        if (app.slow()) page.add(
            Ui.text("It keeps taking long to run.")
                .tone(Tone.WARN));
        // Only an app that says it uses background may wake the phone, and only then is there a switch for it.
        if (app.uses()
            .contains(Use.BACKGROUND))
            page.add(
                Ui.section(
                    "Background",
                    Ui.toggle("Run in background")
                        .sub("Wakes the phone for its messages and timers")
                        .value(app.background())
                        .on(BACKGROUND)
                        .padded(true)));
        String battery = b == null || b.max() <= 0 ? Words.eu(app.eu()) + " EU"
            : Math.round(app.eu() * 100.0 / b.max()) + "%";
        page.add(Ui.value("Woke today", app.woke() + " times"), Ui.value("Battery today", battery));
        Ui.Section can = Ui.section("It can");
        for (Use use : app.uses()) {
            if (use == Use.STORAGE || use == Use.BACKGROUND) continue;
            // A root use is the phone's owner's to grant only on a rooted phone (docs/app-api.md §7.1).
            Ui.Toggle toggle = Ui.toggle(use.title())
                .value(
                    app.allowed()
                        .contains(use))
                .on(ALLOW, use.word())
                .enabled(rooted || !use.root())
                .padded(true);
            if (use.root() && !rooted && !system(app)) toggle.sub("Needs a rooted phone");
            can.add(toggle);
        }
        if (app.uses()
            .stream()
            .allMatch(use -> use == Use.STORAGE || use == Use.BACKGROUND))
            can.add(
                Ui.text("Nothing beyond its screen")
                    .tone(Tone.DIM));
        page.add(
            can,
            Ui.value("Storage", Words.kb(app.files()) + " of " + Words.kb(app.room()) + " KB"),
            Ui.entry("Log")
                .chevron(true)
                .on(OPEN_LOG));
        // BeCom's own stay (docs/app-api.md §9.1).
        if (!system(app)) page.foot(
            Ui.button("Uninstall")
                .style(Style.DANGER)
                .on(UNINSTALL));
        return page;
    }

    private static Page log(State state) {
        AppContext.AppInfo app = state.get(DETAIL);
        String title = (app == null ? "" : app.name()) + " › Log";
        List<AppContext.LogLine> lines = state.get(LOG);
        if (lines.isEmpty()) return Ui.page(
            title,
            Ui.text("Nothing in its log yet.")
                .tone(Tone.DIM));
        // The newest first.
        List<Ui.Widget<?>> rows = new ArrayList<>();
        for (int i = lines.size() - 1; i >= 0; i--) {
            AppContext.LogLine line = lines.get(i);
            String level = switch (line.level()) {
                case "warn" -> "Warning: ";
                case "error" -> "Error: ";
                default -> "";
            };
            rows.add(
                Ui.text(Words.clock(line.time()) + "  " + level + line.text())
                    .small(true)
                    .tone(logTone(line.level())));
        }
        return Ui.page(
            title,
            Ui.list(rows)
                .rows(10));
    }

    private static Tone logTone(String level) {
        return switch (level) {
            case "debug" -> Tone.DIM;
            case "warn" -> Tone.WARN;
            case "error" -> Tone.BAD;
            default -> Tone.PLAIN;
        };
    }

    // endregion
}
