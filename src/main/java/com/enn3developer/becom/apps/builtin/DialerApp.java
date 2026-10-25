package com.enn3developer.becom.apps.builtin;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.enn3developer.becom.api.AppContext;
import com.enn3developer.becom.api.Codec;
import com.enn3developer.becom.api.Glyph;
import com.enn3developer.becom.api.Handlers;
import com.enn3developer.becom.api.Hud;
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
 * Phone (docs/app-api.md §9.1, §9.3): the call app of an unrooted phone. The keypad, the incoming call with Answer and
 * Decline, the call with its people, cameras, Add and Hang up, and the picker of whom to add; on the HUD, the ring
 * notice with the holder's own keys, under the video window. The Phone key answers, declines with sneak, and hangs up.
 */
final class DialerApp implements PhoneApp {

    static final String ID = BuiltIns.DIALER;

    // LWJGL's key codes, as app.key has them: Backspace, Enter and the keypad's Enter.
    private static final int BACKSPACE = 14;
    private static final int ENTER = 28;
    private static final int KEYPAD_ENTER = 156;

    private static final Key<String> TYPED = Key.of("typed", Codec.STRING, "");
    // How many digits a number has, as the phone's limits say.
    private static final Key<Long> DIGITS = Key.of("digits", Codec.LONG, 6L);
    // The call, as calls.current() last said; nothing while there's none.
    private static final Key<AppContext.CurrentCall> CALL = Key.of("call", AppContext.CurrentCall.CODEC, null);
    private static final Key<List<AppContext.Contact>> CONTACTS = Key
        .of("contacts", Codec.list(AppContext.Contact.CODEC), List.of());
    // Choosing whom to add to the call.
    private static final Key<Boolean> ADDING = Key.of("adding", Codec.BOOL, false);
    // Why the last call didn't go out.
    private static final Key<String> NOTE = Key.of("note", Codec.STRING, "");

    private static final Msg<String> DIGIT = Msg.on(ID, "digit", Codec.STRING);
    private static final Msg<Void> DELETE = Msg.on(ID, "delete");
    private static final Msg<Long> FILL = Msg.on(ID, "fill", Codec.LONG);
    private static final Msg<Void> DIAL = Msg.on(ID, "dial");
    private static final Msg<Void> ANSWER = Msg.on(ID, "answer");
    private static final Msg<Void> DECLINE = Msg.on(ID, "decline");
    private static final Msg<Void> HANG_UP = Msg.on(ID, "hang_up");
    private static final Msg<Void> CAMERA = Msg.on(ID, "camera");
    private static final Msg<Void> REAR = Msg.on(ID, "rear");
    private static final Msg<Void> ADD = Msg.on(ID, "add");
    private static final Msg<Long> ADD_NUMBER = Msg.on(ID, "add_number", Codec.LONG);
    private static final Msg<Sys.Done> DIALLED = Msg.on(ID, "dialled", Sys.DONE);

    @Override
    public Manifest manifest() {
        return Manifest.builder(ID, "Phone")
            .about("Calls: the keypad, the call, and its notice on your HUD.")
            .accent(0x2f8a3a)
            .uses(Use.CALLS, Use.CONTACTS, Use.HUD)
            .icon("........", ".ff.....", ".ff.....", ".f......", ".f......", "..f..ff.", "...ffff.", "........")
            .build();
    }

