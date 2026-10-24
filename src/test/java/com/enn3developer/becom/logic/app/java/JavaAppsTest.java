package com.enn3developer.becom.logic.app.java;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/** The apps mods register (docs/app-api.md §3.2): each once, by its id, and only while the game loads. */
class JavaAppsTest {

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
}
