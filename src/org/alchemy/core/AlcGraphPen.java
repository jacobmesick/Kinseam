/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import org.alchemy.core.AlcGraphNodes.Val;
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Ink;

/** Kinseam: the nodes that read more from the pen than how hard, how fast and how far over: each has settings of its own */
final class AlcGraphPen {

    private AlcGraphPen() {
    }

    /** Follows how suddenly a pressure rises: feed it each pressure (0..1) and its time */
    static final class Meter {

        /** a rise this quick counts nearly whole; one ten times slower hardly at all, ms */
        private static final float QUICK = 40;
        private float slow;
        private double last = Double.NaN;

        /** how much of this pressure came suddenly, 0..1 */
        float next(float p, double ms) {
            if (!Double.isNaN(last) && ms > last) {
                slow += (p - slow) * (float) (1 - Math.exp(-(ms - last) / QUICK));
            }
            last = ms;
            slow = Math.min(slow, p);   // letting go is at once: the next press counts from there
            return Math.max(0, p - slow);
        }

        void clear() {
            slow = 0;
            last = Double.NaN;
        }
    }

    /** A signal worked out for the whole stroke when it grows */
    abstract static class Felt extends AlcGraphNodes.Sig {

        private long felt = -1, ink = -1;
        float[] v = new float[0];

        /** does it want working out again though the line is the same? */
        boolean waits() {
            return false;
        }

        abstract float[] work(Ink k);

        @Override
        void advance() {
            super.advance();
            Ink k = run.ink;
            boolean waits = waits();
            if (run.inkStamp != ink || k.felt != felt || waits) {
                if (run.inkStamp == ink) {
                    run.grew = true;   // under a pen that stays where it is: draw it all the same
                }
                ink = run.inkStamp;
                felt = k.felt;
                v = work(k);
                own = run.change();
            }
            stamp = Math.max(own, stamp);
        }

        @Override
        float calc(At p) {
            return v.length == 0 ? 0 : v[Math.max(0, Math.min(v.length - 1, p.ink))];
        }

        final float fixed(String key) {
            return set(key).at(run.mid);
        }
    }

    /** the pen's own pressure at a point, 0..1 */
    private static float raw(Ink k, int i) {
        float p = k.raw != null && i < k.raw.length ? k.raw[i] : k.ps[i];
        return p > 0 ? Math.min(1, p) : 0;
    }

    static final class PressureCurve extends Felt {

        @Override
        float[] work(Ink k) {
            float[] v = new float[k.n];
            int feel = set("feel").index(run.mid);
            float full = Math.max(0.01f, fixed("full") / 100);
            for (int i = 0; i < v.length; i++) {
                float p = Math.min(1, raw(k, i) / full);
                v[i] = feel == 0 ? (float) Math.sqrt(p) : feel == 2 ? p * p : p;
            }
            return v;
        }
    }

    static final class Attack extends Felt {

        /** the landing is over after so long, ms */
        private static final float LANDING = 120;
        /** the few points just before the peak are part of the same press, ms */
        private static final float BEFORE = 60;

        @Override
        float[] work(Ink k) {
            float[] v = new float[k.n];
            float full = Math.max(0.01f, fixed("full") / 100), ms = Math.max(1, fixed("ms")), now = 0, landed = 0;
            Meter m = new Meter();
            for (int i = 0; i < v.length; i++) {
                float a = m.next(raw(k, i), k.ts[i]);
                if (k.hit != null && i < k.hit.length && k.hit[i] >= 0) {
                    a = k.hit[i];   // the tablet's own reports, many between two points
                }
                now = i == 0 ? 0 : now * (float) Math.exp(-Math.max(0, k.ts[i] - k.ts[i - 1]) * 3 / ms);   // a twentieth is left after the Fall time
                now = Math.max(now, Math.min(1, a / full));
                v[i] = now;
                if (k.ts[i] - k.ts[0] <= LANDING) {
                    landed = Math.max(landed, now);
                }
            }
            if (set("where").index(run.mid) == 1) {
                java.util.Arrays.fill(v, landed);
                return v;
            }
            for (int i = v.length - 2; i >= 0; i--) {
                v[i] = Math.max(v[i], v[i + 1] - Math.max(0, k.ts[i + 1] - k.ts[i]) / BEFORE);
            }
            return v;
        }
    }

    static final class Dwell extends Felt {

        /** closer than this to where it stopped is still there, px */
        private static final float STILL = 6;
        /** any slow line takes this long to get that far, ms */
        private static final float SLOW = 150;
        private float held = -1;

