package com.enn3developer.becom.logic.app.java;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.enn3developer.becom.api.PhoneApp;

/**
 * The Java apps mods registered (docs/app-api.md §3.2): each checked once, as it registers, and known by its id. It
 * takes registrations while the game loads, and none after: what the server finds is what the mods gave it.
 */
public final class JavaApps {

    private static final JavaApps REGISTRY = new JavaApps();

    private Map<String, JavaApp> apps = new LinkedHashMap<>();
    private volatile boolean closed;

    /** The game's own, which {@code BeComApps} registers into. */
    public static JavaApps registry() {
        return REGISTRY;
    }

    /**
     * Registers {@code app} as mod {@code mod}'s, the mod named {@code modName}.
     *
     * @throws IllegalArgumentException for an app {@link JavaApp#of} refuses, or an id registered already
     * @throws IllegalStateException    once the game has loaded
     */
    public synchronized JavaApp register(PhoneApp app, String mod, String modName) {
        if (closed) throw new IllegalStateException(
            mod + " registered an app after the game loaded: apps register during pre-init, init and post-init");
        JavaApp registered = JavaApp.of(app, mod, modName);
        if (apps.containsKey(registered.id()))
            throw new IllegalArgumentException(registered.id() + " is registered already");
        apps.put(registered.id(), registered);
        return registered;
    }

    /** The game has loaded: no app registers from now on. */
    public synchronized void close() {
        closed = true;
        apps = Collections.unmodifiableMap(new LinkedHashMap<>(apps));
    }

    /** The app registered as {@code id}, or null: no mod has it, or its mod is gone. */
    public synchronized JavaApp get(String id) {
        return apps.get(id);
    }

    public synchronized Collection<JavaApp> all() {
        return List.copyOf(apps.values());
    }
}