    @Override
    public void handlers(Handlers h) {
        h.handle(Sys.APP_START, (ctx, state, msg) -> read(ctx, state));
        h.handle(Sys.APP_OPEN, (ctx, state, msg) -> {
            States.keep(state, ADDING, false);
            read(ctx, state);
        });
        h.handle(Sys.CALLS_INCOMING, (ctx, state, msg) -> read(ctx, state));
        h.handle(Sys.CALLS_CHANGED, (ctx, state, msg) -> read(ctx, state));
        h.handle(Sys.CONTACTS_CHANGED, (ctx, state, msg) -> read(ctx, state));
        h.handle(Sys.CALLS_KEY, (ctx, state, msg) -> {
            AppContext.CurrentCall call = state.get(CALL);
            if (call == null) return;
            if (!ringing(call)) ctx.calls()
                .hangUp();
            else if (msg.data()
                .sneak())
                ctx.calls()
                    .decline();
            else ctx.calls()
                .answer();
        });
        h.handle(Sys.APP_KEY, (ctx, state, msg) -> {
            if (state.get(CALL) != null) return;
            Sys.AppKey key = msg.data();
            String c = key.character();
            if (c.length() == 1 && Character.isDigit(c.charAt(0))) type(state, c);
            else if (key.code() == BACKSPACE) delete(state);
            else if (key.code() == ENTER || key.code() == KEYPAD_ENTER) dial(ctx, state);
        });
        h.handle(Sys.APP_BACK, (ctx, state, msg) -> {
            AppContext.CurrentCall call = state.get(CALL);
            // A ringing call keeps the phone on it; the picker goes back to the call.
            if (call != null && ringing(call)) ctx.phone()
                .consume();
            else if (state.get(ADDING)) {
                ctx.phone()
                    .consume();
                state.write()
                    .set(ADDING, false);
            }
        });
        h.handle(DIGIT, (ctx, state, msg) -> type(state, msg.data()));
        h.handle(DELETE, (ctx, state, msg) -> delete(state));
        h.handle(
            FILL,
            (ctx, state, msg) -> state.write()
                .set(TYPED, String.valueOf(msg.data())));
        h.handle(DIAL, (ctx, state, msg) -> dial(ctx, state));
        h.handle(
            ANSWER,
            (ctx, state, msg) -> ctx.calls()
                .answer());
        h.handle(
            DECLINE,
            (ctx, state, msg) -> ctx.calls()
                .decline());
        h.handle(
            HANG_UP,
            (ctx, state, msg) -> ctx.calls()
                .hangUp());
        h.handle(CAMERA, (ctx, state, msg) -> {
            AppContext.Video v = video(state);
            if (v != null) ctx.calls()
                .cameras(!v.front(), v.rear());
        });
        h.handle(REAR, (ctx, state, msg) -> {
            AppContext.Video v = video(state);
            if (v != null) ctx.calls()
                .cameras(v.front(), !v.rear());
        });
        h.handle(
            ADD,
            (ctx, state, msg) -> state.write()
                .set(ADDING, true));
        h.handle(ADD_NUMBER, (ctx, state, msg) -> {
            state.write()
                .set(ADDING, false);
            ctx.calls()
                .add((int) (long) msg.data(), DIALLED);
        });
        h.handle(DIALLED, (ctx, state, msg) -> {
            if (!msg.data()
                .ok())
                States.keep(
                    state,
                    NOTE,
                    why(
                        msg.data()
                            .reason()
                            .code()));
            read(ctx, state);
        });
    }

    private static void read(AppContext ctx, State state) {
        AppContext.CurrentCall call = ctx.calls()
            .current()
            .orElse(null);
        States.keep(state, CALL, call);
        if (call == null) States.keep(state, ADDING, false);
        States.keep(
            state,
            CONTACTS,
            ctx.contacts()
                .list()
                .orElse(List.of()));
        States.keep(
            state,
            DIGITS,
            (long) ctx.phone()
                .limits()
                .digits());
    }

    private static boolean ringing(AppContext.CurrentCall call) {
        return call.state()
            .equals("ringing_in");
    }

    private static AppContext.Video video(State state) {
        AppContext.CurrentCall call = state.get(CALL);
        return call == null ? null : call.video();
    }

    private static void type(State state, String digit) {
        String typed = state.get(TYPED);
        if (typed.length() < state.get(DIGITS)) state.write()
            .set(TYPED, typed + digit)
            .set(NOTE, "");
    }