        /** still held in one place, and not at its fullest yet */
        @Override
        boolean waits() {
            Ink k = run.ink;
            if (!k.down || k.n < 1 || k.held == held) {
                return false;
            }
            int a = k.n - 1;
            while (a > 0 && Math.hypot(k.xs[a - 1] - k.xs[k.n - 1], k.ys[a - 1] - k.ys[k.n - 1]) <= STILL) {
                a--;
            }
            return k.held - k.ts[a] > SLOW && v.length > 0 && v[v.length - 1] < 1;
        }

        @Override
        float[] work(Ink k) {
            held = k.held;
            int n = k.n;
            float[] v = new float[n];
            float full = Math.max(1, fixed("full")), spread = Math.max(0.5f, fixed("spread"));
            for (int a = 0; a < n;) {
                int b = a + 1;
                while (b < n && Math.hypot(k.xs[b] - k.xs[a], k.ys[b] - k.ys[a]) <= STILL) {
                    b++;
                }
                float until = b < n ? k.ts[b] : Math.max(k.held, k.ts[n - 1]), f = Math.max(0, Math.min(1, (until - k.ts[a] - SLOW) / full));
                for (int i = a; i < b; i++) {
                    v[i] = f;
                }
                a = b;
            }
            // it spreads along the line, both ways
            for (int i = 1; i < n; i++) {
                v[i] = Math.max(v[i], v[i - 1] - (float) Math.hypot(k.xs[i] - k.xs[i - 1], k.ys[i] - k.ys[i - 1]) / spread);
            }
            for (int i = n - 2; i >= 0; i--) {
                v[i] = Math.max(v[i], v[i + 1] - (float) Math.hypot(k.xs[i] - k.xs[i + 1], k.ys[i] - k.ys[i + 1]) / spread);
            }
            for (int i = 0; i < n; i++) {
                v[i] = v[i] * v[i] * (3 - 2 * v[i]);
            }
            return v;
        }
    }

    /** A direction, as how near it is to the one chosen */
    abstract static class Toward extends Felt {

        private Val toward, within, counts;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            toward = set("toward");
            within = set("within");
            counts = set("counts");
        }

        /** how much the direction at a point can be trusted, 0..1 */
        float sure(int i) {
            return 1;
        }

        /** v: which way it is at each point, radians clockwise from straight up (NaN: no way) */
        @Override
        float calc(At p) {
            float a = super.calc(p);
            if (v.length == 0 || Float.isNaN(a)) {
                return 0.5f;
            }
            double off = Math.abs(Math.IEEEremainder(Math.toDegrees(a) - toward.at(p), 360));   // 0..180, no jump where the circle closes
            if (counts.index(p) == 1) {
                off = Math.min(off, 180 - off) * 2;   // a line has no front: a quarter turn is as far as it gets
            }
            double w = Math.max(1, within.at(p)), f = off >= w ? 0 : 0.5 + 0.5 * Math.cos(Math.PI * off / w);
            return (float) (0.5 + (f - 0.5) * sure(Math.max(0, Math.min(v.length - 1, p.ink))));
        }
    }

    static final class StrokeDirection extends Toward {

        /** it looks this far each way, so a shaky hand doesn't show, px */
        private static final float REACH = 8;

        @Override
        float[] work(Ink k) {
            float[] v = new float[k.n];
            for (int i = 0; i < v.length; i++) {
                int a = i, b = i;
                while (a > 0 && Math.hypot(k.xs[a] - k.xs[i], k.ys[a] - k.ys[i]) < REACH && i - a < 16) {
                    a--;
                }
                while (b < k.n - 1 && Math.hypot(k.xs[b] - k.xs[i], k.ys[b] - k.ys[i]) < REACH && b - i < 16) {
                    b++;
                }
                float dx = k.xs[b] - k.xs[a], dy = k.ys[b] - k.ys[a];
                v[i] = dx == 0 && dy == 0 ? i > 0 ? v[i - 1] : Float.NaN : (float) Math.atan2(dx, -dy);
            }
            return v;
        }
    }

    static final class LeanDirection extends Toward {

        /** a pen this far over leans for sure (radians): nearer upright its direction jumps about */
        private static final float SURE = 0.2f;

        @Override
        float[] work(Ink k) {
            float[] v = new float[k.n];
            for (int i = 0; i < v.length; i++) {
                v[i] = k.lean == null || i >= k.lean.length ? Float.NaN : k.lean[i];
            }
            return v;
        }

        @Override
        float sure(int i) {
            return Math.max(0, Math.min(1, run.ink.tilt[i] / SURE));
        }
    }
}
