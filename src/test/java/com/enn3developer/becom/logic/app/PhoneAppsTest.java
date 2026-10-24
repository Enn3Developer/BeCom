package com.enn3developer.becom.logic.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Installs on one phone: docs/app-api.md §1.4 (an install or update is a cold start, with its reason), §3.4 (declared
 * uses are on by default, the holder switches them off) and §1.2 (a woken OS drops an app installed again since).
 */
class PhoneAppsTest {

    private static AppPackage app(String id, String uses) {
        return AppPackage.single(
            "local app = becom.app { api = 1, id = \"" + id + "\", name = \"" + id + "\", uses = { " + uses + " } }");
    }

    private static final PhoneApps.Origin HERE = new PhoneApps.Origin(false, "0 64 0");

    @Test
    void a_first_install_starts_with_reason_install() {
        PhoneApps apps = new PhoneApps();

        apps.install(app("notes", ""), "Alex", HERE, 0);

        assertEquals(
            "install",
            apps.get("notes")
                .start());
    }

    @Test
    void an_update_starts_with_reason_update() {
        PhoneApps apps = new PhoneApps();
        apps.install(app("notes", ""), "Alex", HERE, 0);

        PhoneApps.Installed result = apps.install(app("notes", "\"net\""), "Alex", HERE, 0);

        assertEquals(PhoneApps.Installed.UPDATED, result);
        assertEquals(
            "update",
            apps.get("notes")
                .start());
    }

    @Test
    void a_started_app_has_no_start_reason_left() {
        PhoneApps apps = new PhoneApps();
        apps.install(app("notes", ""), "Alex", HERE, 0);

        assertNull(
            apps.get("notes")
                .started()
                .start());
    }

    @Test
    void every_install_and_update_gets_the_next_number() {
        PhoneApps apps = new PhoneApps();
        apps.install(app("notes", ""), "Alex", HERE, 0);
        apps.install(app("chat", ""), "Alex", HERE, 0);
        apps.install(app("notes", ""), "Alex", HERE, 0);

        assertEquals(
            3,
            apps.get("notes")
                .seq());
        assertEquals(
            2,
            apps.get("chat")
                .seq());
    }

    @Test
    void installing_again_after_an_uninstall_never_reuses_a_number() {
        PhoneApps apps = new PhoneApps();
        apps.install(app("notes", ""), "Alex", HERE, 0);
        apps.uninstall("notes");

        apps.install(app("notes", ""), "Alex", HERE, 0);

        assertEquals(
            2,
            apps.get("notes")
                .seq());
    }

    @Test
    void a_saved_count_past_every_installed_app_is_kept() {
        PhoneApps apps = new PhoneApps();
        apps.restoreSeq(9);

        apps.install(app("notes", ""), "Alex", HERE, 0);

        assertEquals(
            10,
            apps.get("notes")
                .seq());
    }

    @Test
    void an_update_keeps_what_the_holder_switched_off() {
        PhoneApps apps = new PhoneApps();
        apps.install(app("notes", "\"net\""), "Alex", HERE, 0);
        apps.replace(
            apps.get("notes")
                .withAllowed(AppManifest.Use.NET, false));

        apps.install(app("notes", "\"net\""), "Alex", HERE, 0);

        assertFalse(
            apps.get("notes")
                .allows(AppManifest.Use.NET));
    }

    @Test
    void an_app_by_someone_else_isnt_replaced() {
        PhoneApps apps = new PhoneApps();
        apps.install(app("notes", ""), "Alex", HERE, 0);

        assertEquals(PhoneApps.Installed.OTHER_AUTHOR, apps.install(app("notes", ""), "Sam", HERE, 0));
    }

    @Test
    void a_declared_background_is_on_until_switched_off() {
        PhoneApps apps = new PhoneApps();
        apps.install(app("chat", "\"background\""), "Alex", HERE, 0);
        PhoneApps.App chat = apps.get("chat");

        assertTrue(chat.background());
        assertFalse(
            chat.withAllowed(AppManifest.Use.BACKGROUND, false)
                .background());
    }

    @Test
    void an_app_that_doesnt_declare_background_never_has_it() {
        PhoneApps apps = new PhoneApps();
        apps.install(app("notes", ""), "Alex", HERE, 0);

        assertFalse(
            apps.get("notes")
                .withAllowed(AppManifest.Use.BACKGROUND, true)
                .background());
    }

    @Test
    void an_install_that_doesnt_fit_the_disk_with_the_apps_files_is_full() {
        PhoneApps apps = new PhoneApps();
        apps.setLimits(new AppLimits(16, 65536, 32, 1000, 1024, 32));
        AppPackage notes = app("notes", "");

        PhoneApps.Installed result = apps.install(notes, "Alex", HERE, 1001 - notes.size());

        assertEquals(PhoneApps.Installed.FULL, result);
    }

    @Test
    void an_install_that_just_fits_the_disk_goes_in() {
        PhoneApps apps = new PhoneApps();
        apps.setLimits(new AppLimits(16, 65536, 32, 1000, 1024, 32));
        AppPackage notes = app("notes", "");

        PhoneApps.Installed result = apps.install(notes, "Alex", HERE, 1000 - notes.size());

        assertEquals(PhoneApps.Installed.NEW, result);
    }

    @Test
    void an_update_counts_its_new_size_in_place_of_its_old_one() {
        PhoneApps apps = new PhoneApps();
        AppPackage notes = app("notes", "");
        apps.setLimits(new AppLimits(16, 65536, 32, notes.size() + 10, 1024, 32));
        apps.install(notes, "Alex", HERE, 0);

        PhoneApps.Installed result = apps.install(app("notes", "\"net\""), "Alex", HERE, 0);

        assertEquals(PhoneApps.Installed.UPDATED, result);
    }

    @Test
    void a_main_lua_without_a_manifest_isnt_an_app() {
        PhoneApps apps = new PhoneApps();

        assertEquals(PhoneApps.Installed.NOT_AN_APP, apps.install(AppPackage.single("print('hi')"), "Alex", HERE, 0));
    }
}
