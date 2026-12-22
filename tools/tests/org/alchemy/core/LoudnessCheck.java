package org.alchemy.core;

/** Loud enough for social: EBU R128 loudness in Java, one steady gain, a look-ahead limiter */
public class LoudnessCheck {

    static int bad;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            bad++;
        }
    }

    static final int R = 44100;

    static float[] sine(double amp, double hz, double secs) {
        float[] x = new float[(int) (R * secs)];
        for (int i = 0; i < x.length; i++) {
            x[i] = (float) (amp * Math.sin(2 * Math.PI * hz * i / R));
        }
        return x;
    }

    static float peak(float[] x) {
        float p = 0;
        for (float v : x) {
            p = Math.max(p, Math.abs(v));
        }
        return p;
    }

    /** something like a quiet mix: a bass line, a hat every beat, a pad that swells */
    static float[] music(double amp, double secs) {
        float[] x = new float[(int) (R * secs)];
        java.util.Random rnd = new java.util.Random(7);
        for (int i = 0; i < x.length; i++) {
            double t = i / (double) R, beat = t % 0.5;
            double bass = 0.6 * Math.sin(2 * Math.PI * 55 * t) * Math.exp(-beat * 6);
            double hat = beat < 0.03 ? (rnd.nextDouble() * 2 - 1) * 0.9 * (1 - beat / 0.03) : 0;
            double pad = 0.25 * Math.sin(2 * Math.PI * 330 * t) * (0.5 + 0.5 * Math.sin(2 * Math.PI * t / 4));
            x[i] = (float) (amp * (bass + hat + pad));
        }
        return x;
    }

    public static void main(String[] args) {
        // the standard's own check: a 997 Hz sine at full scale, one channel, reads -3.01 LUFS
        need(Math.abs(AlcLoudness.integrated(sine(1, 997, 5), R) - -3.01) < 0.1, "997 Hz at full scale: -3.01 LUFS ("
                + AlcLoudness.integrated(sine(1, 997, 5), R) + ")");
        need(Math.abs(AlcLoudness.integrated(sine(0.1, 997, 5), R) - -23.01) < 0.1, "and 20 dB down: -23.01 LUFS");
        need(AlcLoudness.integrated(new float[R * 5], R) == Double.NEGATIVE_INFINITY, "silence has no loudness");
        // a quiet clip (about -33 LUFS, like the stream's clip 2) comes up to the target
        float[] q = music(0.03, 20);
        double before = AlcLoudness.integrated(q, R);
        AlcLoudness.Result r = AlcLoudness.makeLoud(q, R);
        double after = AlcLoudness.integrated(q, R);
        need(before < -30, "a quiet clip to start with: " + before);
        need(r.raised && Math.abs(after - AlcLoudness.TARGET) < 0.5, "raised to the target: " + after + " (" + r + ")");
        need(peak(q) <= AlcLoudness.CEILING + 1e-4f, "peaks held under the ceiling: " + peak(q));
        // already loud: brought down, not up
        float[] l = music(1.4, 10);
        AlcLoudness.makeLoud(l, R);
        need(Math.abs(AlcLoudness.integrated(l, R) - AlcLoudness.TARGET) < 0.5 && peak(l) <= AlcLoudness.CEILING + 1e-4f,
                "a loud clip comes down to the target: " + AlcLoudness.integrated(l, R));
        // silence (or near it) is left alone: its noise isn't raised 40 dB
        float[] s = sine(0.0002, 200, 10);
        float[] s0 = s.clone();
        AlcLoudness.Result rs = AlcLoudness.makeLoud(s, R);
        need(!rs.raised && java.util.Arrays.equals(s, s0) && rs.note().length() > 0, "near silence is left alone: " + rs.note());
        // the limiter doesn't click: no sample-to-sample jump bigger than the music's own
        float[] c = music(0.03, 10);
        float maxStepIn = 0;
        for (int i = 1; i < c.length; i++) {
            maxStepIn = Math.max(maxStepIn, Math.abs(c[i] - c[i - 1]));
        }
        AlcLoudness.Result rc = AlcLoudness.makeLoud(c, R);
        float maxStepOut = 0;
        for (int i = 1; i < c.length; i++) {
            maxStepOut = Math.max(maxStepOut, Math.abs(c[i] - c[i - 1]));
        }
        need(maxStepOut <= maxStepIn * rc.gain * 1.05f, "no clicks from the limiter (" + maxStepOut + " vs " + maxStepIn * rc.gain + ")");
        System.out.println(bad == 0 ? "LoudnessCheck OK" : "LoudnessCheck FAILED " + bad);
        System.exit(bad == 0 ? 0 : 1);
    }
}
