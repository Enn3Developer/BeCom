package com.enn3developer.becom.logic.app.java;

import java.util.HashMap;
import java.util.Map;

import com.enn3developer.becom.api.Handler;
import com.enn3developer.becom.api.Handlers;
import com.enn3developer.becom.api.Manifest;
import com.enn3developer.becom.api.Msg;
import com.enn3developer.becom.api.PhoneApp;
import com.enn3developer.becom.api.State;
import com.enn3developer.becom.api.Use;
import com.enn3developer.becom.logic.app.AppManifest;

/**
 * A Java app as it registered (docs/app-api.md §3.2): its manifest, which mod it's from, and its handlers, checked
 * once, when it registers. A broken app stops the game at startup with the reason, never at a player's first click.
 */
public final class JavaApp {

    /** A handler and the message it's for, which decodes what it gets. */
    public record Entry(Msg<?> msg, Handler<?> handler) {}

    private final PhoneApp app;
    private final Manifest manifest;
    private final AppManifest asManifest;
    private final String mod;
    private final String modName;
    private final boolean hud;
    // By tree, then by the message's full name.
    private final Map<Msg.Tree, Map<String, Entry>> handlers = new HashMap<>();

    private JavaApp(PhoneApp app, Manifest manifest, String mod, String modName, boolean hud) {
        this.app = app;
        this.manifest = manifest;
        this.mod = mod;
        this.modName = modName;
        this.hud = hud;
        int uses = 0;
        for (Use use : manifest.uses()) uses |= use.bit();
        this.asManifest = new AppManifest(
            manifest.id(),
            manifest.name(),
            manifest.version(),
            manifest.accent(),
            manifest.icon(),
            manifest.about(),
            uses);
        for (Msg.Tree tree : Msg.Tree.values()) handlers.put(tree, new HashMap<>());
    }

    /**
     * {@code app}, as mod {@code mod} (its id) registers it: its manifest read and its handlers taken, once.
     *
     * @throws IllegalArgumentException for an id that isn't its mod's, a message handled twice, or an inbox message
     *                                  that's another app's
     */
    public static JavaApp of(PhoneApp app, String mod, String modName) {
        if (app == null) throw new IllegalArgumentException("null isn't an app");
        Manifest manifest = app.manifest();
        if (manifest == null) throw new IllegalArgumentException(
            app.getClass()
                .getName() + " has no manifest");
        if (!manifest.id()
            .startsWith(mod + "_"))
            throw new IllegalArgumentException(
                mod + "'s apps' ids start with " + mod + "_: " + manifest.id() + " doesn't");
        JavaApp registered = new JavaApp(app, manifest, mod, modName, definesHud(app));
        app.handlers(registered.new Registering());
        return registered;
    }

    private static boolean definesHud(PhoneApp app) {
        try {
            return app.getClass()
                .getMethod("hud", State.class)
                .getDeclaringClass() != PhoneApp.class;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    private final class Registering implements Handlers {

        @Override
        public <T> void handle(Msg<T> msg, Handler<T> handler) {
            if (msg == null || handler == null)
                throw new IllegalArgumentException(manifest.id() + ": a handler needs its message and its function");
            if (msg.tree() != Msg.Tree.ON && !msg.namespace()
                .equals(manifest.id()))
                throw new IllegalArgumentException(
                    manifest.id() + ": inbox handlers are the app's own, and "
                        + msg.type()
                        + " is for "
                        + msg.namespace());
            if (handlers.get(msg.tree())
                .putIfAbsent(msg.type(), new Entry(msg, handler)) != null)
                throw new IllegalArgumentException(manifest.id() + ": " + msg + " is handled twice");
        }
    }

    public PhoneApp app() {
        return app;
    }

    public Manifest manifest() {
        return manifest;
    }

    /** The manifest as the host keeps every app's. */
    public AppManifest asManifest() {
        return asManifest;
    }

    public String id() {
        return manifest.id();
    }

    /** The id of the mod it's from. */
    public String mod() {
        return mod;
    }

    public String modName() {
        return modName;
    }

    /** Whether it draws on the HUD: it defines {@code hud}. */
    public boolean hud() {
        return hud;
    }

    /** The handler for message {@code type} in {@code tree}, or null. */
    public Entry find(Msg.Tree tree, String type) {
        return handlers.get(tree)
            .get(type);
    }

    /** Whether it handles {@code type}, one of its own messages. */
    public boolean handles(String type) {
        return handlers.get(Msg.Tree.ON)
            .containsKey(type);
    }
}
