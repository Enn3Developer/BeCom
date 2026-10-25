package com.enn3developer.becom.logic.app.java;

import com.enn3developer.becom.api.AppContext;
import com.enn3developer.becom.api.Codec;
import com.enn3developer.becom.api.Handlers;
import com.enn3developer.becom.api.Key;
import com.enn3developer.becom.api.Manifest;
import com.enn3developer.becom.api.Msg;
import com.enn3developer.becom.api.Page;
import com.enn3developer.becom.api.PhoneApp;
import com.enn3developer.becom.api.Result;
import com.enn3developer.becom.api.State;
import com.enn3developer.becom.api.Style;
import com.enn3developer.becom.api.Sys;
import com.enn3developer.becom.api.Ui;
import com.enn3developer.becom.api.Use;

/**
 * The conformance suite's app (docs/app-api.md §14.2, step 4), as src/test/lua/conformance/parity.lua has it in Lua:
 * the same handlers and the same page, so the same rounds must give the same outboxes.
 */
final class ParityApp implements PhoneApp {

    static final String ID = "examplemod_parity";

    static final Key<Long> COUNT = Key.of("count", Codec.LONG, 0L);
    static final Key<String> NAME = Key.of("name", Codec.STRING, "");
    static final Key<String> START = Key.of("start", Codec.STRING, "");

    static final Msg<Void> ADD = Msg.on(ID, "add");
    static final Msg<Void> ASK = Msg.on(ID, "ask");
    static final Msg<Sys.Confirmed> RESET = Msg.on(ID, "reset", Sys.CONFIRMED);
    static final Msg<String> RENAME = Msg.on(ID, "rename", Codec.STRING);
    static final Msg<Void> BOOM = Msg.on(ID, "boom");
    static final Msg<String> NAMED = Msg.remote(ID, "name", Codec.STRING);
    static final Msg<Void> STOCK = Msg.on(ID, "stock");
    static final Msg<Sys.MeItems> STOCKED = Msg.on(ID, "stocked", Sys.ME_ITEMS);
    static final Msg<Sys.MeFound> FOUND = Msg.on(ID, "found", Sys.ME_FOUND);
    static final Msg<Sys.MeStatus> STATUS = Msg.on(ID, "status", Sys.ME_STATUS);
    static final Msg<Sys.MePlanned> PLANNED = Msg.on(ID, "planned", Sys.ME_PLANNED);
    static final Msg<Sys.MeCrafting> CRAFTING = Msg.on(ID, "crafting", Sys.ME_CRAFTING);
    static final Msg<Sys.MeJobs> JOBS = Msg.on(ID, "jobs", Sys.ME_JOBS);
    static final Msg<Sys.MeWatched> LOW = Msg.on(ID, "low", Sys.ME_WATCHED);
    static final Msg<Void> WATCHES = Msg.on(ID, "watches");

    @Override
    public Manifest manifest() {
        return Manifest.builder(ID, "Parity")
            .uses(Use.NOTIFY, Use.NET, Use.ME)
            .build();
    }

