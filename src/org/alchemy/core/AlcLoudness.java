/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

/**
 * Kinseam: "Loud enough for social" for Save Replay. Measures a clip's sound the way the platforms
 * do (EBU R128 / ITU-R BS.1770 integrated loudness), brings it to -14 LUFS with one steady gain
 * (no pumping), and keeps the peaks under the ceiling with a smooth look-ahead limiter. Done here,
 * on the samples, so it works with any ffmpeg.
 */
final class AlcLoudness {

    /** what the platforms aim for (YouTube, Spotify, TikTok, Instagram play at about this) */
    static final double TARGET = -14;
    /**
     * the clip's one channel goes out as stereo: ffmpeg puts it on both sides 3 dB down, and the
     * meters add the two sides back, so the finished clip reads what its one channel reads here
     * (measured: ReplayCheck's loudness run).
     */
    /** below this the clip is silence or close to it: raising it would only raise its noise */
    static final double FLOOR = -55;
    /** the highest a sample may reach after the gain: -1.5 dBFS (room for the AAC encoder's overshoot) */
    static final float CEILING = (float) Math.pow(10, -1.5 / 20);

    private AlcLoudness() {
    }

    static final class Result {

        double before = Double.NEGATIVE_INFINITY, after = Double.NEGATIVE_INFINITY;
        /** the steady gain applied (before the limiter), as a factor */
        float gain = 1;
        boolean raised;
        boolean changed;

        String note() {
            if (!changed) {
                return "The sound was too quiet to raise (silence, or close to it): it was left as it was.";
            }
            return "";
        }

        @Override
        public String toString() {
            return String.format(java.util.Locale.ROOT, "%.1f -> %.1f LUFS (one channel), gain %.1f dB", before, after, 20 * Math.log10(gain));
        }
    }

    /** bring one channel of sound to the target, in place */
    static Result makeLoud(float[] x, int rate) {
        Result r = new Result();
        r.before = integrated(x, rate);
        if (r.before < FLOOR) {
            return r;
        }
        // the limiter takes a little off the loudest parts: find the gain that lands on the target
        // after limiting, each try from the original sound (limiting twice would squash it twice)
        float g = (float) Math.pow(10, (TARGET - r.before) / 20);
        float[] y = x.clone();
        double now = r.before;
        for (int tries = 0; tries < 5; tries++) {
            System.arraycopy(x, 0, y, 0, x.length);
            limit(y, g, rate);
            now = integrated(y, rate);
            if (Math.abs(now - TARGET) <= 0.1) {
                break;
            }
            g *= (float) Math.pow(10, (TARGET - now) / 20);
        }
        System.arraycopy(y, 0, x, 0, x.length);
        r.gain = g;
        r.after = now;
        r.changed = true;
        r.raised = r.gain > 1;
        return r;
    }

    /**
     * multiply by gain, holding every sample under the ceiling: the gain dips smoothly ahead of a
     * peak (5 ms look-ahead) and comes back over 80 ms, so nothing clicks or pumps on the beat.
     */
    static void limit(float[] x, float gain, int rate) {
        int n = x.length;
        if (n == 0) {
            return;
        }
        int la = Math.max(1, Math.round(rate * 0.005f));
        float[] req = new float[n];
        for (int i = 0; i < n; i++) {
            float a = Math.abs(x[i]) * gain;
            req[i] = a > CEILING ? CEILING / a : 1f;
        }
        // the lowest needed within la either side
        float[] m = new float[n];
        int[] dq = new int[n];
        int head = 0, tail = 0;
        for (int i = 0, j = 0; i < n; i++) {
            for (; j < n && j <= i + la; j++) {
                while (tail > head && req[dq[tail - 1]] >= req[j]) {
                    tail--;
                }
                dq[tail++] = j;
            }
            while (dq[head] < i - la) {
                head++;
            }
            m[i] = req[dq[head]];
        }
        // averaged over the same span: smooth, and never above what any sample near it needs
        double[] sum = new double[n + 1];
        for (int i = 0; i < n; i++) {
            sum[i + 1] = sum[i] + m[i];
        }
        double rel = 1 - Math.exp(-1.0 / (0.08 * rate));
        double g = 1;
        for (int i = 0; i < n; i++) {
            int a = Math.max(0, i - la), b = Math.min(n, i + la + 1);
            double s = (sum[b] - sum[a]) / (b - a);
            g = Math.min(s, g + (1 - g) * rel);
            float v = (float) (x[i] * gain * g);
            x[i] = Math.max(-CEILING, Math.min(CEILING, v));
        }
    }

