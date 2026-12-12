package com.enn3developer.becom.client.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.SplittableRandom;

import org.junit.jupiter.api.Test;

import com.enn3developer.gtnhvoice.api.client.VoiceFormat;

/** A worse line sounds worse inside the voice's band, and adds nothing outside it. */
class LineStageTest {

    private static final double RATE = VoiceFormat.SAMPLE_RATE;
    private static final List<LineProfile> ALL = List.of(
        LineProfile.CALL_HIGH,
        LineProfile.CALL_MEDIUM,
        LineProfile.CALL_LOW,
        LineProfile.RADIO_MEDIUM,
        LineProfile.RADIO_LOW);

    @Test
    void nothing_comes_out_above_the_band_not_even_the_hiss() {
        for (LineProfile profile : ALL) {
            // A loud tone well above the band, so the drive and the codec are at work on it.
            double above = Math.min(profile.lowPassHz() * 2.2, 20_000);
            double[] out = run(profile, tone(above, -6, 1.0));
            double leak = goertzelDb(out, above);
            assertTrue(leak < -70, profile + ": a tone at " + above + " Hz leaks at " + leak + " dBFS");
        }
    }

    @Test
    void the_codec_leaves_no_images_of_the_voice_above_4_kHz() {
        // A telephone at 8 kHz mirrors 3 kHz to 5 kHz unless the way back to 48 kHz filters it away.
        double[] out = run(LineProfile.CALL_MEDIUM, tone(3000, -10, 1.0));
        double voice = goertzelDb(out, 3000);
        double image = goertzelDb(out, 5000);
        assertTrue(voice - image > 40, "the image at 5 kHz is only " + (voice - image) + " dB under the voice");
    }

    @Test
    void the_voice_in_the_band_keeps_about_its_loudness() {
        for (LineProfile profile : ALL) {
            double[] out = run(profile, tone(1000, -20, 1.0));
            double level = goertzelDb(out, 1000);
            assertTrue(level > -24 && level < -10, profile + ": 1 kHz at -20 dBFS comes out at " + level);
        }
    }

    @Test
    void a_worse_line_hisses_louder_and_is_narrower() {
        List<List<LineProfile>> bestToWorst = List.of(
            List.of(LineProfile.CALL_HIGH, LineProfile.CALL_MEDIUM, LineProfile.CALL_LOW),
            List.of(LineProfile.RADIO_MEDIUM, LineProfile.RADIO_LOW));
        for (List<LineProfile> kind : bestToWorst) {
            for (int i = 1; i < kind.size(); i++) {
                LineProfile better = kind.get(i - 1);
                LineProfile worse = kind.get(i);
                double betterHiss = rmsDb(run(better, new double[(int) RATE]));
                double worseHiss = rmsDb(run(worse, new double[(int) RATE]));
                assertTrue(
                    worseHiss > betterHiss + 6,
                    worse + " hisses at " + worseHiss + ", " + better + " at " + betterHiss);
                assertTrue(worse.lowPassHz() - worse.highPassHz() < better.lowPassHz() - better.highPassHz());
            }
        }
    }

    @Test
    void the_hiss_is_as_loud_as_the_profile_says() {
        for (LineProfile profile : ALL) {
            double hiss = rmsDb(run(profile, new double[(int) RATE]));
            assertEquals(profile.hissDbfs(), hiss, 1.5, profile.toString());
        }
    }

    @Test
    void a_full_scale_voice_never_goes_over_full_scale() {
        for (LineProfile profile : ALL) {
            double[] square = new double[(int) RATE];
            for (int i = 0; i < square.length; i++) square[i] = (i / 40) % 2 == 0 ? 1 : -1;
            for (double y : run(profile, square)) assertTrue(Math.abs(y) <= 1, profile + ": " + y);
        }
    }

    @Test
    void fewer_codec_bits_are_a_coarser_codec() {
        double eight = codecError(8);
        double five = codecError(5);
        // 8-bit mu-law is a telephone exchange's: half a step of 1/127 in the log domain, ln(256) / 254, about 2.2%.
        assertTrue(eight < 0.025, "8 bits err by " + eight);
        assertTrue(five > eight * 4, "5 bits err by " + five + ", 8 by " + eight);
    }

    private static double codecError(int bits) {
        LineStage stage = new LineStage(new LineProfile(300, 3400, bits, 0, Double.NEGATIVE_INFINITY, 0));
        double worst = 0;
        for (double x = 0.05; x <= 1; x += 0.001) worst = Math.max(worst, Math.abs(stage.mulaw(x) - x) / x);
        return worst;
    }

    private static double[] run(LineProfile profile, double[] in) {
        LineStage stage = new LineStage(profile, new SplittableRandom(42));
        double[] out = new double[in.length];
        for (int i = 0; i < in.length; i++) out[i] = stage.step(in[i]);
        // The filters' start is not the line's sound.
        return java.util.Arrays.copyOfRange(out, out.length / 4, out.length);
    }

    private static double[] tone(double hz, double dbfs, double seconds) {
        double amplitude = Math.pow(10, dbfs / 20);
        double[] x = new double[(int) (seconds * RATE)];
        for (int i = 0; i < x.length; i++) x[i] = amplitude * Math.sin(2 * Math.PI * hz * i / RATE);
        return x;
    }

    /** The amplitude of {@code hz} in {@code x}, as the dBFS of the sine it would be. */
    private static double goertzelDb(double[] x, double hz) {
        double w = 2 * Math.PI * hz / RATE;
        double coefficient = 2 * Math.cos(w);
        double s1 = 0;
        double s2 = 0;
        for (double v : x) {
            double s = v + coefficient * s1 - s2;
            s2 = s1;
            s1 = s;
        }
        double power = s1 * s1 + s2 * s2 - coefficient * s1 * s2;
        double amplitude = 2 * Math.sqrt(Math.max(power, 0)) / x.length;
        return 20 * Math.log10(Math.max(amplitude, 1e-12));
    }

    private static double rmsDb(double[] x) {
        double sum = 0;
        for (double v : x) sum += v * v;
        return 10 * Math.log10(Math.max(sum / x.length, 1e-24));
    }
}
