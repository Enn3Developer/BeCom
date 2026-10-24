package com.enn3developer.becom.logic.app.java;

import com.enn3developer.becom.api.AppContext;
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

/** docs/app-api.md §13.2, as written. */
public final class NotesApp implements PhoneApp {

    static final String ID = "examplemod_notes";

    static final Key<String> NOTE = Key.of("note", Codec.STRING, "");
    static final Key<Long> COUNT = Key.of("count", Codec.LONG, 0L);

    static final Msg<String> EDIT = Msg.on(ID, "edit", Codec.STRING);
    static final Msg<Void> ADD = Msg.on(ID, "add");
    static final Msg<Void> ASK_CLEAR = Msg.on(ID, "ask_clear");
    static final Msg<Sys.Confirmed> CLEAR = Msg.on(ID, "clear", Sys.CONFIRMED);
    static final Msg<String> SET = Msg.remote(ID, "set", Codec.STRING);

    @Override
    public Manifest manifest() {
        return Manifest.builder(ID, "Notes")
            .version("2.0")
            .uses(Use.STORAGE, Use.NOTIFY, Use.NET)
            .build();
    }

    @Override
    public void handlers(Handlers h) {
        h.handle(
            Sys.APP_START,
            (ctx, state, msg) -> ctx.storage()
                .read("state")
                .ifOk(
                    saved -> state.write()
                        .load(saved)));
        h.handle(EDIT, (ctx, state, msg) -> {
            state.write()
                .set(NOTE, msg.data());
            save(ctx, state);
        });
        h.handle(ADD, (ctx, state, msg) -> {
            state.write()
                .update(COUNT, n -> n + 1);
            save(ctx, state);
        });
        h.handle(
            ASK_CLEAR,
            (ctx, state, msg) -> ctx.phone()
                .confirm("Clear?", "The note and the counter go.", CLEAR));
        h.handle(CLEAR, (ctx, state, msg) -> {
            if (!msg.data()
                .yes()) return; // "no": no write(), no view
            state.write()
                .set(NOTE, "")
                .set(COUNT, 0L);
            save(ctx, state);
        });
        h.handle(SET, (ctx, state, msg) -> { // over the network: needs `net`
            state.write()
                .set(NOTE, msg.data());
            save(ctx, state);
            ctx.phone()
                .notify(
                    "note",
                    "Note from " + msg.from()
                        .number(),
                    msg.data());
        });
    }

    @Override
    public Page view(State state) {
        return Ui.page(
            "Notes",
            Ui.input()
                .value(state.get(NOTE))
                .hint("Write a note")
                .on(EDIT),
            Ui.value("Counter", state.get(COUNT)),
            Ui.row(
                Ui.button("Add one")
                    .on(ADD)
                    .style(Style.GO),
                Ui.button("Clear")
                    .on(ASK_CLEAR)
                    .style(Style.DANGER)));
    }

    private static void save(AppContext ctx, State state) {
        ctx.storage()
            .write("state", state.asValue());
    }
}
