package com.enn3developer.becom.logic.app.java;

import com.enn3developer.becom.api.Codec;
import com.enn3developer.becom.api.Handlers;
import com.enn3developer.becom.api.Key;
import com.enn3developer.becom.api.Manifest;
import com.enn3developer.becom.api.Msg;
import com.enn3developer.becom.api.Page;
import com.enn3developer.becom.api.PhoneApp;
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

    @Override
    public Manifest manifest() {
        return Manifest.builder(ID, "Parity")
            .uses(Use.NOTIFY, Use.NET)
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
