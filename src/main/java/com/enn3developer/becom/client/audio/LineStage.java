package com.enn3developer.becom.client.audio;

import java.util.SplittableRandom;

import com.enn3developer.gtnhvoice.api.client.IPcmChain;
import com.enn3developer.gtnhvoice.api.client.VoiceFormat;

/**
 * A voice through a line of one {@link LineProfile}: the band, then the codec or the drive, the makeup gain, the
 * hiss, and a soft limit so the makeup never clips. One instance per voice source, as {@link IPcmChain#stage} makes
 * them; stepped by the source's decode thread alone.
 * <p>
 * The codec is a telephone's: the voice is filtered under 4 kHz, kept every sixth sample (8 kHz), mu-law coded, and
 * brought back to 48 kHz by a filter that takes the images away. Coding at 8 kHz is what keeps the codec's grit
 * inside the band, where the ear takes it for a phone, instead of spread to 24 kHz as a fizz.
 */
public final class LineStage implements IPcmChain.Stage {

    // 48 kHz over 6 is the codec's 8 kHz.
    static final int CODEC_DECIMATION = 6;
    private static final int BAND_ORDER_LOW = 4;
    private static final int BAND_ORDER_HIGH = 12;
    // Where the voice is bent before the band, and the most it reaches there.
    private static final double BAND_KNEE = 0.5;
    private static final double BAND_CEILING = 0.65;
    private static final double SAFETY_KNEE = 0.9;
    private static final double MU = 255;
    private static final double LOG1P_MU = Math.log1p(MU);

    private final Butterworth highPass;
    private final Butterworth lowPass;
    // The codec's: the interpolation filter after the 8 kHz samples, and where in the six samples this one is.
    private final Butterworth interpolate;
    private final double codecSteps;
    private int phase;

    private final double driveNorm;
    private final double drive;
    private final double makeup;

    private final SplittableRandom random;
    private final double hissAmplitude;
    private final Butterworth hissHighPass;
    private final Butterworth hissLowPass;

    public LineStage(LineProfile profile) {
        this(profile, new SplittableRandom());
    }

    LineStage(LineProfile profile, SplittableRandom random) {
        this.random = random;
        highPass = Butterworth.highPass(profile.highPassHz(), BAND_ORDER_LOW);
        lowPass = Butterworth.lowPass(profile.lowPassHz(), BAND_ORDER_HIGH);
        if (profile.codecBits() > 0) {
            interpolate = Butterworth.lowPass(profile.lowPassHz(), BAND_ORDER_HIGH);
            codecSteps = (1 << profile.codecBits() - 1) - 1;
        } else {
            interpolate = null;
            codecSteps = 0;
        }
        drive = profile.drive();
        driveNorm = drive > 0 ? 1 / Math.tanh(drive) : 1;
        makeup = Math.pow(10, profile.makeupDb() / 20);
        if (Double.isFinite(profile.hissDbfs())) {
            // Uniform noise in [-a, a] has an RMS of a / sqrt(3), and the band keeps its width over 24 kHz of it.
            double band = profile.lowPassHz() - profile.highPassHz();
            hissAmplitude = Math.pow(10, profile.hissDbfs() / 20) * Math.sqrt(3)
                * Math.sqrt(VoiceFormat.SAMPLE_RATE / 2.0 / band);
            hissHighPass = Butterworth.highPass(profile.highPassHz(), BAND_ORDER_LOW);
            hissLowPass = Butterworth.lowPass(profile.lowPassHz(), BAND_ORDER_HIGH);
        } else {
            hissAmplitude = 0;
            hissHighPass = null;
            hissLowPass = null;
        }
    }

    @Override
    public double step(double x) {
        double y = highPass.step(x);
        // The drive and the limit bend the wave, and a bent wave has harmonics up to 24 kHz: both come before the
        // low-pass, as a radio compresses before its transmit filter, so the band takes the harmonics away.
        if (drive > 0) y = Math.tanh(drive * y) * driveNorm;
        // Bent under the band's ceiling, so the filters' overshoot, the codec's steps and the hiss still fit under 1.
        y = limit(y * makeup, BAND_KNEE, BAND_CEILING);
        y = lowPass.step(y);
        if (interpolate != null) {
            // Every sixth sample is the 8 kHz one the codec carries; the rest are zeros the filter fills in, scaled
            // by six for the energy the zeros leave out.
            double kept = phase == 0 ? mulaw(y) * CODEC_DECIMATION : 0;
            phase = phase + 1 == CODEC_DECIMATION ? 0 : phase + 1;
            y = interpolate.step(kept);
        }
        if (hissAmplitude > 0) {
            double white = (random.nextDouble() * 2 - 1) * hissAmplitude;
            y += hissLowPass.step(hissHighPass.step(white));
        }
        // Only a safety: a bend here is after the band and would spread over 24 kHz, so the levels keep under it.
        return limit(y, SAFETY_KNEE, 1);
    }

    /** A mu-law round trip at the profile's bits: compress, quantize, expand. */
    double mulaw(double x) {
        double magnitude = Math.min(1, Math.abs(x));
        double compressed = Math.log1p(MU * magnitude) / LOG1P_MU;
        double quantized = Math.round(compressed * codecSteps) / codecSteps;
        return Math.signum(x) * (Math.pow(1 + MU, quantized) - 1) / MU;
    }

    /** Leaves the voice alone under the knee and bends the rest smoothly under the ceiling. */
    static double limit(double x, double knee, double ceiling) {
        double a = Math.abs(x);
        if (a <= knee) return x;
        double room = ceiling - knee;
        return Math.signum(x) * (knee + room * Math.tanh((a - knee) / room));
    }
}
