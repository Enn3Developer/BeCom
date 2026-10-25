package com.enn3developer.becom.logic.app.java;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.regex.Pattern;

import com.enn3developer.becom.api.PhoneApp;
import com.enn3developer.becom.api.Service;

/**
 * What mods give phones (docs/app-api.md §3.2, §6.7): the Java apps and the services they registered, each checked
 * once, as it registers, and known by its id or name; and the messages they post to apps, waiting for the server
 * thread. It takes registrations while the game loads, and none after: what a server finds is what the mods gave it.
 */
public final class JavaApps {

    /** A message a mod posted to phone {@code number}'s app, named by {@code type}, carrying plain {@code data}. */
    public record Posted(int number, String type, Object data) {}

    // <modid>.<name>, as mod.call checks it in both runtimes.
    private static final Pattern SERVICE = Pattern.compile("[A-Za-z0-9_]+\\.[A-Za-z0-9_.]+");
    private static final JavaApps REGISTRY = new JavaApps();

    private Map<String, JavaApp> apps = new LinkedHashMap<>();
    private Map<String, Service> services = new LinkedHashMap<>();
    private final Queue<Posted> posted = new ConcurrentLinkedQueue<>();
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
        open(mod, "an app");
        JavaApp registered = JavaApp.of(app, mod, modName);
        if (apps.containsKey(registered.id()))
            throw new IllegalArgumentException(registered.id() + " is registered already");
        apps.put(registered.id(), registered);
        return registered;
    }

    /**
     * Registers service {@code name}, {@code <mod>.<name>}, as mod {@code mod}'s.
     *
     * @throws IllegalArgumentException for a name that isn't one, or isn't the mod's, or is registered already
     * @throws IllegalStateException    once the game has loaded
     */
    public synchronized void service(String name, String mod, Service service) {
        open(mod, "a service");
        if (service == null) throw new IllegalArgumentException(mod + ": a service needs its function");
        if (!serviceName(name))
            throw new IllegalArgumentException(mod + ": '" + name + "' isn't a service name, like " + mod + ".reactor");
        if (!name.startsWith(mod + ".")) throw new IllegalArgumentException(
            mod + "'s services' names start with " + mod + ".: " + name + " doesn't");
        if (services.containsKey(name)) throw new IllegalArgumentException(name + " is registered already");
        services.put(name, service);
    }

    /** Whether {@code name} is a service's name: {@code <modid>.<name>}, as {@code mod.call} takes it. */
    public static boolean serviceName(String name) {
        return name != null && SERVICE.matcher(name)
            .matches();
    }

    private void open(String mod, String what) {
        if (closed) throw new IllegalStateException(
            mod + " registered " + what + " after the game loaded: they register during pre-init, init and post-init");
    }

    /** The game has loaded: nothing registers from now on. */
    public synchronized void close() {
        closed = true;
        apps = Collections.unmodifiableMap(new LinkedHashMap<>(apps));
        services = Collections.unmodifiableMap(new LinkedHashMap<>(services));
    }

    /** The app registered as {@code id}, or null: no mod has it, or its mod is gone. */
    public synchronized JavaApp get(String id) {
        return apps.get(id);
    }

    public synchronized Collection<JavaApp> all() {
        return List.copyOf(apps.values());
    }

    /** The service registered as {@code name}, or null. */
    public synchronized Service service(String name) {
        return services.get(name);
    }

    /** Queues a message a mod posts to an app, from any thread. */
    public void post(int number, String type, Object data) {
        posted.add(new Posted(number, type, data));
    }

    /** Takes out what mods posted since the last call, in the order they did. */
    public List<Posted> posted() {
        List<Posted> out = new ArrayList<>();
        for (Posted p = posted.poll(); p != null; p = posted.poll()) out.add(p);
        return out;
    }
}
