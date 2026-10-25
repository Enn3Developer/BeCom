package com.enn3developer.becom.apps.builtin;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.enn3developer.becom.api.AppContext;
import com.enn3developer.becom.api.Codec;
import com.enn3developer.becom.api.Glyph;
import com.enn3developer.becom.api.Handlers;
import com.enn3developer.becom.api.Key;
import com.enn3developer.becom.api.Manifest;
import com.enn3developer.becom.api.Msg;
import com.enn3developer.becom.api.Page;
import com.enn3developer.becom.api.PhoneApp;
import com.enn3developer.becom.api.Result;
import com.enn3developer.becom.api.State;
import com.enn3developer.becom.api.Sys;
import com.enn3developer.becom.api.Tone;
import com.enn3developer.becom.api.Ui;
import com.enn3developer.becom.api.Use;

/**
 * Recent (docs/app-api.md §9.1): the phone's calls, newest first, five to a page, each one to call back, by video or
 * not, or to block whoever was on it. Its missed calls are its notifications: one for each it hasn't been opened since,
 * keyed by the call's time, so they're the badge on its tile and the cards on the home screen. Opening it sees them.
 */
final class RecentApp implements PhoneApp {

    static final String ID = "becom_recent";

    private static final Key<List<AppContext.CallRecord>> CALLS = Key
        .of("calls", Codec.list(AppContext.CallRecord.CODEC), List.of());
    // The history is its owner's and their team's: anyone else holding the phone sees none of it.
    private static final Key<Boolean> DENIED = Key.of("denied", Codec.BOOL, false);
    // The wall clock as the page last looked, for how long ago each call was.
    private static final Key<Long> NOW = Key.of("now", Codec.LONG, 0L);

    private static final Msg<Long> DIAL = Msg.on(ID, "dial", Codec.LONG);
    private static final Msg<Long> VIDEO = Msg.on(ID, "video", Codec.LONG);
    private static final Msg<String> BLOCK = Msg.on(ID, "block", Codec.STRING);
    private static final Msg<Void> MINUTE = Msg.on(ID, "minute");

    @Override
    public Manifest manifest() {
        return Manifest.builder(ID, "Recent")
            .about("The calls the phone made, took and missed.")
            .accent(0xb8761c)
            .uses(Use.HISTORY, Use.CALLS, Use.SETTINGS, Use.NOTIFY, Use.BACKGROUND)
            .icon("........", "..ffff..", ".f..f.f.", ".f..f.f.", ".f..fff.", ".f....f.", "..ffff..", "........")
            .build();
    }

    @Override
    public void handlers(Handlers h) {
        // Started by opening it, it's seeing its missed calls: there's nothing to tell of them.
        h.handle(
            Sys.APP_START,
            (ctx, state, msg) -> read(
                ctx,
                state,
                !ctx.phone()
                    .foreground()));
        h.handle(Sys.APP_OPEN, (ctx, state, msg) -> {
            ctx.history()
                .seen();
            ctx.timer()
                .every(Duration.ofMinutes(1), MINUTE, "minute");
            read(ctx, state, false);
        });
        h.handle(Sys.HISTORY_CHANGED, (ctx, state, msg) -> read(ctx, state, true));
        h.handle(
            MINUTE,
            (ctx, state, msg) -> state.write()
                .set(NOW, System.currentTimeMillis()));
        h.handle(
            DIAL,
            (ctx, state, msg) -> ctx.calls()
                .dial((int) (long) msg.data(), false));
        h.handle(
            VIDEO,
            (ctx, state, msg) -> ctx.calls()
                .dial((int) (long) msg.data(), true));
        h.handle(
            BLOCK,
            (ctx, state, msg) -> ctx.settings()
                .block(msg.data()));
    }

    /** Reads the history again; {@code tell} has its missed calls' notifications follow it. */
    private static void read(AppContext ctx, State state, boolean tell) {
        Result<List<AppContext.CallRecord>> history = ctx.history()
            .list();
        state.write()
            .set(NOW, System.currentTimeMillis())
            .set(DENIED, !history.isOk())
            .set(CALLS, history.orElse(List.of()));
        if (tell && history.isOk()) tell(ctx, history.value());
    }

    /**
     * Its notifications are its unseen missed calls: one for each that has none yet, posted oldest first so the
     * newest is the newest card; and none for a call seen since.
     */
    private static void tell(AppContext ctx, List<AppContext.CallRecord> calls) {
        Set<String> unseen = new HashSet<>();
        for (AppContext.CallRecord call : calls) if (call.unseen()) unseen.add(key(call));
        Set<String> posted = new HashSet<>();
        for (AppContext.Notice notice : ctx.phone()
            .notices()) {
            if (unseen.contains(notice.key())) posted.add(notice.key());
            else ctx.phone()
                .clear(notice.key());
        }
        for (int i = calls.size() - 1; i >= 0; i--) {
            AppContext.CallRecord call = calls.get(i);
            if (call.unseen() && !posted.contains(key(call))) ctx.phone()
                .notify(key(call), "Missed call", name(call) + ", " + Words.number(call.number()));
        }
    }

    private static String key(AppContext.CallRecord call) {
        return "missed." + call.time();
    }

    private static String name(AppContext.CallRecord call) {
        return call.name()
            .isEmpty() ? Words.number(call.number()) : call.name();
    }

    @Override
    public Page view(State state) {
        if (state.get(DENIED)) return Ui.page(
            "Recent",
            Ui.text("The phone's calls are for its owner and their team.")
                .tone(Tone.DIM));
        List<AppContext.CallRecord> calls = state.get(CALLS);
        if (calls.isEmpty()) return Ui.page(
            "Recent",
            Ui.text("No calls yet.")
                .tone(Tone.DIM));
        long now = state.get(NOW);
        List<Ui.Widget<?>> rows = new ArrayList<>();
        Set<String> keys = new HashSet<>();
        for (AppContext.CallRecord call : calls) {
            String name = name(call);
            long number = call.number();
            // A row is the call: when, and with whom. Two of one moment with one phone are told apart in order.
            String key = call.time() + "." + number;
            while (!keys.add(key)) key += "'";
            List<Ui.MenuItem> menu = new ArrayList<>();
            menu.add(Ui.menuItem("Call " + name, DIAL, number));
            menu.add(Ui.menuItem("Video call", VIDEO, number));
            if (call.player() != null) menu.add(
                Ui.menuItem("Block", BLOCK, call.player())
                    .tone(Tone.BAD));
            Ui.Entry row = Ui.entry(name)
                .key(key)
                .sub(Words.call(call.direction(), now - call.time()))
                .subTone("missed".equals(call.direction()) ? Tone.BAD : Tone.DIM)
                .action(Glyph.PHONE, DIAL, number)
                .menu(menu.toArray(new Ui.MenuItem[0]));
            if (!call.name()
                .isEmpty()) row.inline(Words.number(call.number()));
            if (Words.player(name)) row.player(name);
            else row.glyph(Glyph.PHONE);
            rows.add(row);
        }
        return Ui.page(
            "Recent",
            Ui.list(rows)
                .rows(5)
                .paged(true));
    }
}
