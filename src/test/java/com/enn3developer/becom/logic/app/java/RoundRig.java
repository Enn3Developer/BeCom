package com.enn3developer.becom.logic.app.java;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

import com.enn3developer.becom.api.Handlers;
import com.enn3developer.becom.api.Hud;
import com.enn3developer.becom.api.Manifest;
import com.enn3developer.becom.api.Page;
import com.enn3developer.becom.api.PhoneApp;
import com.enn3developer.becom.api.State;
import com.enn3developer.becom.api.Ui;
import com.enn3developer.becom.api.Use;
import com.enn3developer.becom.logic.app.Everies;
import com.enn3developer.becom.logic.app.Values;

/**
 * One Java app on one phone, run round by round as the host runs it: what a round saves is the next one's state, a
 * crash makes the next start a crash's, and the app's start reason goes once it started.
 */
final class RoundRig {

    final JavaApp app;
    final FakeFiles files = new FakeFiles(4096);
    final Everies everies = new Everies();
    final Map<String, Boolean> uses = new LinkedHashMap<>();
    byte[] state;
    String start = "install";
    boolean shown;
    /** The app on screen, as the host's snapshot says. */
    String foreground;
    /** Whether the phone has the app, as the host's snapshot says. */
    boolean installed = true;
    double now;
    int stateCap = 64 * 1024;

    RoundRig(PhoneApp app) {
        this.app = JavaApp.of(app, "examplemod", "Example Mod");
        for (Use use : app.manifest()
            .uses())
            uses.put(
                use.name()
                    .toLowerCase(java.util.Locale.ROOT),
                true);
    }

    /** An app of {@code handlers} and {@code view}, using {@code uses}. */
    static PhoneApp app(Consumer<Handlers> handlers, Function<State, Page> view, Use... uses) {
        return new PhoneApp() {

            @Override
            public Manifest manifest() {
                return Manifest.builder("examplemod_probe", "Probe")
                    .uses(uses)
                    .build();
            }

            @Override
            public void handlers(Handlers h) {
                handlers.accept(h);
            }

            @Override
            public Page view(State state) {
                return view.apply(state);
            }
        };
    }

    static PhoneApp app(Consumer<Handlers> handlers, Use... uses) {
        return app(handlers, state -> Ui.page("Probe"), uses);
    }

    /** An app with a HUD as well. */
    static PhoneApp withHud(Consumer<Handlers> handlers, Function<State, Hud> hud, Use... uses) {
        PhoneApp inner = app(handlers, uses);
        return new PhoneApp() {

            @Override
            public Manifest manifest() {
                return inner.manifest();
            }

            @Override
            public void handlers(Handlers h) {
                inner.handlers(h);
            }

            @Override
            public Page view(State state) {
                return inner.view(state);
            }

            @Override
            public Hud hud(State state) {
                return hud.apply(state);
            }
        };
    }

    Map<Object, Object> snapshot() {
        Map<Object, Object> entry = new LinkedHashMap<>();
        entry.put("seq", 1L);
        if (start != null) entry.put("start", start);
        entry.put("uses", new LinkedHashMap<>(uses));
        entry.put("notices", new LinkedHashMap<>());
        entry.put("watches", Map.of("count", 0L, "keys", Map.of()));
        Map<Object, Object> s = new LinkedHashMap<>();
        s.put("number", 1234L);
        s.put("time", 6000L);
        s.put("signal", Map.of("level", 4L, "name", "max"));
        s.put("rooted", false);
        if (foreground != null) s.put("foreground", foreground);
        s.put("limits", Map.of("message", 4096L, "text", 256L, "digits", 6L));
        s.put("storage", Map.of("capacity", 4096L, "apps", 0L));
        s.put("me", Map.of("network", "Base", "watches", 2L));
        s.put("apps", installed ? Map.of(app.id(), entry) : Map.of());
        return s;
    }

    JavaRound.Output round(Map<?, ?>... messages) {
        return run(false, messages);
    }

    /** A round that also fires the timer.everies due by {@link #now}. */
    JavaRound.Output fire(Map<?, ?>... messages) {
        return run(true, messages);
    }

    private JavaRound.Output run(boolean fire, Map<?, ?>[] messages) {
        // Decoded as the host's encoding hands it over.
        Map<?, ?> snapshot = (Map<?, ?>) Values.decode(Values.encode(snapshot()));
        List<Map<?, ?>> list = new ArrayList<>();
        for (Map<?, ?> m : messages) list.add((Map<?, ?>) Values.decode(Values.encode(m)));
        JavaRound.Output out = JavaRound
            .run(app, new JavaRound.Input(snapshot, list, state, shown, everies, now, fire, files, stateCap));
        if (!Values.list(
            out.outbox()
                .get("started"))
            .isEmpty()) start = null;
        if (out.crashed()) {
            state = null;
            start = "crash";
        } else if (out.state() != null) {
            state = out.state();
        }
        shown = out.shown();
        return out;
    }

    /** An app's own message, as a widget, a timer or the system sends it. */
    Map<Object, Object> on(String type, Object... fields) {
        Map<Object, Object> msg = new LinkedHashMap<>();
        msg.put("type", type);
        for (int i = 0; i < fields.length; i += 2) msg.put(fields[i], fields[i + 1]);
        Map<Object, Object> m = new LinkedHashMap<>();
        m.put("app", app.id());
        m.put("tree", "on");
        m.put("msg", msg);
        return m;
    }

    /** A message over the network, from phone 77's chat app, with its send's ack. */
    Map<Object, Object> remote(String type, Object data, long ack) {
        Map<Object, Object> msg = new LinkedHashMap<>();
        msg.put("type", type);
        msg.put("from", Map.of("number", 77L, "kind", "phone", "app", "chat"));
        msg.put("data", data);
        Map<Object, Object> m = new LinkedHashMap<>();
        m.put("app", app.id());
        m.put("tree", "remote");
        m.put("msg", msg);
        m.put("ack", ack);
        return m;
    }

    /** The outbox's {@code part}, as a list. */
    static List<Object> list(JavaRound.Output out, String part) {
        return Values.list(
            out.outbox()
                .get(part));
    }

    /** The texts of the outbox's log lines. */
    static List<Object> lines(JavaRound.Output out) {
        List<Object> texts = new ArrayList<>();
        for (Object line : list(out, "logs")) texts.add(((Map<?, ?>) line).get("text"));
        return texts;
    }

    /** The first line of the outbox's first crash. */
    static String crash(JavaRound.Output out) {
        Object trace = ((Map<?, ?>) list(out, "crashes").get(0)).get("trace");
        return String.valueOf(trace)
            .split("\n")[0];
    }

    static Map<?, ?> view(JavaRound.Output out, String id) {
        return (Map<?, ?>) ((Map<?, ?>) out.outbox()
            .get("views")).get(id);
    }
}
