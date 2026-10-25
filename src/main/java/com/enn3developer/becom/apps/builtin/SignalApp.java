package com.enn3developer.becom.apps.builtin;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToDoubleFunction;

import com.enn3developer.becom.api.AppContext;
import com.enn3developer.becom.api.Handlers;
import com.enn3developer.becom.api.Key;
import com.enn3developer.becom.api.Manifest;
import com.enn3developer.becom.api.Msg;
import com.enn3developer.becom.api.Page;
import com.enn3developer.becom.api.PhoneApp;
import com.enn3developer.becom.api.State;
import com.enn3developer.becom.api.Sys;
import com.enn3developer.becom.api.Tone;
import com.enn3developer.becom.api.Ui;

/**
 * Signal (docs/app-api.md §9.1): the Signal Analyzer's readout for the phone's band where its holder stands, read each
 * second it's on screen. The phone's level in big bars, how many dB the band's link keeps and what the service comes
 * through; then a bar a term: what the link starts with, each loss it suffers, the biggest first, and what's left. An
 * ME Phone in its network's range gets Max whatever the weather or walls, so it has no terms to show.
 */
final class SignalApp implements PhoneApp {

    static final String ID = "becom_signal";

    // What phone.radio() and phone.signal() said last: nothing till the page first reads them.
    private static final Key<AppContext.Radio> RADIO = Key.of("radio", AppContext.Radio.CODEC, null);
    private static final Key<AppContext.Signal> SERVICE = Key.of("service", AppContext.Signal.CODEC, null);
    private static final Msg<Void> READ = Msg.on(ID, "read");

    /** A loss: how many dB of it there are, its name, its tone, and the Signal Analyzer's icon for it. */
    private record Loss(ToDoubleFunction<AppContext.Losses> dB, String name, Tone tone, String... icon) {}

    private static final List<Loss> LOSSES = List.of(
        new Loss(
            AppContext.Losses::distance,
            "Distance",
            Tone.BAD,
            "........",
            "........",
            "#......#",
            "########",
            "########",
            "#......#",
            "........",
            "........"),
        new Loss(
            AppContext.Losses::terrain,
            "Terrain",
            Tone.WARN,
            "........",
            "...##...",
            "..####..",
            "..####..",
            ".######.",
            ".######.",
            "########",
            "........"),
        new Loss(
            AppContext.Losses::cover,
            "Cover",
            Tone.DIM,
            "...##...",
            "..####..",
            ".######.",
            "########",
            ".#....#.",
            ".#....#.",
            ".######.",
            "........"),
        new Loss(
            AppContext.Losses::weather,
            "Weather",
            Tone.INFO,
            "..###...",
            ".#####..",
            "########",
            "########",
            "........",
            ".#..#..#",
            "#..#..#.",
            "........"),
        new Loss(
            AppContext.Losses::noise,
            "Noise",
            Tone.PLAIN,
            "........",
            "........",
            "#...#...",
            ".#.#.#.#",
            "..#...#.",
            "........",
            "........",
            "........"));

    @Override
    public Manifest manifest() {
        return Manifest.builder(ID, "Signal")
            .about("What the phone's band reads where you stand, and what it loses on its way.")
            .accent(0x1f7f8f)
            .icon("........", ".....f..", ".....f..", "...f.f..", "...f.f..", ".f.f.f..", ".f.f.f..", "........")
            .build();
    }

    @Override
    public void handlers(Handlers h) {
        h.handle(Sys.APP_OPEN, (ctx, state, msg) -> {
            ctx.timer()
                .every(Duration.ofSeconds(1), READ, "read");
            read(ctx, state);
        });
        h.handle(READ, (ctx, state, msg) -> read(ctx, state));
    }

    private static void read(AppContext ctx, State state) {
        States.keep(
            state,
            RADIO,
            ctx.phone()
                .radio());
        States.keep(
            state,
            SERVICE,
            ctx.phone()
                .signal());
    }

    @Override
    public Page view(State state) {
        AppContext.Radio r = state.get(RADIO);
        AppContext.Signal signal = state.get(SERVICE);
        if (r == null || signal == null) return Ui.page("Signal");
        int service = signal.level();
        String network = r.network();
        boolean viaMe = !network.isEmpty() && r.inRange();
        boolean terms = !viaMe && r.served();
        Ui.Big big = Ui.big(service == 0 ? "No service" : Words.level(service))
            .tone(Words.tone(service));
        if (terms) big.sub(Math.round(r.snr()) + " dB");
        Page page = Ui.page(
            "Signal",
            Ui.row(
                Ui.bars(service)
                    .big(true),
                big),
            Ui.text(Words.service(service, r.via(), r.viaTier(), network))
                .tone(Words.tone(service)));
        if (!network.isEmpty() && !r.inRange()) page.add(
            Ui.text("\"" + network + "\" out of range")
                .small(true)
                .tone(Tone.DIM));
        if (viaMe) return page;
        Ui.Section phones = Ui.section("Phones (UHF)");
        if (terms) phones.add(terms(r));
        else phones.add(
            Ui.text("No antenna or satellites in reach")
                .tone(Tone.BAD));
        return page.add(phones);
    }

    /** A reading's terms: what the link starts with, each loss it suffers, biggest first, and what's left. */
    private static List<Ui.Widget<?>> terms(AppContext.Radio r) {
        double budget = r.budget();
        AppContext.Losses losses = r.losses();
        List<Ui.Widget<?>> rows = new ArrayList<>();
        rows.add(
            Ui.share(r.sky() ? "Satellites" : "Budget", 1)
                .label(String.valueOf(Math.round(budget)))
                .tone(Tone.DIM));
        List<Loss> biggest = new ArrayList<>(LOSSES);
        biggest.sort(
            Comparator.comparingDouble(
                (Loss loss) -> loss.dB()
                    .applyAsDouble(losses))
                .reversed());
        for (Loss loss : biggest) {
            double dB = loss.dB()
                .applyAsDouble(losses);
            if (Math.round(dB) <= 0) continue;
            rows.add(
                Ui.share(loss.name(), share(dB, budget))
                    .image(loss.icon())
                    .label(String.valueOf(-Math.round(dB)))
                    .tone(loss.tone()));
        }
        int level = r.level();
        double snr = r.snr();
        rows.add(
            Ui.share("= " + Words.level(level), share(Math.max(0, snr), budget))
                .label(String.valueOf(Math.round(snr)))
                .tone(Words.tone(level)));
        return rows;
    }

    private static double share(double dB, double budget) {
        return budget > 0 ? Math.min(1, dB / budget) : 0;
    }
}
