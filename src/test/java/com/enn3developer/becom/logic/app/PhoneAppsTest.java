package com.enn3developer.becom.logic.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.enn3developer.becom.api.Use;

/**
 * Installs on one phone: docs/app-api.md §1.4 (an install or update is a cold start, with its reason; a Java app's
 * update is its mod's new version), §3.4 (declared uses are on by default, the holder switches them off), §3.5 (what
 * an app weighs on the phone's disk), §1.2 (a woken OS drops an app installed again since) and §7.1 (root uses wait
 * for the owner's grant, but the system's apps hold theirs).
 */
class PhoneAppsTest {

    private static AppPackage app(String id, String uses) {
        return AppPackage.single(
            "local app = becom.app { api = 1, id = \"" + id + "\", name = \"" + id + "\", uses = { " + uses + " } }");
    }

    private static final PhoneApps.Origin HERE = PhoneApps.Origin.computer("0 64 0");

    /** A mod's app, at {@code version}. */
    private static AppManifest mod(String version) {
        return new AppManifest("examplemod_notes", "Notes", version, AppManifest.DEFAULT_ACCENT, "", "", 0);
    }

    private static final int JAVA_APP = 16 * 1024;

    private static PhoneApps phone(long storage) {
        PhoneApps apps = new PhoneApps();
        apps.setLimits(new AppLimits(16, 65536, 32, storage, JAVA_APP, 1024, 32));
        return apps;
    }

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
                .withAllowed(Use.NET, false));

        apps.install(app("notes", "\"net\""), "Alex", HERE, 0);

        assertFalse(
            apps.get("notes")
                .allows(Use.NET));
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
            chat.withAllowed(Use.BACKGROUND, false)
                .background());
    }

    @Test
    void an_app_that_doesnt_declare_background_never_has_it() {
        PhoneApps apps = new PhoneApps();
        apps.install(app("notes", ""), "Alex", HERE, 0);

        assertFalse(
            apps.get("notes")
                .withAllowed(Use.BACKGROUND, true)
                .background());
    }

    @Test
    void an_install_that_doesnt_fit_the_disk_with_the_apps_files_is_full() {
        PhoneApps apps = new PhoneApps();
        apps.setLimits(new AppLimits(16, 65536, 32, 1000, 16384, 1024, 32));
        AppPackage notes = app("notes", "");

        PhoneApps.Installed result = apps.install(notes, "Alex", HERE, 1001 - notes.size());

        assertEquals(PhoneApps.Installed.FULL, result);
    }

    @Test
    void an_install_that_just_fits_the_disk_goes_in() {
        PhoneApps apps = new PhoneApps();
        apps.setLimits(new AppLimits(16, 65536, 32, 1000, 16384, 1024, 32));
        AppPackage notes = app("notes", "");

        PhoneApps.Installed result = apps.install(notes, "Alex", HERE, 1000 - notes.size());

        assertEquals(PhoneApps.Installed.NEW, result);
    }

    @Test
    void an_update_counts_its_new_size_in_place_of_its_old_one() {
        PhoneApps apps = new PhoneApps();
        AppPackage notes = app("notes", "");
        apps.setLimits(new AppLimits(16, 65536, 32, notes.size() + 10, 16384, 1024, 32));
        apps.install(notes, "Alex", HERE, 0);

        PhoneApps.Installed result = apps.install(app("notes", "\"net\""), "Alex", HERE, 0);

        assertEquals(PhoneApps.Installed.UPDATED, result);
    }

    @Test
    void a_java_app_weighs_java_app_kb_whatever_its_code() {
        PhoneApps apps = phone(1 << 20);

        apps.install(mod("1.0"), "examplemod", "Example Mod", PhoneApps.Origin.STORE, 0);

        assertEquals(JAVA_APP, apps.sizeOf(apps.get("examplemod_notes")));
    }

    @Test
    void a_lua_app_weighs_its_package() {
        PhoneApps apps = phone(1 << 20);
        AppPackage notes = app("notes", "");

        apps.install(notes, "Alex", HERE, 0);

        assertEquals(notes.size(), apps.sizeOf(apps.get("notes")));
    }

    @Test
    void a_java_install_that_doesnt_fit_the_disk_is_full() {
        PhoneApps apps = phone(JAVA_APP + 100);

        PhoneApps.Installed result = apps.install(mod("1.0"), "examplemod", "Example Mod", HERE, 101);

        assertEquals(PhoneApps.Installed.FULL, result);
    }

    @Test
    void a_java_install_that_just_fits_goes_in_as_its_mods_app() {
        PhoneApps apps = phone(JAVA_APP + 100);

        apps.install(mod("1.0"), "examplemod", "Example Mod", HERE, 100);

        PhoneApps.App notes = apps.get("examplemod_notes");
        assertEquals(
            List.of("examplemod", "Example Mod", "install"),
            List.of(notes.mod(), notes.author(), notes.start()));
    }

    @Test
    void a_mod_named_like_a_player_takes_no_lua_app_of_its_id() {
        PhoneApps apps = phone(1 << 20);
        apps.install(app("examplemod_notes", ""), "Steve", HERE, 0);

        assertEquals(
            PhoneApps.Installed.OTHER_AUTHOR,
            apps.install(mod("1.0"), "examplemod", "Steve", PhoneApps.Origin.STORE, 0));
    }

    @Test
    void a_new_version_of_a_java_app_updates_it_with_the_next_number() {
        PhoneApps apps = phone(1 << 20);
        apps.install(mod("1.0"), "examplemod", "Example Mod", PhoneApps.Origin.STORE, 0);
        apps.replace(
            apps.get("examplemod_notes")
                .started());

        boolean updated = apps.registered(mod("2.0"));

        PhoneApps.App notes = apps.get("examplemod_notes");
        assertEquals(
            List.of(true, "update", 2L, "2.0"),
            List.of(
                updated,
                notes.start(),
                notes.seq(),
                notes.manifest()
                    .version()));
    }

    @Test
    void the_same_version_of_a_java_app_is_no_update() {
        PhoneApps apps = phone(1 << 20);
        apps.install(mod("1.0"), "examplemod", "Example Mod", PhoneApps.Origin.STORE, 0);
        apps.replace(
            apps.get("examplemod_notes")
                .started());

        boolean updated = apps.registered(mod("1.0"));

        PhoneApps.App notes = apps.get("examplemod_notes");
        assertEquals(Arrays.asList(false, null, 1L), Arrays.asList(updated, notes.start(), notes.seq()));
    }

    @Test
    void a_crashed_java_app_starts_next_for_its_crash() {
        PhoneApps apps = phone(1 << 20);
        apps.install(mod("1.0"), "examplemod", "Example Mod", PhoneApps.Origin.STORE, 0);

        PhoneApps.App crashed = apps.get("examplemod_notes")
            .started()
            .crashed();

        assertEquals("crash", crashed.start());
    }

    @Test
    void the_disk_the_apps_take_counts_java_apps_at_their_weight() {
        PhoneApps apps = phone(1 << 20);
        AppPackage chat = app("chat", "");
        apps.install(chat, "Alex", HERE, 0);

        apps.install(mod("1.0"), "examplemod", "Example Mod", PhoneApps.Origin.STORE, 0);

        assertEquals(chat.size() + JAVA_APP, apps.size());
    }

    @Test
    void a_new_app_has_its_ordinary_uses_and_waits_for_a_grant_of_its_root_ones() {
        PhoneApps apps = new PhoneApps();

        apps.install(app("dialer", "\"net\", \"calls\""), "Alex", HERE, 0);

        PhoneApps.App dialer = apps.get("dialer");
        assertEquals(List.of(true, false), List.of(dialer.allows(Use.NET), dialer.allows(Use.CALLS)));
    }

    @Test
    void an_update_keeps_the_root_uses_granted_and_waits_for_a_grant_of_a_new_one() {
        PhoneApps apps = new PhoneApps();
        apps.install(app("dialer", "\"calls\""), "Alex", HERE, 0);
        apps.replace(
            apps.get("dialer")
                .granted(Use.CALLS.bit(), Use.CALLS.bit()));

        apps.install(app("dialer", "\"calls\", \"settings\""), "Alex", HERE, 0);

        PhoneApps.App dialer = apps.get("dialer");
        assertEquals(List.of(true, false), List.of(dialer.allows(Use.CALLS), dialer.allows(Use.SETTINGS)));
    }

    @Test
    void a_system_app_holds_a_root_use_its_new_version_adds() {
        PhoneApps apps = phone(1 << 20);
        apps.preinstall(List.of(system("becom_dialer")), "becom", "BeCom");

        apps.registered(
            new AppManifest(
                "becom_dialer",
                "becom_dialer",
                "2.0",
                AppManifest.DEFAULT_ACCENT,
                "",
                "",
                Use.CALLS.bit()));

        assertTrue(
            apps.get("becom_dialer")
                .allows(Use.CALLS));
    }

    /** BeCom's own app {@code id}, as the system preinstalls it. */
    private static AppManifest system(String id) {
        return new AppManifest(id, id, "1.0", AppManifest.DEFAULT_ACCENT, "", "", 0);
    }

    @Test
    void the_systems_apps_go_before_the_apps_installed_already_in_their_order() {
        PhoneApps apps = phone(1 << 20);
        apps.install(app("chat", ""), "Alex", HERE, 0);

        apps.preinstall(List.of(system("becom_dialer"), system("becom_signal")), "becom", "BeCom");

        assertEquals(
            List.of("becom_dialer", "becom_signal", "chat"),
            apps.all()
                .stream()
                .map(PhoneApps.App::id)
                .toList());
    }

    @Test
    void the_systems_apps_weigh_nothing_on_the_disk() {
        PhoneApps apps = phone(1 << 20);

        apps.preinstall(List.of(system("becom_dialer")), "becom", "BeCom");

        assertEquals(0, apps.size());
    }

    @Test
    void the_systems_apps_take_no_slot_of_apps_per_phone() {
        PhoneApps apps = new PhoneApps();
        apps.setLimits(new AppLimits(1, 65536, 32, 1 << 20, JAVA_APP, 1024, 32));
        apps.preinstall(List.of(system("becom_dialer"), system("becom_signal")), "becom", "BeCom");

        assertEquals(PhoneApps.Installed.NEW, apps.install(app("chat", ""), "Alex", HERE, 0));
    }

    @Test
    void preinstalling_again_installs_only_what_the_phone_lacks() {
        PhoneApps apps = phone(1 << 20);
        apps.preinstall(List.of(system("becom_signal")), "becom", "BeCom");
        long seq = apps.get("becom_signal")
            .seq();

        apps.preinstall(List.of(system("becom_dialer"), system("becom_signal")), "becom", "BeCom");

        assertEquals(
            seq,
            apps.get("becom_signal")
                .seq(),
            "Signal kept as it was");
        assertEquals(
            List.of("becom_dialer", "becom_signal"),
            apps.all()
                .stream()
                .map(PhoneApps.App::id)
                .toList());
    }

    @Test
    void a_main_lua_without_a_manifest_isnt_an_app() {
        PhoneApps apps = new PhoneApps();

        assertEquals(PhoneApps.Installed.NOT_AN_APP, apps.install(AppPackage.single("print('hi')"), "Alex", HERE, 0));
    }
}
