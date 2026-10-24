package com.enn3developer.becom.apps;

import net.minecraft.server.MinecraftServer;

/**
 * The app services' shared time and version: server ticks since the services started, the world's days, and the
 * version phone screens watch, which goes up whenever anything they show of apps changes.
 */
final class AppClock {

    static final int TICKS_PER_SECOND = 20;
    static final long TICKS_PER_DAY = 24_000;

    private final MinecraftServer server;
    private long ticks;
    private long version;

    AppClock(MinecraftServer server) {
        this.server = server;
    }

    long ticks() {
        return ticks;
    }

    void tick() {
        ticks++;
    }

    long version() {
        return version;
    }

    void changed() {
        version++;
    }

    /** The world's day, as /time sets it: for the apps' daily stats and the mirrors' daily counts. */
    long day() {
        return server.worldServers.length == 0 ? 0 : server.worldServers[0].getWorldTime() / TICKS_PER_DAY;
    }

    /** Of the world's total time, which /time set doesn't turn back: for forgetting computers. */
    long totalDay() {
        return server.worldServers.length == 0 ? 0 : server.worldServers[0].getTotalWorldTime() / TICKS_PER_DAY;
    }

    /** The world's total time, which clients have too. */
    long worldTime() {
        return server.worldServers.length == 0 ? 0 : server.worldServers[0].getTotalWorldTime();
    }
}
