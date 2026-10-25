package com.enn3developer.becom.apps;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import com.enn3developer.becom.gui.PhoneView;
import com.enn3developer.becom.logic.radio.RadioModel;
import com.enn3developer.becom.packet.AnalyzerPacket;
import com.enn3developer.becom.server.BeComServer;
import com.enn3developer.becom.server.PhoneScreenActions;
import com.enn3developer.becom.server.RadioService;

/**
 * {@code phone.radio()} (docs/app-api.md §6.2): the Signal Analyzer's reading for the phone's band where its holder
 * is, and what the phone's service comes through. It's read once a second a phone at most, as the analyzer reads.
 */
final class RadioUse {

    private static final String[] LEVELS = { "none", "low", "medium", "high", "max" };

    private record Read(long tick, Map<Object, Object> radio) {}

    private final RadioService radio;
    private final AppClock clock;
    private final Map<Integer, Read> read = new HashMap<>();

    RadioUse(RadioService radio, AppClock clock) {
        this.radio = radio;
        this.clock = clock;
    }

    void snapshot(int number, Map<Object, Object> s, SystemUses.Holding h) {
        Read last = read.get(number);
        if (last == null || clock.ticks() - last.tick() >= AppClock.TICKS_PER_SECOND) {
            last = new Read(clock.ticks(), reading(number, h));
            read.put(number, last);
        }
        s.put("radio", last.radio());
    }

    private Map<Object, Object> reading(int number, SystemUses.Holding h) {
        AnalyzerPacket.Reading r = h.player() == null ? AnalyzerPacket.Reading.NONE
            : radio.reading(h.player())
                .phone();
        RadioModel.Losses losses = r.losses();
        Map<Object, Object> out = new LinkedHashMap<>();
        out.put("served", r.served());
        out.put("sky", r.sky());
        out.put("tier", (long) r.tier());
        out.put("budget", r.served() ? losses.budget() : 0.0);
        out.put("snr", r.served() ? losses.snr() : 0.0);
        out.put(
            "level",
            (long) r.level()
                .ordinal());
        out.put(
            "name",
            LEVELS[r.level()
                .ordinal()]);
        Map<Object, Object> lost = new LinkedHashMap<>();
        lost.put("distance", r.distance());
        lost.put("terrain", r.terrain());
        lost.put("cover", r.cover());
        lost.put("weather", r.weather());
        lost.put("noise", r.noise());
        out.put("losses", lost);
        BeComServer becom = BeComServer.get();
        PhoneView.Via via = becom == null ? PhoneView.Via.NONE : PhoneScreenActions.viaOf(becom, number);
        out.put("via", switch (via.kind()) {
            case ANTENNA -> "antenna";
            case SATELLITES -> "satellites";
            case ME_NETWORK -> "me";
            case NONE -> "none";
        });
        out.put("via_tier", (long) via.tier());
        out.put("network", h.stack() == null ? "" : PhoneScreenActions.meNetwork(h.stack()));
        out.put("in_range", becom != null && PhoneScreenActions.inMeRange(becom, number));
        return out;
    }

    void forget(int number) {
        read.remove(number);
    }
}
