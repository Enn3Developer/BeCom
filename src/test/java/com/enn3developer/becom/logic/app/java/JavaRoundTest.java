package com.enn3developer.becom.logic.app.java;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.enn3developer.becom.api.AppContext;
import com.enn3developer.becom.api.Codec;
import com.enn3developer.becom.api.Hud;
import com.enn3developer.becom.api.Key;
import com.enn3developer.becom.api.Msg;
import com.enn3developer.becom.api.MutableState;
import com.enn3developer.becom.api.Sys;
import com.enn3developer.becom.api.Ui;
import com.enn3developer.becom.api.Use;

/** A Java app's round (docs/app-api.md §4, §4.1, §6, §10.2), as BeCom OS runs a Lua app's (lib/kernel.lua). */
class JavaRoundTest {

    private static final String ID = "examplemod_probe";
    private static final Msg<Void> GO = Msg.on(ID, "go");
    private static final Msg<Void> NEXT = Msg.on(ID, "next");
    private static final Msg<Void> TICK = Msg.on(ID, "tick");
    private static final Key<Long> N = Key.of("n", Codec.LONG, 0L);

    @Test
    void a_cold_start_hears_why() {
        RoundRig phone = new RoundRig(
            RoundRig.app(
                h -> h.handle(
                    Sys.APP_START,
                    (ctx, state, msg) -> ctx.log()
                        .info(
                            "start {}",
                            msg.data()
                                .reason()))));
        phone.start = "update";

        JavaRound.Output out = phone.round(phone.on("app.open"));

        assertEquals(List.of("start update"), RoundRig.lines(out));
    }

    @Test
    void after_a_crash_it_starts_again_for_the_crash() {
        RoundRig phone = new RoundRig(RoundRig.app(h -> {
            h.handle(
                Sys.APP_START,
                (ctx, state, msg) -> ctx.log()
                    .info(
                        "start {}",
                        msg.data()
                            .reason()));
            h.handle(GO, (ctx, state, msg) -> { throw new IllegalStateException("boom"); });
            h.handle(NEXT, (ctx, state, msg) -> {});
        }));
        phone.round(phone.on(ID + ".go"));

        JavaRound.Output out = phone.round(phone.on(ID + ".next"));

        assertEquals(List.of("start crash"), RoundRig.lines(out));
    }

    @Test
    void a_handler_that_throws_crashes_the_app() {
        RoundRig phone = new RoundRig(
            RoundRig.app(h -> h.handle(GO, (ctx, state, msg) -> { throw new IllegalStateException("boom"); })));

        JavaRound.Output out = phone.round(phone.on(ID + ".go"));

        assertEquals(List.of(true, "IllegalStateException: boom"), List.of(out.crashed(), RoundRig.crash(out)));
    }

    @Test
    void messages_after_a_crash_in_the_same_round_hear_it_crashed() {
        Msg<Void> set = Msg.remote(ID, "set");
        RoundRig phone = new RoundRig(RoundRig.app(h -> {
            h.handle(GO, (ctx, state, msg) -> { throw new IllegalStateException("boom"); });
            h.handle(set, (ctx, state, msg) -> {});
        }, Use.NET));

        JavaRound.Output out = phone.round(phone.on(ID + ".go"), phone.remote(ID + ".set", null, 9));

        assertEquals(List.of(Map.of("ack", 9L, "verdict", "crashed")), RoundRig.list(out, "verdicts"));
    }

    @Test
    void writing_in_view_crashes_the_app() {
        RoundRig phone = new RoundRig(RoundRig.app(h -> {}, state -> {
            state.write();
            return Ui.page("Probe");
        }));
        phone.foreground = ID;

        JavaRound.Output out = phone.round(phone.on("app.open"));

        assertEquals(
            "IllegalStateException: state.write() works only in handlers: view and hud draw state, they don't change it",
            RoundRig.crash(out));
    }

    @Test
    void a_write_handle_kept_past_its_handler_is_stale() {
        List<MutableState> kept = new ArrayList<>();
        RoundRig phone = new RoundRig(RoundRig.app(h -> {
            h.handle(GO, (ctx, state, msg) -> kept.add(state.write()));
            h.handle(
                NEXT,
                (ctx, state, msg) -> kept.get(0)
                    .set(N, 1L));
        }));

        JavaRound.Output out = phone.round(phone.on(ID + ".go"), phone.on(ID + ".next"));

        assertEquals("IllegalStateException: stale write handle", RoundRig.crash(out));
    }