    private static void delete(State state) {
        String typed = state.get(TYPED);
        if (!typed.isEmpty()) state.write()
            .set(TYPED, typed.substring(0, typed.length() - 1));
    }

    private static void dial(AppContext ctx, State state) {
        String typed = state.get(TYPED);
        if (typed.isEmpty()) return;
        state.write()
            .set(TYPED, "")
            .set(NOTE, "");
        ctx.calls()
            .dial(Integer.parseInt(typed), false, DIALLED);
    }

    /** Why a call didn't go out, in a line. */
    private static String why(String reason) {
        return switch (reason) {
            case "busy" -> "Busy.";
            case "invalid" -> "That isn't a phone's number.";
            case "in_call" -> "Already in a call.";
            case "unreachable" -> "Unreachable.";
            default -> "The call didn't go (" + reason + ").";
        };
    }

    // region The pages

    @Override
    public Page view(State state) {
        AppContext.CurrentCall call = state.get(CALL);
        if (call == null) return keypad(state);
        if (ringing(call)) return incoming(call);
        if (state.get(ADDING)) return adding(state, call);
        return call(call);
    }

    /** The first contact whose number starts with what's typed. */
    private static AppContext.Contact matching(State state) {
        String typed = state.get(TYPED);
        if (typed.isEmpty()) return null;
        for (AppContext.Contact contact : state.get(CONTACTS)) if (String.valueOf(contact.number())
            .startsWith(typed)) return contact;
        return null;
    }

    private static Page keypad(State state) {
        Page page = Ui.page(
            "Phone",
            Ui.display(state.get(TYPED))
                .cursor(true));
        AppContext.Contact match = matching(state);
        if (match != null) page.add(
            Ui.link(match.name() + ", " + Words.number(match.number()))
                .on(FILL, (long) match.number()));
        String note = state.get(NOTE);
        if (!note.isEmpty()) page.add(
            Ui.text(note)
                .tone(Tone.WARN)
                .align(Ui.Align.CENTER));
        Ui.Grid keys = Ui.grid()
            .columns(3);
        for (int digit = 1; digit <= 9; digit++) keys.add(key(String.valueOf(digit)));
        keys.add(
            Ui.space(),
            key("0"),
            Ui.button("DEL")
                .style(Style.KEY)
                .on(DELETE));
        return page.add(keys)
            .foot(
                Ui.button("Call")
                    .style(Style.GO)
                    .on(DIAL));
    }

    private static Ui.Button key(String digit) {
        return Ui.button(digit)
            .style(Style.KEY)
            .on(DIGIT, digit);
    }

    private static Page incoming(AppContext.CurrentCall call) {
        AppContext.Party caller = call.other();
        String name = caller == null ? "Someone" : caller.name();
        Page page = Ui.page(
            Ui.text("Incoming call")
                .tone(Tone.GOOD)
                .align(Ui.Align.CENTER))
            .bar(false)
            .tone(Tone.GOOD);
        if (Words.player(name)) page.add(Ui.face(name));
        page.add(Ui.big(name));
        if (caller != null) page.add(
            Ui.text(Words.number(caller.number()))
                .tone(Tone.DIM)
                .align(Ui.Align.CENTER));
        return page.foot(
            Ui.row(
                Ui.control(Glyph.CROSS)
                    .text("Decline")
                    .style(Style.DANGER)
                    .large(true)
                    .keys("Shift", "N")
                    .on(DECLINE),
                Ui.control(Glyph.PHONE)
                    .text("Answer")
                    .style(Style.GO)
                    .large(true)
                    .keys("N")
                    .on(ANSWER)));
    }

