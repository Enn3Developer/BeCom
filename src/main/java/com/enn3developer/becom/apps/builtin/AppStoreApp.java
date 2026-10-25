package com.enn3developer.becom.apps.builtin;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import com.enn3developer.becom.api.AppContext;
import com.enn3developer.becom.api.Codec;
import com.enn3developer.becom.api.Glyph;
import com.enn3developer.becom.api.Handlers;
import com.enn3developer.becom.api.Key;
import com.enn3developer.becom.api.Manifest;
import com.enn3developer.becom.api.Msg;
import com.enn3developer.becom.api.Page;
import com.enn3developer.becom.api.PhoneApp;
import com.enn3developer.becom.api.State;
import com.enn3developer.becom.api.Style;
import com.enn3developer.becom.api.Sys;
import com.enn3developer.becom.api.Tone;
import com.enn3developer.becom.api.Ui;
import com.enn3developer.becom.api.Use;

/**
 * The App Store (docs/app-api.md §9.1): what the store in reach has, the most installed or the newest first, or what
 * the phone has from it; a search; each app's page, with what it may do, Install or Update, and Report. It's the
 * phone's owner's and their team's: anyone else holding the phone is told so.
 */
final class AppStoreApp implements PhoneApp {

    static final String ID = "becom_store";

    /** A page of the store as the query answered: its apps, which page from 0 of how many, or why there's none. */
    private record Results(List<Sys.StorePage.StoreApp> apps, long page, long pages, long total, String failed) {}

    private static final Codec<Results> RESULTS_CODEC = Codec.object(
        Results::new,
        Codec.field("apps", Codec.list(Sys.StorePage.StoreApp.CODEC), Results::apps),
        Codec.field("page", Codec.LONG, Results::page),
        Codec.field("pages", Codec.LONG, Results::pages),
        Codec.field("total", Codec.LONG, Results::total),
        Codec.field("failed", Codec.STRING, Results::failed));

    private static final Key<String> TAB = Key.of("tab", Codec.STRING, "popular");
    private static final Key<String> TEXT = Key.of("text", Codec.STRING, "");
    private static final Key<Long> PAGE = Key.of("page", Codec.LONG, 0L);
    // The last page the store answered with; nothing till the first answer.
    private static final Key<Results> RESULTS = Key.of("results", RESULTS_CODEC, null);
    // The app coming down to the phone, and how far it is, 0 to 1.
    private static final Key<String> DOWNLOADING = Key.of("downloading", Codec.STRING, "");
    private static final Key<Double> PROGRESS = Key.of("progress", Codec.DOUBLE, 0.0);
    // The app whose page is open; empty for the list.
    private static final Key<String> OPEN = Key.of("open", Codec.STRING, "");
    // Why the holder's last install or report didn't go.
    private static final Key<String> NOTE = Key.of("note", Codec.STRING, "");

    private static final Msg<Void> ASK = Msg.on(ID, "ask");
    private static final Msg<Sys.StorePage> ANSWER = Msg.on(ID, "answer", Sys.STORE_PAGE);
    private static final Msg<String> SEARCH = Msg.on(ID, "search", Codec.STRING);
    private static final Msg<String> PICK_TAB = Msg.on(ID, "tab", Codec.STRING);
    private static final Msg<Long> TURN = Msg.on(ID, "turn", Codec.LONG);
    private static final Msg<String> SHOW = Msg.on(ID, "show", Codec.STRING);
    private static final Msg<String> INSTALL = Msg.on(ID, "install", Codec.STRING);
    private static final Msg<Void> REPORT = Msg.on(ID, "report");
    private static final Msg<Sys.Confirmed> REPORT_SURE = Msg.on(ID, "report_sure", Sys.CONFIRMED);
    private static final Msg<Sys.Done> DONE = Msg.on(ID, "done", Sys.DONE);

    @Override
    public Manifest manifest() {
        return Manifest.builder(ID, "App Store")
            .about("Apps for the phone, from the App Store Mirror in reach.")
            .accent(0x9f2f5a)
            .uses(Use.STORE, Use.APPS)
            .icon("...ff...", "..f..f..", ".ffffff.", ".ffffff.", ".ff..ff.", ".ffffff.", ".ffffff.", "........")
            .build();
    }