    @Test
    void a_context_kept_past_its_handler_works_no_more() {
        List<AppContext> kept = new ArrayList<>();
        RoundRig phone = new RoundRig(RoundRig.app(h -> {
            h.handle(GO, (ctx, state, msg) -> kept.add(ctx));
            h.handle(
                NEXT,
                (ctx, state, msg) -> kept.get(0)
                    .log());
        }));

        JavaRound.Output out = phone.round(phone.on(ID + ".go"), phone.on(ID + ".next"));

        assertEquals(
            "IllegalStateException: a context works only during the handler it was passed to, on its round's worker",
            RoundRig.crash(out));
    }

    @Test
    void a_result_message_nobody_handles_is_refused_at_the_call() {
        Msg<Sys.Confirmed> sure = Msg.on(ID, "sure", Sys.CONFIRMED);
        RoundRig phone = new RoundRig(
            RoundRig.app(
                h -> h.handle(
                    GO,
                    (ctx, state, msg) -> ctx.phone()
                        .confirm("Sure?", "", sure))));

        JavaRound.Output out = phone.round(phone.on(ID + ".go"));

        assertEquals(
            "IllegalArgumentException: phone.confirm: there's no handler on." + ID + ".sure",
            RoundRig.crash(out));
    }

    @Test
    void an_own_message_nobody_handles_is_dropped_with_a_line() {
        RoundRig phone = new RoundRig(RoundRig.app(h -> {}));

        JavaRound.Output out = phone.round(phone.on(ID + ".gone"));

        assertEquals(List.of("dropped " + ID + ".gone: no handler"), RoundRig.lines(out));
    }

    @Test
    void a_timers_message_nobody_handles_comes_back_as_app_failed() {
        RoundRig phone = new RoundRig(
            RoundRig.app(
                h -> h.handle(
                    Sys.APP_FAILED,
                    (ctx, state, msg) -> ctx.log()
                        .info(
                            "{} {}",
                            msg.data()
                                .effect(),
                            msg.data()
                                .reason()
                                .code()))));
        java.util.Map<Object, Object> fired = phone.on(ID + ".gone");
        fired.put("effect", "timer.after");

        JavaRound.Output out = phone.round(fired);

        assertEquals(List.of("dropped " + ID + ".gone: no handler", "timer.after unhandled"), RoundRig.lines(out));
    }

    @Test
    void a_system_message_nobody_handles_is_ignored() {
        RoundRig phone = new RoundRig(RoundRig.app(h -> {}));
        phone.round(phone.on(ID + ".gone"));

        JavaRound.Output out = phone.round(phone.on("app.key", "char", "a", "code", 30L, "shift", false));

        assertEquals(List.of(), RoundRig.lines(out));
    }

    @Test
    void a_lazy_message_doesnt_start_an_app() {
        RoundRig phone = new RoundRig(RoundRig.app(h -> {}));

        JavaRound.Output out = phone.round(phone.on("phone.signal", "level", 2L, "name", "medium"));

        assertEquals(Arrays.asList(List.of(), null), Arrays.asList(RoundRig.list(out, "started"), out.state()));
    }

    @Test
    void a_view_that_sends_an_unhandled_message_crashes_on_first_draw() {
        Msg<Void> nope = Msg.on(ID, "nope");
        RoundRig phone = new RoundRig(
            RoundRig.app(
                h -> {},
                state -> Ui.page(
                    "Probe",
                    Ui.button("No")
                        .on(nope))));
        phone.foreground = ID;

        JavaRound.Output out = phone.round(phone.on("app.open"));

        assertEquals(
            "IllegalStateException: view: a widget sends " + ID + ".nope, and there's no handler on." + ID + ".nope",
            RoundRig.crash(out));
    }

    @Test
    void writing_off_screen_saves_and_draws_nothing() {
        RoundRig phone = new RoundRig(
            RoundRig.app(
                h -> h.handle(
                    GO,
                    (ctx, state, msg) -> state.write()
                        .set(N, 7L))));

        JavaRound.Output out = phone.round(phone.on(ID + ".go"));

        assertEquals(
            List.of(Map.of(), Map.of("n", 7L)),
            List.of(
                out.outbox()
                    .get("views"),
                com.enn3developer.becom.logic.app.Values.decode(out.state())));
    }

