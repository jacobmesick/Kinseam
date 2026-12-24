/*
 * Kinseam - Path shapers: Brush Lab's path options past Smooth, Jitter and Wave.
 * Each takes a stroke's n points and gives back n points: snapped to a grid, routed in 45 or 90
 * degree runs (like circuit traces), scrawled into loops, pushed across by the live waveform
 * (an oscilloscope in the edge) or by the spectrum (a comb, low notes at the start), or cut into
 * glitch slices shifted sideways, new ones on each kick. Keeping n means every per-point setting,
 * wire and layer works on the shaped path as on the drawn one.
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.core;

public final class AlcPathShape {

    public static final String[] ROUTES = {"free", "45", "90"};

    private AlcPathShape() {
    }

    /** The points snapped to a grid this many px (in place) */
    public static void snap(float[] x, float[] y, int n, float grid) {
        if (grid < 1) {
            return;
        }
        for (int i = 0; i < n; i++) {
            x[i] = Math.round(x[i] / grid) * grid;
            y[i] = Math.round(y[i] / grid) * grid;
        }
    }

    /**
     * The path routed in straight runs, 90 degrees (across then along) or 45 degrees (a straight run,
     * then a diagonal), between points step px apart, given back as n points spread along it (each
     * corner kept as a point).
     */
    public static float[][] route(float[] x, float[] y, int n, String mode, float step) {
        if (n < 2 || !("45".equals(mode) || "90".equals(mode))) {
            return new float[][]{x, y};
        }
        step = Math.max(4, step);
        // every corner needs a point of its own (two corners a run): longer runs on a stroke of few points
        float[][] q;
        while ((q = routeOnce(x, y, n, mode, step)) == null) {
            step *= 1.5f;
        }
        return q;
    }

    /** route() with runs at least step apart; null when its corners are more than the n points */
    private static float[][] routeOnce(float[] x, float[] y, int n, String mode, float step) {
        float[] kx = new float[n], ky = new float[n];
        int k = 0;
        kx[k] = x[0];
        ky[k++] = y[0];
        for (int i = 1; i < n - 1; i++) {
            if (Math.hypot(x[i] - kx[k - 1], y[i] - ky[k - 1]) >= step) {
                kx[k] = x[i];
                ky[k++] = y[i];
            }
        }
        if (Math.hypot(x[n - 1] - kx[k - 1], y[n - 1] - ky[k - 1]) > 0.01 || k == 1) {
            kx[k] = x[n - 1];
            ky[k++] = y[n - 1];
        }
        // the routed corners
        float[] cx = new float[k * 2 + 1], cy = new float[k * 2 + 1];
        int c = 0;
        cx[c] = kx[0];
        cy[c++] = ky[0];
        boolean across = Math.abs(kx[k - 1] - kx[0]) >= Math.abs(ky[k - 1] - ky[0]);
        for (int i = 1; i < k; i++) {
            float ax = cx[c - 1], ay = cy[c - 1], bx = kx[i], by = ky[i];
            float dx = bx - ax, dy = by - ay;
            if ("90".equals(mode)) {
                // along the stroke's main way first, then across
                if (across) {
                    cx[c] = bx;
                    cy[c++] = ay;
                } else {
                    cx[c] = ax;
                    cy[c++] = by;
                }
            } else {
                // straight for the difference, then 45 degrees for the rest
                float m = Math.min(Math.abs(dx), Math.abs(dy));
                if (Math.abs(dx) > Math.abs(dy)) {
                    cx[c] = bx - Math.signum(dx) * m;
                    cy[c++] = ay;
                } else {
                    cx[c] = ax;
                    cy[c++] = by - Math.signum(dy) * m;
                }
            }
            cx[c] = bx;
            cy[c++] = by;
        }
        // no runs of no length (a corner on the one before), so every run has a direction
        int u = 1;
        for (int i = 1; i < c; i++) {
            if (Math.abs(cx[i] - cx[u - 1]) > 1e-3f || Math.abs(cy[i] - cy[u - 1]) > 1e-3f) {
                cx[u] = cx[i];
                cy[u++] = cy[i];
            }
        }
        if (u > n && step < 1e6f) {
            return null;
        }
        return spread(cx, cy, Math.max(1, u), n);
    }

    /** n points spread along a polyline of m corners, by length, each corner on a point where there are enough */
    static float[][] spread(float[] cx, float[] cy, int m, int n) {
        float[] ox = new float[n], oy = new float[n];
        float[] arc = AlcLab.arc(cx, cy, m);
        float total = arc[m - 1];
        if (total < 1e-3f || m < 2) {
            for (int i = 0; i < n; i++) {
                ox[i] = cx[0];
                oy[i] = cy[0];
            }
            return new float[][]{ox, oy};
        }
        boolean twin = n >= 2 * m - 2 && m > 2;
        if (n >= m) {
            // every corner a point of its own (two, a hair apart, one on each run, when there are enough: so each
            // run keeps its own side for a width and the corner is a clean bevel), the rest shared out by length
            int extra = n - m - (twin ? m - 2 : 0);
            int[] per = new int[m - 1];
            float[] frac = new float[m - 1];
            int given = 0;
            for (int j = 0; j < m - 1; j++) {
                float want = (arc[j + 1] - arc[j]) / total * extra;
                per[j] = (int) want;
                frac[j] = want - per[j];
                given += per[j];
            }
            while (given < extra) {
                int best = 0;
                for (int j = 1; j < m - 1; j++) {
                    if (frac[j] > frac[best]) {
                        best = j;
                    }
                }
                per[best]++;
                frac[best] = -1;
                given++;
            }
            int o = 0;
            for (int j = 0; j < m - 1; j++) {
                if (twin && j > 0) {
                    // the corner's second point, just along the next run
                    float len = arc[j + 1] - arc[j], e = Math.min(0.5f, len / 4) / Math.max(1e-6f, len);
                    ox[o] = cx[j] + (cx[j + 1] - cx[j]) * e;
                    oy[o++] = cy[j] + (cy[j + 1] - cy[j]) * e;
                } else {
                    ox[o] = cx[j];
                    oy[o++] = cy[j];
                }
                for (int q = 1; q <= per[j]; q++) {
                    float t = q / (float) (per[j] + 1);
                    ox[o] = cx[j] + (cx[j + 1] - cx[j]) * t;
                    oy[o++] = cy[j] + (cy[j + 1] - cy[j]) * t;
                }
                if (twin && j < m - 2) {
                    // the next corner's first point, just before it on this run
                    float len = arc[j + 1] - arc[j], e = 1 - Math.min(0.5f, len / 4) / Math.max(1e-6f, len);
                    ox[o] = cx[j] + (cx[j + 1] - cx[j]) * e;
                    oy[o++] = cy[j] + (cy[j + 1] - cy[j]) * e;
                }
            }
            ox[o] = cx[m - 1];
            oy[o] = cy[m - 1];
            return new float[][]{ox, oy};
        }
        // more corners than points: spaced evenly, then each corner pulls the nearest point onto it
        float[] at = new float[n];
        for (int i = 0; i < n; i++) {
            at[i] = total * i / (n - 1);
        }
        if (n >= m) {
            for (int j = 1; j < m - 1; j++) {
                int i = Math.round(arc[j] / total * (n - 1));
                if (i > 0 && i < n - 1) {
                    at[i] = arc[j];
                }
            }
        }
        int seg = 0;
        for (int i = 0; i < n; i++) {
            float s = at[i];
            while (seg < m - 2 && arc[seg + 1] < s) {
                seg++;
            }
            float len = arc[seg + 1] - arc[seg];
            float t = len > 1e-6f ? Math.max(0, Math.min(1, (s - arc[seg]) / len)) : 0;
            ox[i] = cx[seg] + (cx[seg + 1] - cx[seg]) * t;
            oy[i] = cy[seg] + (cy[seg + 1] - cy[seg]) * t;
        }
        return new float[][]{ox, oy};
    }

    /** Scrawl: loops radius r px scribbled along the path (in place); the ends stay put */
    public static void scrawl(float[] x, float[] y, int n, float r, long seed) {
        if (r < 0.5f || n < 3) {
            return;
        }
        float[] a = AlcLab.arc(x, y, n);
        float total = a[n - 1];
        double phase = (seed % 1000) / 1000.0 * Math.PI * 2;
        float[] ox = new float[n], oy = new float[n];
        for (int i = 0; i < n; i++) {
            // a loop every 1.6 r along, a little irregular
            double t = a[i] / (r * 1.6) * Math.PI * 2 + phase + 0.6 * Math.sin(a[i] / (r * 7.0));
            float fade = Math.min(1, Math.min(a[i], total - a[i]) / Math.max(1, r * 2));
            ox[i] = x[i] + (float) Math.cos(t) * r * fade;
            oy[i] = y[i] + (float) Math.sin(t) * r * fade;
        }
        System.arraycopy(ox, 0, x, 0, n);
        System.arraycopy(oy, 0, y, 0, n);
    }

    /** A push across the path at each point (px; in place), along the path's normal */
    public static void across(float[] x, float[] y, int n, float[] off) {
        if (n < 2) {
            return;
        }
        float[] ox = new float[n], oy = new float[n];
        for (int i = 0; i < n; i++) {
            int j = Math.min(i + 1, n - 1), k = Math.max(0, i - 1);
            double ang = Math.atan2(y[j] - y[k], x[j] - x[k]);
            ox[i] = (float) (x[i] - Math.sin(ang) * off[i]);
            oy[i] = (float) (y[i] + Math.cos(ang) * off[i]);
        }
        System.arraycopy(ox, 0, x, 0, n);
        System.arraycopy(oy, 0, y, 0, n);
    }

    /** Scope: the live waveform (samples -1..1) along the path, amp px, the ends still */
    public static float[] scope(int n, float[] wave, float amp) {
        float[] off = new float[n];
        if (wave == null || wave.length == 0 || n < 2) {
            return off;
        }
        for (int i = 0; i < n; i++) {
            float f = i / (float) (n - 1);
            float w = wave[Math.min(wave.length - 1, (int) (f * (wave.length - 1)))];
            off[i] = amp * Math.max(-1, Math.min(1, w)) * ends(f);
        }
        return off;
    }

    /** how far apart the comb's teeth are, px */
    public static final float TOOTH = 10;

    /** Comb: the spectrum's bands along the path (low notes at the start) as narrow teeth TOOTH px apart, amp px at full */
    public static float[] comb(float[] x, float[] y, int n, float[] bands, float amp) {
        float[] off = new float[n];
        if (bands == null || bands.length == 0 || n < 2) {
            return off;
        }
        float[] a = AlcLab.arc(x, y, n);
        float total = Math.max(1e-3f, a[n - 1]);
        for (int i = 0; i < n; i++) {
            float f = a[i] / total;
            float b = bands[Math.min(bands.length - 1, (int) (f * bands.length))];
            double t = Math.max(0, Math.sin(2 * Math.PI * a[i] / TOOTH));
            off[i] = -(float) (t * t * t) * amp * Math.max(0, Math.min(1, b)) * ends(f);
        }
        return off;
    }

    /** Glitch: the path in slices slice px long, some (amount 0..100: up to 60% of them) shifted across up to amount px, new ones each kick */
    public static float[] glitch(float[] x, float[] y, int n, float amount, float slice, long seed, int kicks) {
        float[] off = new float[n];
        if (amount <= 0 || n < 2) {
            return off;
        }
        float[] a = AlcLab.arc(x, y, n);
        slice = Math.max(3, slice);
        float share = Math.min(1, amount / 100f) * 0.6f;
        for (int i = 0; i < n; i++) {
            int j = (int) (a[i] / slice);
            float h = hash01(j * 7919L + kicks * 104729L, seed);
            if (h < share) {
                off[i] = (hash01(j * 31L + kicks * 977L, seed + 5) * 2 - 1) * amount;
            }
        }
        return off;
    }

    /** 0 at the ends, 1 from a tenth of the way in */
    static float ends(float f) {
        return Math.min(1, Math.min(f, 1 - f) * 10);
    }

    static float hash01(long v, long seed) {
        long h = v * 0x9E3779B97F4A7C15L + seed * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return (h >>> 40) / (float) (1L << 24);
    }
}
