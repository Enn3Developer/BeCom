package com.enn3developer.becom.api;

import com.enn3developer.becom.logic.app.java.JavaApps;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.ModContainer;

/**
 * What a mod gives phones (docs/app-api.md §3.2, §6.7): its apps, its services, and messages it pushes into apps.
 *
 * <pre>
 * 
 * &#64;Mod.EventHandler
 * public void init(FMLInitializationEvent e) {
 *     if (Loader.isModLoaded("becom")) {
 *         BeComApps.register(new NotesApp());
 *         BeComApps.service("examplemod.reactor", ReactorService::call);
 *     }
 * }
 * </pre>
 *
 * {@code register} and {@code service} work while the game loads, during pre-init, init and post-init, and are the
 * calling mod's; after post-init they throw. {@code post} works on the server thread while a server runs.
 */
public final class BeComApps {

    private BeComApps() {}

    /**
     * Registers {@code app}, the calling mod's: its manifest and its handlers are checked now, so a broken app stops
     * the game at startup with the reason, never at a player's first click.
     *
     * @throws IllegalArgumentException for an app whose id isn't its mod's, a message handled twice, or an id
     *                                  registered already
     * @throws IllegalStateException    outside a mod's loading, or once the game has loaded
     */
    public static void register(PhoneApp app) {
        ModContainer mod = caller("register");
        JavaApps.registry()
            .register(app, mod.getModId(), mod.getName());
    }

    /**
     * Registers service {@code name}, {@code <modid>.<name>}, the calling mod's, which apps call with {@code mod.call}.
     *
     * @throws IllegalArgumentException for a name that isn't the mod's, or one registered already
     * @throws IllegalStateException    outside a mod's loading, or once the game has loaded
     */
    public static void service(String name, Service service) {
        ModContainer mod = caller("service");
        JavaApps.registry()
            .service(name, mod.getModId(), service);
    }

    /**
     * Posts {@code msg}, carrying {@code data}, to an app on phone {@code number}: the app its name starts with, in its
     * {@code inbox.phone}, from {@code {number = <the phone>, kind = "phone"}} with no app. It's queued for the app's
     * next round, waking the phone only for an app with {@code background}; a phone without the app hears nothing.
     * Thread-safe.
     *
     * @throws IllegalArgumentException for a message that isn't an {@code inbox.phone} one, or data its codec refuses
     */
    public static <T> void post(int number, Msg<T> msg, T data) {
        if (msg == null || msg.tree() != Msg.Tree.PHONE) throw new IllegalArgumentException(
            "BeComApps.post sends to an app's inbox.phone: " + (msg == null ? "null" : msg.type())
                + " isn't one of its messages");
        if (number < 0) throw new IllegalArgumentException("BeComApps.post: a number is 0 or more, not " + number);
        Object plain = msg.carries() ? msg.message(data)
            .get("data")
            .plain() : null;
        JavaApps.registry()
            .post(number, msg.type(), plain);
    }

    /** Posts {@code msg}, which carries nothing, as {@link #post(int, Msg, Object)} does. */
    public static void post(int number, Msg<Void> msg) {
        post(number, msg, null);
    }

    private static ModContainer caller(String what) {
        ModContainer mod = Loader.instance()
            .activeModContainer();
        if (mod == null) throw new IllegalStateException("BeComApps." + what + " works while a mod loads");
        return mod;
    }
}