    @Test
    void a_state_past_its_cap_crashes_the_app() {
        Key<String> big = Key.of("big", Codec.STRING, "");
        RoundRig phone = new RoundRig(
            RoundRig.app(
                h -> h.handle(
                    GO,
                    (ctx, state, msg) -> state.write()
                        .set(big, "x".repeat(100)))));
        phone.stateCap = 64;

        JavaRound.Output out = phone.round(phone.on(ID + ".go"));

        assertEquals("IllegalStateException: state is 113 bytes; the most is 64", RoundRig.crash(out));
    }

    @Test
    void an_every_fires_while_its_app_is_on_screen() {
        RoundRig phone = new RoundRig(RoundRig.app(h -> {
            h.handle(
                Sys.APP_OPEN,
                (ctx, state, msg) -> ctx.timer()
                    .every(Duration.ofSeconds(1), TICK, "tick"));
            h.handle(
                TICK,
                (ctx, state, msg) -> ctx.log()
                    .info("tick"));
        }));
        phone.foreground = ID;
        phone.round(phone.on("app.open"));
        phone.now = 1;

        JavaRound.Output out = phone.fire();

        assertEquals(List.of("tick"), RoundRig.lines(out));
    }

    @Test
    void an_every_doesnt_fire_once_its_app_is_off_screen() {
        RoundRig phone = new RoundRig(RoundRig.app(h -> {
            h.handle(
                Sys.APP_OPEN,
                (ctx, state, msg) -> ctx.timer()
                    .every(Duration.ofSeconds(1), TICK, "tick"));
            h.handle(
                TICK,
                (ctx, state, msg) -> ctx.log()
                    .info("tick"));
        }));
        phone.foreground = ID;
        phone.round(phone.on("app.open"));
        phone.round(phone.on("app.close"));
        phone.now = 1;

        JavaRound.Output out = phone.fire();

        assertEquals(List.of(), RoundRig.lines(out));
    }

    @Test
    void consume_outside_an_app_back_handler_throws() {
        RoundRig phone = new RoundRig(
            RoundRig.app(
                h -> h.handle(
                    GO,
                    (ctx, state, msg) -> ctx.phone()
                        .consume())));

        JavaRound.Output out = phone.round(phone.on(ID + ".go"));

        assertEquals("IllegalStateException: phone.consume() works only in an app.back handler", RoundRig.crash(out));
    }

    @Test
    void consume_in_an_app_back_handler_keeps_the_app_open() {
        RoundRig phone = new RoundRig(
            RoundRig.app(
                h -> h.handle(
                    Sys.APP_BACK,
                    (ctx, state, msg) -> ctx.phone()
                        .consume())));

        JavaRound.Output out = phone.round(phone.on("app.back"));

        assertEquals(
            true,
            out.outbox()
                .get("consumed"));
    }

    @Test
    void the_host_saying_its_off_screen_closes_it() {
        RoundRig phone = new RoundRig(
            RoundRig.app(
                h -> h.handle(
                    Sys.APP_CLOSE,
                    (ctx, state, msg) -> ctx.log()
                        .info("closed"))));
        phone.foreground = ID;
        phone.round(phone.on("app.open"));
        phone.foreground = null;

        JavaRound.Output out = phone.round();

        assertEquals(List.of(List.of("closed"), false), List.of(RoundRig.lines(out), out.shown()));
    }

    @Test
    void a_send_carries_its_data_as_lua_records_it() {
        Msg<String> say = Msg.remote("chat", "say", Codec.STRING);
        Msg<Sys.Sent> sent = Msg.on(ID, "sent", Sys.SENT);
        RoundRig phone = new RoundRig(RoundRig.app(h -> {
            h.handle(
                GO,
                (ctx, state, msg) -> ctx.net()
                    .send(1234, say, "hello", sent));
            h.handle(sent, (ctx, state, msg) -> {});
        }, Use.NET));

        JavaRound.Output out = phone.round(phone.on(ID + ".go"));

        assertEquals(
            List.of(
                Map.of(
                    "effect",
                    "net.send",
                    "to",
                    1234L,
                    "name",
                    "chat.say",
                    "data",
                    "hello",
                    "result",
                    Map.of("type", ID + ".sent"),
                    "app",
                    ID)),
            RoundRig.list(out, "effects"));
    }

    @Test
    void a_send_to_another_tree_than_its_effects_is_refused() {
        Msg<String> say = Msg.phone("chat", "say", Codec.STRING);
        RoundRig phone = new RoundRig(
            RoundRig.app(
                h -> h.handle(
                    GO,
                    (ctx, state, msg) -> ctx.net()
                        .send(1234, say, "hello")),
                Use.NET));

        JavaRound.Output out = phone.round(phone.on(ID + ".go"));

        assertEquals(
            "IllegalArgumentException: net.send sends to an app's inbox.remote: chat.say isn't one of its messages",
            RoundRig.crash(out));
    }

