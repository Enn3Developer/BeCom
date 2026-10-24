package com.enn3developer.becom.logic.app;

/**
 * What a Java app keeps between its rounds on one phone (docs/app-api.md §1.4): what a Lua app keeps in its phone's
 * machine, kept by the host instead, so it outlives sleep and server restarts as Lua's does. That is its state,
 * encoded, null until its next cold start makes it; its {@code timer.every}s; and whether it was told it's on screen.
 * A cold start wipes the state and the timers. What it was told stays, as BeCom OS keeps what it told an app it drops.
 */
public final class AppMemory {

    private byte[] state;
    private boolean shown;
    private Everies everies = new Everies();

    /** Its state, encoded; null when it cold-starts next. */
    public byte[] state() {
        return state;
    }

    public void setState(byte[] state) {
        this.state = state;
    }

    /** Whether it was told it's on screen: it heard {@code app.open} last, not {@code app.close}. */
    public boolean shown() {
        return shown;
    }

    public void setShown(boolean shown) {
        this.shown = shown;
    }

    public Everies everies() {
        return everies;
    }

    /** Its timers as a round left them: each round changes a copy of its own, off the server thread. */
    public void setEveries(Everies everies) {
        this.everies = everies;
    }

    /** Whether it has started since its last cold start, and has a state. */
    public boolean started() {
        return state != null;
    }

    /** It cold-starts next: its state and its timers go; whether it was told it's on screen stays. */
    public void wipe() {
        state = null;
        everies.clear();
    }

    /** Whether there's nothing to keep. */
    public boolean isEmpty() {
        return state == null && !shown && everies.isEmpty();
    }
}