    @Override
    public void handlers(Handlers h) {
        h.handle(Sys.APP_OPEN, (ctx, state, msg) -> {
            state.write()
                .set(OPEN, "")
                .set(NOTE, "");
            // The mirror in reach, and what's in the store, change as the holder walks and others publish.
            ctx.timer()
                .every(Duration.ofSeconds(5), ASK, "ask");
            ask(ctx, state);
        });
        h.handle(ASK, (ctx, state, msg) -> ask(ctx, state));
        h.handle(Sys.APPS_CHANGED, (ctx, state, msg) -> ask(ctx, state));
        h.handle(ANSWER, (ctx, state, msg) -> {
            Sys.StorePage answer = msg.data();
            States.keep(
                state,
                RESULTS,
                answer.ok() ? new Results(answer.apps(), answer.page(), answer.pages(), answer.total(), "")
                    : new Results(
                        List.of(),
                        0,
                        1,
                        0,
                        answer.reason()
                            .code()));
            if (answer.ok()) download(state, answer.downloading(), answer.progress());
        });
        h.handle(Sys.STORE_CHANGED, (ctx, state, msg) -> {
            download(
                state,
                msg.data()
                    .downloading(),
                msg.data()
                    .progress());
            // Done coming down: it's installed now, or it isn't.
            if (msg.data()
                .downloading() == null) ask(ctx, state);
        });
        h.handle(SEARCH, (ctx, state, msg) -> {
            state.write()
                .set(TEXT, msg.data())
                .set(PAGE, 0L);
            ask(ctx, state);
        });
        h.handle(PICK_TAB, (ctx, state, msg) -> {
            state.write()
                .set(TAB, msg.data())
                .set(PAGE, 0L);
            ask(ctx, state);
        });
        // The pager counts pages from 1, the store from 0.
        h.handle(TURN, (ctx, state, msg) -> {
            state.write()
                .set(PAGE, Math.max(0, msg.data() - 1));
            ask(ctx, state);
        });
        h.handle(
            SHOW,
            (ctx, state, msg) -> state.write()
                .set(OPEN, msg.data())
                .set(NOTE, ""));
        h.handle(INSTALL, (ctx, state, msg) -> {
            States.keep(state, NOTE, "");
            ctx.store()
                .install(msg.data(), DONE);
        });
        h.handle(REPORT, (ctx, state, msg) -> {
            Sys.StorePage.StoreApp app = open(state);
            if (app != null) ctx.phone()
                .confirm("Report " + app.name() + "?", "The server's operators hear of it.", REPORT_SURE);
        });
        h.handle(
            REPORT_SURE,
            (ctx, state, msg) -> {
                if (msg.data()
                    .ok()
                    && msg.data()
                        .yes())
                    ctx.store()
                        .report(state.get(OPEN), "", DONE);
            });
        h.handle(DONE, (ctx, state, msg) -> {
            if (!msg.data()
                .ok())
                States.keep(
                    state,
                    NOTE,
                    why(
                        msg.data()
                            .reason()
                            .code()));
            ask(ctx, state);
        });
        h.handle(Sys.APP_BACK, (ctx, state, msg) -> {
            if (state.get(OPEN)
                .isEmpty()) return;
            ctx.phone()
                .consume();
            state.write()
                .set(OPEN, "")
                .set(NOTE, "");
        });
    }

    private static void ask(AppContext ctx, State state) {
        ctx.store()
            .query(state.get(TAB), state.get(TEXT), (int) (long) state.get(PAGE), ANSWER);
    }

    private static void download(State state, String id, double progress) {
        States.keep(state, DOWNLOADING, id == null ? "" : id);
        States.keep(state, PROGRESS, id == null ? 0.0 : progress);
    }

    /** The app whose page is open, as the last page has it; null when it's not on it. */
    private static Sys.StorePage.StoreApp open(State state) {
        Results results = state.get(RESULTS);
        if (results == null) return null;
        for (Sys.StorePage.StoreApp app : results.apps()) if (app.id()
            .equals(state.get(OPEN))) return app;
        return null;
    }

    /** Why the store said no, in a line. */
    private static String why(String reason) {
        return switch (reason) {
            case "busy" -> "Another app is downloading.";
            case "no_mirror" -> "No App Store Mirror in reach.";
            case "no_such_app" -> "That app isn't in the store any more.";
            case "refused" -> "You reported it already.";
            case "denied" -> "The App Store is its owner's and their team's.";
            default -> "The store said no (" + reason + ").";
        };
    }

    // region The pages

    @Override
    public Page view(State state) {
        Results results = state.get(RESULTS);
        if (results == null) return Ui.page("App Store");
        if (!results.failed()
            .isEmpty())
            return Ui.page(
                "App Store",
                Ui.text(why(results.failed()))
                    .tone(Tone.DIM));
        if (!state.get(OPEN)
            .isEmpty()) return app(state, open(state));
        return list(state, results);
    }

