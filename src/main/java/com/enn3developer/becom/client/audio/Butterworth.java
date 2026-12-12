package com.enn3developer.becom.client.audio;

import com.enn3developer.gtnhvoice.api.client.VoiceFormat;

/**
 * An even-order Butterworth low-pass or high-pass, as a cascade of RBJ-cookbook biquads with the Butterworth pole
 * Qs. GTNH Voice's own filters are 2nd order, 12 dB an octave, too gentle to make a band: a 4 kHz low-pass of that
 * order still lets 18 kHz through at -30 dB. Order 8 is 48 dB an octave, which is what makes a line sound narrow.
 * <p>
 * One instance per voice source: the sections hold its delay lines. Stepped by one thread.
 */
final class Butterworth {

    private final double[] coefficients;
    private final double[] state;

    private Butterworth(double[] coefficients) {
        this.coefficients = coefficients;
        this.state = new double[coefficients.length / 5 * 4];
    }

    static Butterworth lowPass(double hz, int order) {
        return build(hz, order, false, VoiceFormat.SAMPLE_RATE);
    }

    static Butterworth highPass(double hz, int order) {
        return build(hz, order, true, VoiceFormat.SAMPLE_RATE);
    }

    private static Butterworth build(double hz, int order, boolean high, double rate) {
        if (order < 2 || order % 2 != 0) throw new IllegalArgumentException("order must be even and >= 2: " + order);
        if (!(hz > 0) || hz >= rate / 2) throw new IllegalArgumentException("cutoff out of range: " + hz);
        int sections = order / 2;
        double[] c = new double[sections * 5];
        double w0 = 2 * Math.PI * hz / rate;
        double cos = Math.cos(w0);
        double sin = Math.sin(w0);
        for (int k = 0; k < sections; k++) {
            // The poles of an order-n Butterworth sit at angles (2k + 1) pi / 2n: each pair is a section of this Q.
            double q = 1 / (2 * Math.cos(Math.PI * (2 * k + 1) / (2 * order)));
            double alpha = sin / (2 * q);
            double a0 = 1 + alpha;
            double b0 = high ? (1 + cos) / 2 : (1 - cos) / 2;
            double b1 = high ? -(1 + cos) : 1 - cos;
            c[k * 5] = b0 / a0;
            c[k * 5 + 1] = b1 / a0;
            c[k * 5 + 2] = b0 / a0;
            c[k * 5 + 3] = -2 * cos / a0;
            c[k * 5 + 4] = (1 - alpha) / a0;
        }
        return new Butterworth(c);
    }

    double step(double x) {
        double[] c = coefficients;
        double[] s = state;
        for (int ci = 0, si = 0; ci < c.length; ci += 5, si += 4) {
            // Direct form I: x1, x2, y1, y2 per section.
            double y = c[ci] * x + c[ci + 1] * s[si]
                + c[ci + 2] * s[si + 1]
                - c[ci + 3] * s[si + 2]
                - c[ci + 4] * s[si + 3];
            s[si + 1] = s[si];
            s[si] = x;
            s[si + 3] = s[si + 2];
            s[si + 2] = y;
            x = y;
        }
        return x;
    }
}
