package com.enn3developer.becom.logic.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

/**
 * Mods' apps in the App Store (docs/app-api.md §3.3 to §3.5): listed under their mod's name while the mod is loaded,
 * their ids theirs alone, and weighing a flat {@code javaAppKB}.
 */
class AppStoreTest {

    private static final UUID ALEX = UUID.fromString("00000000-0000-0000-0000-00000000a1e7");
    private static final AppManifest NOTES = new AppManifest(
        "examplemod_notes",
        "Notes",
        "2.0",
        AppManifest.DEFAULT_ACCENT,
        "",
        "",
        0);

    private static AppStore store() {
        AppStore store = new AppStore();
        store.setLimits(new AppLimits(16, 65536, 32, 262144, 16 * 1024, 1024, 32));
        return store;
    }

    private static AppPackage lua(String id) {
        return AppPackage.single("local app = becom.app { api = 1, id = \"" + id + "\", name = \"Notes\" }");
    }

    @Test
    void a_lua_app_published_under_a_mod_apps_id_is_refused() {
        AppStore store = store();
        store.listMod(NOTES, "examplemod", "Example Mod", 5);

        assertEquals(AppStore.Published.NOT_YOURS, store.publish(ALEX, "Alex", lua("examplemod_notes"), 6));
    }

    @Test
    void a_mod_app_takes_its_id_from_a_lua_app_published_under_it() {
        AppStore store = store();
        store.publish(ALEX, "Alex", lua("examplemod_notes"), 5);

        store.listMod(NOTES, "examplemod", "Example Mod", 6);

        assertTrue(
            store.get("examplemod_notes")
                .java());
    }

    // Every world load lists the mods' apps again; what the store counted of them stays.
    @Test
    void a_mod_app_listed_again_keeps_its_installs() {
        AppStore store = store();
        store.listMod(NOTES, "examplemod", "Example Mod", 5);
        store.installed("examplemod_notes");

        store.listMod(NOTES, "examplemod", "Example Mod", 6);

        assertEquals(
            1,
            store.get("examplemod_notes")
                .installs());
    }

    @Test
    void a_mod_app_whose_mod_is_gone_is_unlisted_and_lua_apps_stay() {
        AppStore store = store();
        store.listMod(NOTES, "examplemod", "Example Mod", 5);
        store.publish(ALEX, "Alex", lua("notes"), 5);

        store.unlistMods(Set.of());

        assertNull(store.get("examplemod_notes"), "the mod's app");
        assertEquals(
            "Alex",
            store.get("notes")
                .authorName(),
            "the Lua app");
    }

    @Test
    void a_mod_app_weighs_java_app_kb() {
        AppStore store = store();
        store.listMod(NOTES, "examplemod", "Example Mod", 5);

        assertEquals(16 * 1024, store.sizeOf(store.get("examplemod_notes")));
    }
}
