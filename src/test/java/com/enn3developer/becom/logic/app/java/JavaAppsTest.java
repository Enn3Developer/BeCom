package com.enn3developer.becom.logic.app.java;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.enn3developer.becom.api.Result;
import com.enn3developer.becom.api.Service;
import com.enn3developer.becom.api.Value;

/**
 * What mods register (docs/app-api.md §3.2, §6.7): apps and services, each once, by its id or name, and only while the
 * game loads; and the messages mods post to apps, in the order they posted them.
 */
class JavaAppsTest {

    private static final Service REACTOR = call -> Result.ok(Value.NIL);

    @Test
    void a_registered_app_is_found_by_its_id() {
        JavaApps apps = new JavaApps();

        apps.register(new NotesApp(), "examplemod", "Example Mod");

        assertEquals(
            "Example Mod",
            apps.get(NotesApp.ID)
                .modName());
    }

    @Test
    void an_id_no_mod_registered_finds_nothing() {
        JavaApps apps = new JavaApps();

        assertNull(apps.get(NotesApp.ID));
    }

    @Test
    void an_id_registered_twice_is_refused() {
        JavaApps apps = new JavaApps();
        apps.register(new NotesApp(), "examplemod", "Example Mod");

        assertThrows(IllegalArgumentException.class, () -> apps.register(new NotesApp(), "examplemod", "Example Mod"));
    }

    @Test
    void an_app_registered_once_the_game_has_loaded_is_refused() {
        JavaApps apps = new JavaApps();
        apps.close();

        assertThrows(IllegalStateException.class, () -> apps.register(new NotesApp(), "examplemod", "Example Mod"));
    }

    @Test
    void apps_registered_before_the_game_loaded_are_still_found_after() {
        JavaApps apps = new JavaApps();
        apps.register(new NotesApp(), "examplemod", "Example Mod");

        apps.close();

        assertEquals(
            NotesApp.ID,
            apps.get(NotesApp.ID)
                .id());
    }

    @Test
    void a_registered_service_is_found_by_its_name() {
        JavaApps apps = new JavaApps();

        apps.service("examplemod.reactor", "examplemod", REACTOR);

        assertSame(REACTOR, apps.service("examplemod.reactor"));
    }

    // §6.7: a service name is <modid>.<name>, its own mod's.
    @Test
    void a_service_named_for_another_mod_is_refused() {
        JavaApps apps = new JavaApps();

        assertThrows(IllegalArgumentException.class, () -> apps.service("othermod.reactor", "examplemod", REACTOR));
    }

    @Test
    void a_service_registered_once_the_game_has_loaded_is_refused() {
        JavaApps apps = new JavaApps();
        apps.close();

        assertThrows(IllegalStateException.class, () -> apps.service("examplemod.reactor", "examplemod", REACTOR));
    }

    @Test
    void posts_come_out_in_the_order_mods_posted_them() {
        JavaApps apps = new JavaApps();
        apps.post(1234, "reactor.hot", 900L);
        apps.post(1234, "reactor.cold", null);

        assertEquals(
            List.of(new JavaApps.Posted(1234, "reactor.hot", 900L), new JavaApps.Posted(1234, "reactor.cold", null)),
            apps.posted());
    }

}
