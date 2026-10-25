package com.enn3developer.becom.apps.builtin;

import java.util.List;

import com.enn3developer.becom.api.BeComApps;

/**
 * BeCom's own apps (docs/app-api.md §9.1): Java apps on the public API alone, like any mod's, registered by BeCom in
 * its init. Every unrooted phone has them, in this order, before its other apps.
 */
public final class BuiltIns {

    /** The call app of an unrooted phone (docs/app-api.md §9.3). */
    public static final String DIALER = "becom_dialer";
    public static final List<String> IDS = List
        .of(DIALER, ContactsApp.ID, RecentApp.ID, SignalApp.ID, SettingsApp.ID, AppStoreApp.ID);

    private BuiltIns() {}

    /** Registers them: in BeCom's init, as BeComApps takes a mod's apps. */
    public static void register() {
        BeComApps.register(new AppStoreApp());
        BeComApps.register(new ContactsApp());
        BeComApps.register(new DialerApp());
        BeComApps.register(new RecentApp());
        BeComApps.register(new SettingsApp());
        BeComApps.register(new SignalApp());
    }
}
