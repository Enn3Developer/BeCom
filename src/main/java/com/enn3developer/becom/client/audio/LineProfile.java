package com.enn3developer.becom.client.audio;

/**
 * What a line does to a voice at one level. A worse line is narrower, carries the voice through a coarser codec and
 * hisses louder, and everything it adds stays inside the band the line carries: the hiss is filtered to the band
 * and the codec's grit is made at 8 kHz, where a telephone makes it, so nothing fizzes above the voice. Makeup gain
 * brings each level back near the loudness the speaker had, so a worse line sounds worse, not quieter.
 *
 * @param highPassHz the bottom of the band (4th-order high-pass)
 * @param lowPassHz  the top of the band (8th-order low-pass, the codec's anti-alias filter when there is one)
 * @param codecBits  0 for no codec; otherwise the voice is resampled to 8 kHz, mu-law coded at this many bits and
 *                   brought back to 48 kHz, as a telephone exchange does at 8 bits; fewer bits are a worse codec
 * @param drive      0 for none; otherwise how hard the voice is driven into saturation, a radio's compression
 * @param hissDbfs   the level of the line's hiss, in dB under full scale, or negative infinity for none
 * @param makeupDb   the gain that brings the band-limited voice back near the speaker's loudness
 */
public record LineProfile(double highPassHz, double lowPassHz, int codecBits, double drive, double hissDbfs,
    double makeupDb) {

    /** A wideband call, HD voice: a full voice with the lows and the air cut, no codec grit, the faintest hiss. */
    public static final LineProfile CALL_HIGH = new LineProfile(120, 7000, 0, 0, -68, 1);
    /** The telephone everyone knows: 300 Hz to 3.4 kHz through an 8-bit exchange, a quiet hiss. */
    public static final LineProfile CALL_MEDIUM = new LineProfile(300, 3400, 8, 0, -56, 3);
    /** A bad line: narrower, a coarse codec, a hiss you hear under the voice. The server adds the dropouts. */
    public static final LineProfile CALL_LOW = new LineProfile(450, 2600, 5, 0, -40, 4);
    /** A clear radio channel: narrow, compressed, a little hiss. */
    public static final LineProfile RADIO_MEDIUM = new LineProfile(300, 3000, 0, 2, -50, -2);
    /** A weak radio channel: narrower, driven hard, the hiss of a signal near the noise. */
    public static final LineProfile RADIO_LOW = new LineProfile(450, 2500, 0, 3.5, -36, -3);

    public LineProfile {
        if (!(highPassHz > 0) || !(lowPassHz > highPassHz)) {
            throw new IllegalArgumentException(
                "band must be 0 < high-pass < low-pass: " + highPassHz + ", " + lowPassHz);
        }
        if (codecBits != 0 && (codecBits < 3 || codecBits > 8)) {
            throw new IllegalArgumentException("codecBits must be 0 or 3..8: " + codecBits);
        }
        if (codecBits != 0 && lowPassHz >= 3800) {
            throw new IllegalArgumentException("a codec at 8 kHz carries nothing above 3.8 kHz: " + lowPassHz);
        }
        if (drive < 0) throw new IllegalArgumentException("drive must be >= 0: " + drive);
    }
}