    /** integrated loudness of one channel, LUFS (BS.1770-4: K-weighting, 400 ms blocks, gated); -infinity for silence */
    static double integrated(float[] x, int rate) {
        double[] y = kWeight(x, rate);
        int block = Math.round(rate * 0.4f), step = Math.round(rate * 0.1f);
        if (y.length < block) {
            return Double.NEGATIVE_INFINITY;
        }
        double[] csum = new double[y.length + 1];
        for (int i = 0; i < y.length; i++) {
            csum[i + 1] = csum[i] + y[i] * y[i];
        }
        int count = (y.length - block) / step + 1;
        double[] z = new double[count];
        for (int j = 0; j < count; j++) {
            z[j] = (csum[j * step + block] - csum[j * step]) / block;
        }
        double absGate = Math.pow(10, (-70 + 0.691) / 10);
        double s = 0;
        int k = 0;
        for (double v : z) {
            if (v > absGate) {
                s += v;
                k++;
            }
        }
        if (k == 0) {
            return Double.NEGATIVE_INFINITY;
        }
        double relGate = s / k * Math.pow(10, -10 / 10.0);
        s = 0;
        k = 0;
        for (double v : z) {
            if (v > absGate && v > relGate) {
                s += v;
                k++;
            }
        }
        return k == 0 ? Double.NEGATIVE_INFINITY : -0.691 + 10 * Math.log10(s / k);
    }

    /** the K-weighting: a high shelf (the head) then a high pass, worked out for this sample rate */
    private static double[] kWeight(float[] x, int rate) {
        double f0 = 1681.974450955533, gdb = 3.999843853973347, q = 0.7071752369554196;
        double k = Math.tan(Math.PI * f0 / rate);
        double vh = Math.pow(10, gdb / 20), vb = Math.pow(vh, 0.4996667741545416);
        double a0 = 1 + k / q + k * k;
        double[] b1 = {(vh + vb * k / q + k * k) / a0, 2 * (k * k - vh) / a0, (vh - vb * k / q + k * k) / a0};
        double[] a1 = {2 * (k * k - 1) / a0, (1 - k / q + k * k) / a0};
        f0 = 38.13547087602444;
        q = 0.5003270373238773;
        k = Math.tan(Math.PI * f0 / rate);
        a0 = 1 + k / q + k * k;
        double[] b2 = {1, -2, 1};
        double[] a2 = {2 * (k * k - 1) / a0, (1 - k / q + k * k) / a0};
        double[] y = new double[x.length];
        double x1 = 0, x2 = 0, y1 = 0, y2 = 0, u1 = 0, u2 = 0, w1 = 0, w2 = 0;
        for (int i = 0; i < x.length; i++) {
            double in = x[i];
            double s = b1[0] * in + b1[1] * x1 + b1[2] * x2 - a1[0] * y1 - a1[1] * y2;
            x2 = x1;
            x1 = in;
            y2 = y1;
            y1 = s;
            double h = b2[0] * s + b2[1] * u1 + b2[2] * u2 - a2[0] * w1 - a2[1] * w2;
            u2 = u1;
            u1 = s;
            w2 = w1;
            w1 = h;
            y[i] = h;
        }
        return y;
    }
}