    @Test
    void data_past_a_messages_limit_is_refused_at_the_call() {
        Msg<String> say = Msg.remote("chat", "say", Codec.STRING);
        RoundRig phone = new RoundRig(
            RoundRig.app(
                h -> h.handle(
                    GO,
                    (ctx, state, msg) -> ctx.net()
                        .send(1234, say, "x".repeat(5000))),
                Use.NET));

        JavaRound.Output out = phone.round(phone.on(ID + ".go"));

        assertEquals(
            "IllegalArgumentException: net.send: its data is 5006 bytes; the most is 4096",
            RoundRig.crash(out));
    }

    @Test
    void a_timer_after_whole_seconds_is_recorded_in_whole_seconds() {
        RoundRig phone = new RoundRig(RoundRig.app(h -> {
            h.handle(
                GO,
                (ctx, state, msg) -> ctx.timer()
                    .after(Duration.ofSeconds(30), TICK, "remind"));
            h.handle(TICK, (ctx, state, msg) -> {});
        }));

        JavaRound.Output out = phone.round(phone.on(ID + ".go"));

        assertEquals(
            List.of(
                Map.of(
                    "effect",
                    "timer.after",
                    "seconds",
                    30L,
                    "msg",
                    Map.of("type", ID + ".tick"),
                    "key",
                    "remind",
                    "app",
                    ID)),
            RoundRig.list(out, "effects"));
    }

    @Test
    void storage_with_its_use_switched_off_is_denied() {
        RoundRig phone = new RoundRig(
            RoundRig.app(
                h -> h.handle(
                    GO,
                    (ctx, state, msg) -> ctx.log()
                        .info(
                            "{}",
                            ctx.storage()
                                .read("x")
                                .reason()
                                .code()))));

        JavaRound.Output out = phone.round(phone.on(ID + ".go"));

        assertEquals(List.of("denied"), RoundRig.lines(out));
    }

    @Test
    void a_write_past_the_phones_room_is_full() {
        RoundRig phone = new RoundRig(
            RoundRig.app(
                h -> h.handle(
                    GO,
                    (ctx, state, msg) -> ctx.log()
                        .info(
                            "{}",
                            ctx.storage()
                                .write("big", com.enn3developer.becom.api.Value.of("x".repeat(5000)))
                                .reason()
                                .code())),
                Use.STORAGE));

        JavaRound.Output out = phone.round(phone.on(ID + ".go"));

        assertEquals(List.of("full"), RoundRig.lines(out));
    }

    @Test
    void a_hud_draws_when_state_changes_on_screen_or_off() {
        RoundRig phone = new RoundRig(
            RoundRig.withHud(
                h -> h.handle(
                    GO,
                    (ctx, state, msg) -> state.write()
                        .set(N, 1L)),
                state -> Hud.of(Ui.hud(Ui.text("n " + state.get(N)))),
                Use.HUD));

        JavaRound.Output out = phone.round(phone.on(ID + ".go"));

        Map<?, ?> panel = (Map<?, ?>) ((Map<?, ?>) ((Map<?, ?>) out.outbox()
            .get("huds")).get(ID)).get(1L);
        assertEquals("n 1", ((Map<?, ?>) panel.get(1L)).get("text"));
    }

    @Test
    void with_its_hud_switched_off_an_app_draws_none() {
        RoundRig phone = new RoundRig(
            RoundRig.withHud(
                h -> h.handle(
                    GO,
                    (ctx, state, msg) -> state.write()
                        .set(N, 1L)),
                state -> Hud.of(Ui.hud(Ui.text("hi"))),
                Use.HUD));
        phone.uses.remove("hud");

        JavaRound.Output out = phone.round(phone.on(ID + ".go"));

        assertEquals(
            Map.of(),
            out.outbox()
                .get("huds"));
    }

    @Test
    void a_message_for_an_app_the_phone_hasnt_is_no_such_app() {
        RoundRig phone = new RoundRig(RoundRig.app(h -> {}));
        phone.installed = false;
        java.util.Map<Object, Object> m = phone.on(ID + ".go");
        m.put("ack", 2L);

        JavaRound.Output out = phone.round(m);

        assertEquals(List.of(Map.of("ack", 2L, "verdict", "no_such_app")), RoundRig.list(out, "verdicts"));
    }
}