    private static Page call(AppContext.CurrentCall call) {
        AppContext.Video v = call.video();
        boolean video = v.call() && v.capable();
        Page page = Ui.page()
            .bar(false);
        if (video) page.add(Ui.video());
        if (call.members()
            .isEmpty())
            page.add(
                Ui.text(
                    call.state()
                        .equals("ringing_out") ? "Calling…" : "Nobody else is in the call.")
                    .tone(Tone.DIM));
        // Everyone in it with their bars; one still ringing has none lit yet.
        for (AppContext.Member member : call.members()) {
            Ui.Entry row = Ui.entry(member.name())
                .bars(member.ringing() ? 0 : member.level());
            if (member.ringing()) row.badge("ringing", Tone.WARN);
            page.add(row);
        }
        List<Ui.Widget<?>> controls = new ArrayList<>();
        if (video) {
            controls.add(
                Ui.control(Glyph.CAMERA)
                    .text("Camera")
                    .value(v.front())
                    .on(CAMERA));
            // Rear is a switch like Camera: the server takes it in any call, and it streams once the call can carry it.
            controls.add(
                Ui.control(Glyph.REAR)
                    .text("Rear")
                    .value(v.rear())
                    .on(REAR));
        }
        controls.add(
            Ui.control(Glyph.ADD)
                .text("Add")
                .on(ADD)
                .enabled(
                    call.state()
                        .equals("connected")));
        controls.add(
            Ui.control(Glyph.CROSS)
                .text("Hang up")
                .style(Style.DANGER)
                .on(HANG_UP));
        return page.foot(Ui.row(controls.toArray(new Ui.Widget<?>[0])));
    }

    private static Page adding(State state, AppContext.CurrentCall call) {
        Set<Integer> in = new HashSet<>();
        for (AppContext.Member member : call.members()) in.add(member.number());
        List<Ui.Widget<?>> rows = new ArrayList<>();
        for (AppContext.Contact contact : state.get(CONTACTS)) {
            if (in.contains(contact.number())) continue;
            Ui.Entry row = Ui.entry(contact.name())
                .key(String.valueOf(contact.number()))
                .inline(Words.number(contact.number()))
                .action(Glyph.ADD, ADD_NUMBER, (long) contact.number());
            if ("telephone".equals(contact.kind())) row.chip("TEL");
            else if (Words.player(contact.name())) row.player(contact.name());
            else row.glyph(Glyph.PHONE);
            rows.add(row);
        }
        if (rows.isEmpty()) return Ui.page(
            "Add who?",
            Ui.text("Nobody else is in reach.")
                .tone(Tone.DIM));
        return Ui.page(
            "Add who?",
            Ui.list(rows)
                .rows(5)
                .paged(true));
    }

    // endregion

    // region The HUD

    @Override
    public Hud hud(State state) {
        AppContext.CurrentCall call = state.get(CALL);
        if (call == null) return Hud.NONE;
        List<Ui.Panel> panels = new ArrayList<>();
        // The video window first, in the corner: the ring notice stacks under it.
        AppContext.Video v = call.video();
        if (v.call() && v.capable() && v.active()) panels.add(
            Ui.hud(Ui.video())
                .anchor(Ui.Anchor.CORNER));
        if (ringing(call)) {
            AppContext.Party caller = call.other();
            panels.add(
                Ui.hud(
                    Ui.row(
                        Ui.text((caller == null ? "Someone" : caller.name()) + " is calling"),
                        Ui.text(caller == null ? "" : Words.number(caller.number()))
                            .tone(Tone.DIM)),
                    Ui.row(
                        Ui.keycap(Ui.Bind.PHONE),
                        Ui.text("Answer")
                            .tone(Tone.GOOD),
                        Ui.keycap(Ui.Bind.SNEAK),
                        Ui.text("+"),
                        Ui.keycap(Ui.Bind.PHONE),
                        Ui.text("Decline")
                            .tone(Tone.BAD)))
                    .anchor(Ui.Anchor.CORNER)
                    .border(Tone.GOOD));
        }
        return Hud.of(panels);
    }

    // endregion
}