    @Override
    public void handlers(Handlers h) {
        h.handle(
            Sys.APP_START,
            (ctx, state, msg) -> state.write()
                .set(
                    START,
                    msg.data()
                        .reason()));
        h.handle(ADD, (ctx, state, msg) -> {
            long count = state.get(COUNT) + 1;
            state.write()
                .set(COUNT, count);
            ctx.log()
                .info("count {}", count);
            ctx.phone()
                .notify("count", "Count", String.valueOf(count));
        });
        h.handle(
            ASK,
            (ctx, state, msg) -> ctx.phone()
                .confirm("Reset?", "The count goes.", RESET));
        h.handle(
            RESET,
            (ctx, state, msg) -> {
                if (msg.data()
                    .yes())
                    state.write()
                        .set(COUNT, 0L);
            });
        h.handle(
            RENAME,
            (ctx, state, msg) -> state.write()
                .set(NAME, msg.data()));
        h.handle(BOOM, (ctx, state, msg) -> { throw new IllegalStateException("boom"); });
        h.handle(
            NAMED,
            (ctx, state, msg) -> state.write()
                .set(NAME, msg.data()));
        h.handle(STOCK, (ctx, state, msg) -> {
            AppContext.Me me = ctx.me();
            Result<String> online = me.online();
            ctx.log()
                .info(
                    "me {} {}",
                    online.isOk(),
                    online.isOk() ? online.value()
                        : online.reason()
                            .code());
            me.items(
                AppContext.Me.Query.ALL.kind("item")
                    .search("iron")
                    .sort("name")
                    .perPage(8),
                STOCKED);
            me.find("minecraft:iron_ingot", FOUND);
            me.status(STATUS);
            me.plan("minecraft:stick", 4, PLANNED);
            me.craft("p1", CRAFTING);
            me.jobs(JOBS);
            me.cancel("j1");
            me.watch("minecraft:iron_ingot", AppContext.Me.Limit.below(64), LOW, "iron");
            me.unwatch("iron");
        });
        h.handle(STOCKED, (ctx, state, msg) -> {
            AppContext.Me.Entry first = msg.data()
                .items()
                .get(0);
            ctx.log()
                .info(
                    "stocked {} {} {}",
                    msg.data()
                        .total(),
                    first.name(),
                    first.amount());
        });
        h.handle(
            FOUND,
            (ctx, state, msg) -> ctx.log()
                .info(
                    "found {} {}",
                    msg.data()
                        .entry()
                        .key(),
                    msg.data()
                        .entry()
                        .amount()));
        h.handle(STATUS, (ctx, state, msg) -> {
            Sys.MeStatus s = msg.data();
            ctx.log()
                .info(
                    "status {} {} {} {}",
                    s.network(),
                    s.power()
                        .stored(),
                    s.storage()
                        .items()
                        .bytesUsed(),
                    s.cpus()
                        .get(0)
                        .coProcessors());
        });
        h.handle(PLANNED, (ctx, state, msg) -> {
            AppContext.Me.Plan plan = msg.data()
                .plan();
            AppContext.Me.Amount missing = plan.missing()
                .get(0);
            ctx.log()
                .info(
                    "planned {} {} {} {}",
                    plan.id(),
                    plan.bytes(),
                    missing.entry()
                        .name(),
                    missing.amount());
        });
        h.handle(
            CRAFTING,
            (ctx, state, msg) -> ctx.log()
                .info(
                    "crafting {} {}",
                    msg.data()
                        .ok(),
                    msg.data()
                        .reason()
                        .code()));
        h.handle(
            JOBS,
            (ctx, state, msg) -> ctx.log()
                .info(
                    "jobs {} {}",
                    msg.data()
                        .jobs()
                        .size(),
                    msg.data()
                        .jobs()
                        .get(0)
                        .progress()));
        h.handle(
            LOW,
            (ctx, state, msg) -> ctx.log()
                .info(
                    "low {} {}",
                    msg.data()
                        .entry()
                        .name(),
                    msg.data()
                        .entry()
                        .amount()));
        h.handle(WATCHES, (ctx, state, msg) -> {
            AppContext.Me me = ctx.me();
            me.watch("minecraft:iron_ingot", AppContext.Me.Limit.below(64), LOW, "iron");
            me.watch("minecraft:iron_ingot", AppContext.Me.Limit.above(999), LOW, "iron");
            me.watch("fluid:water", AppContext.Me.Limit.below(1000), LOW);
            me.watch("minecraft:dirt", AppContext.Me.Limit.below(1), LOW, "dirt");
        });
    }

    @Override
    public Page view(State state) {
        return Ui.page(
            "Parity",
            Ui.value("Count", state.get(COUNT)),
            Ui.value("Name", state.get(NAME)),
            Ui.value("Start", state.get(START)),
            Ui.row(
                Ui.button("Add")
                    .on(ADD)
                    .style(Style.GO),
                Ui.button("Reset")
                    .on(ASK)
                    .style(Style.DANGER)),
            Ui.input()
                .value(state.get(NAME))
                .hint("Name")
                .on(RENAME));
    }
}
