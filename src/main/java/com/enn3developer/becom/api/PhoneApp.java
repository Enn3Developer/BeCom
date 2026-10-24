package com.enn3developer.becom.api;

/**
 * A phone app written in Java (docs/app-api.md §3.2), registered with {@link BeComApps#register}. One instance runs
 * the app on every phone, so it keeps nothing of a phone's in its fields: that's its {@link State}.
 */
public interface PhoneApp {

    /** What it says about itself; read once, at registration. */
    Manifest manifest();

    /** Says which messages it handles; called once, at registration. */
    void handlers(Handlers handlers);

    /** Its screen, drawn from {@code state} alone. It gets no context: it draws, and can't call effects. */
    Page view(State state);

    /** Its HUD panels (docs/app-api.md §8.6), drawn from {@code state} alone; it needs the {@code hud} use. */
    default Hud hud(State state) {
        return Hud.NONE;
    }
}