    private static Page list(State state, Results results) {
        String tab = state.get(TAB);
        String text = state.get(TEXT);
        Page page = Ui.page(
            "App Store",
            Ui.search()
                .value(text)
                .hint("Search apps")
                .on(SEARCH),
            Ui.tabs(Ui.option("popular", "Popular"), Ui.option("new", "New"), Ui.option("installed", "Installed"))
                .value(tab)
                .on(PICK_TAB));
        note(page, state);
        if (results.apps()
            .isEmpty())
            return page.add(
                Ui.text(
                    !text.isEmpty() ? "No app matches."
                        : tab.equals("installed") ? "Nothing on the phone is from the store."
                            : "Nothing published yet.")
                    .tone(Tone.DIM));
        String downloading = state.get(DOWNLOADING);
        List<Ui.Widget<?>> rows = new ArrayList<>();
        for (Sys.StorePage.StoreApp app : results.apps()) {
            Ui.Entry row = Ui.entry(app.name())
                .key(app.id())
                .app(app.id())
                .inline(app.author())
                .sub(app.about())
                .on(SHOW, app.id());
            // How far it's come down, whether the phone has it and as it's now, or the round button to get it.
            if (app.id()
                .equals(downloading)) row.badge(Math.round(state.get(PROGRESS) * 100) + "%", Tone.INFO);
            else if (app.installed()
                .equals(app.version())) row.badge("Installed", Tone.DIM);
            else if (!app.installed()
                .isEmpty()) row.badge("Update", Tone.WARN);
            else row.action(Glyph.ADD, INSTALL, app.id());
            rows.add(row);
        }
        page.add(Ui.list(rows));
        if (results.pages() > 1) page.foot(
            Ui.pager(results.pages())
                .page(results.page() + 1)
                .on(TURN));
        return page;
    }

    private static void note(Page page, State state) {
        String note = state.get(NOTE);
        if (!note.isEmpty()) page.add(
            Ui.text(note)
                .tone(Tone.WARN));
    }

    private static Page app(State state, Sys.StorePage.StoreApp app) {
        if (app == null) return Ui.page(
            "App Store",
            Ui.text("That app isn't on this page any more.")
                .tone(Tone.DIM));
        Page page = Ui.page(
            "App Store",
            Ui.row(
                Ui.appicon(app.id())
                    .size(Ui.IconSize.LARGE),
                Ui.column(
                    Ui.heading(app.name()),
                    Ui.text("by " + app.author() + " · " + app.version() + " · " + app.installs() + " installs")
                        .small(true)
                        .tone(Tone.DIM))),
            install(state, app));
        note(page, state);
        if (!app.about()
            .isEmpty()) page.add(Ui.text(app.about()));
        Ui.Section can = Ui.section("It can");
        for (Use use : app.uses()) can.add(Ui.text(Words.useInFull(use)));
        // What it can't, of what a holder would most want to know.
        List<String> cannot = new ArrayList<>();
        if (!app.uses()
            .contains(Use.CAMERA)) cannot.add("no camera");
        if (!app.uses()
            .contains(Use.CALL)) cannot.add("no calls");
        if (!cannot.isEmpty()) {
            String none = String.join(", ", cannot);
            can.add(
                Ui.text(Character.toUpperCase(none.charAt(0)) + none.substring(1))
                    .tone(Tone.DIM));
        }
        String updated = app.days() <= 0 ? "Updated today." : "Updated " + app.days() + " days ago.";
        String who = app.mod() ? "A mod's app, which comes with " + app.author() + "."
            : app.team() ? "Only its author's team sees it." : "Public.";
        page.add(
            can,
            Ui.section(
                "About",
                Ui.text(updated + " " + who)
                    .small(true)
                    .tone(Tone.DIM)));
        page.foot(
            app.reported() ? Ui.text("Reported")
                .tone(Tone.DIM)
                .align(Ui.Align.RIGHT)
                : Ui.button("Report this app")
                    .style(Style.FLAT)
                    .on(REPORT));
        return page;
    }

    /** Install, Update or Installed, with the app's size; filling up as it comes down. */
    private static Ui.Button install(State state, Sys.StorePage.StoreApp app) {
        String downloading = state.get(DOWNLOADING);
        String size = Math.max(1, Words.kb(app.size())) + " KB";
        if (app.id()
            .equals(downloading)) {
            double progress = state.get(PROGRESS);
            return Ui.button(Math.round(progress * 100) + "%")
                .progress(progress)
                .style(Style.GO)
                .on(INSTALL, app.id())
                .enabled(false);
        }
        if (app.installed()
            .equals(app.version()))
            return Ui.button("Installed")
                .on(INSTALL, app.id())
                .enabled(false);
        boolean update = !app.installed()
            .isEmpty();
        // One download at a time: the others wait for it.
        return Ui.button((update ? "Update, " : "Install, ") + size)
            .style(update ? Style.WARN : Style.GO)
            .on(INSTALL, app.id())
            .enabled(downloading.isEmpty());
    }

    // endregion
}
