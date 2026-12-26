/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.Arrays;
import org.alchemy.core.AlcGraphParts.At;

/** Kinseam: node brushes: music that is not the same all along a stroke */
final class AlcGraphAlong {

    /** a stroke that rested longer than this has missed frames, ms: what it hears next starts sharply */
    private static final double GAP = 60, EDGE = 8;

    private AlcGraphAlong() {
    }

    /** What was heard lately: some numbers for each moment, the last one now */
    static final class Past {

        private final int wide;
        private double[] t = new double[64];
        private float[] v;
        private int from, to;
        /** when it last became something else */
        private double turned = Double.NEGATIVE_INFINITY;

        Past(int wide) {
            this.wide = wide;
            v = new float[64 * wide];
        }

        /** a frame; moves too small to see are left out. What is older than keep ms goes */
        void hear(double now, float[] a, double keep) {
            if (to > from && now < t[to - 1]) {
                from = to = 0;   // the clock was put back
            }
            boolean first = to == from, same = !first && !moved(a, to - 1);
            if (!first && !same) {
                if (now - t[to - 1] > GAP) {
                    add(now - EDGE, Arrays.copyOfRange(v, (to - 1) * wide, to * wide));
                }
                turned = now;
            }
            if (same && to - from > 1 && !moved(a, to - 2)) {
                t[to - 1] = now;   // still the same: two moments say it all
            } else {
                add(now, same ? Arrays.copyOfRange(v, (to - 1) * wide, to * wide) : a);
            }
            while (to - from > 2 && t[from + 1] <= now - keep) {
                from++;
            }
        }

        /** is this another sound than moment i's? */
        private boolean moved(float[] a, int i) {
            for (int k = 0; k < wide; k++) {
                if (!(Math.abs(a[k] - v[i * wide + k]) <= AlcGraphRun.TOLERANCE)) {
                    return true;
                }
            }
            return false;
        }

        private void add(double now, float[] a) {
            if (to == t.length) {
                int n = to - from;
                double[] t2 = n > t.length / 2 ? new double[t.length * 2] : t;
                float[] v2 = n > t.length / 2 ? new float[v.length * 2] : v;
                System.arraycopy(t, from, t2, 0, n);
                System.arraycopy(v, from * wide, v2, 0, n * wide);
                t = t2;
                v = v2;
                from = 0;
                to = n;
            }
            t[to] = now;
            System.arraycopy(a, 0, v, to++ * wide, wide);
        }

        /** is a change still on its way, for a listener as late as this? */
        boolean busy(double now, double late, double dt) {
            return now - turned <= late + dt + EDGE;
        }

        /** number k at a time (before the first moment: as it was then) */
        float at(double when, int k) {
            if (to == from) {
                return 0;
            }
            int i = Arrays.binarySearch(t, from, to, when);
            i = i < 0 ? -i - 2 : i;   // the moment before it
            if (i < from) {
                return v[from * wide + k];
            } else if (i >= to - 1) {
                return v[(to - 1) * wide + k];
            }
            float a = v[i * wide + k], b = v[(i + 1) * wide + k];
            return (float) (a + (b - a) * (when - t[i]) / (t[i + 1] - t[i]));
        }
    }

    /** how far along a place is, 0..1 */
    private static float along(At p) {
        return p.u > 0 ? Math.min(1, p.u) : 0;
    }

    /** Lets the music through, later the further along the line it is */
    static final class Travel extends AlcGraphNodes.Sig {

        private AlcGraphNodes.Sig a;
        private AlcGraphNodes.Val fades;
        /** (null: what comes in is in its place already, or there is nothing) */
        private Past past;
        private double takes;
        private int from;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            a = signalIn("a");
            fades = set("fades");
            past = a != null && a.moves ? new Past(1) : null;
        }

        @Override
        void advance() {
            super.advance();
            if (past == null) {
                return;
            }
            takes = Math.max(0, set("takes").at(run.mid) * 1000);
            if (set("step").index(run.mid) == 1) {
                takes = AlcGraphPlay.onBeat(takes, run.music.tempo(), 8);
            }
            from = set("from").index(run.mid);
            past.hear(run.now, new float[]{a.at(run.mid)}, Math.max(takes, 4000));
            if (past.busy(run.now, takes, run.dt)) {
                own = stamp = run.change();
            }
        }

        @Override
        float calc(At p) {
            if (past == null) {
                return a == null ? 1 : a.at(p);
            }
            float u = along(p), d = from == 0 ? u : from == 1 ? 1 - u : Math.abs(2 * u - 1);
            return past.at(run.now - d * takes, 0) * (1 - d * fades.at(p) / 100);
        }
    }

    /** Each place along the line hears its own notes */
    static final class Spectrum extends AlcGraphNodes.Sig {

        private AlcGraphNodes.Val low, high, way;
        private Past past;
        private int bands;
        private double later;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            low = set("low");
            high = set("high");
            way = set("way");
            live = music = true;
        }

        @Override
        void advance() {
            super.advance();
            float[] b = run.music.bands();
            if (b != null && b.length > 0 && b.length != bands) {
                bands = b.length;
                past = new Past(bands);
                past.hear(run.now - Math.max(EDGE, run.dt), new float[bands], 0);   // it was quiet before
            }
            if (past == null) {
                return;
            }
            later = Math.max(0, set("later").at(run.mid) * 1000);
            past.hear(run.now, b == null || b.length == 0 ? new float[bands] : b, Math.max(later, 4000));
            if (past.busy(run.now, later, run.dt)) {
                own = stamp = run.change();
            }
        }

        @Override
        float calc(At p) {
            if (past == null) {
                return 0;
            }
            float u = along(p), l = low.at(p) / 100;
            int w = way.index(p);
            float x = (l + (high.at(p) / 100 - l) * (w == 0 ? u : w == 1 ? 1 - u : 1 - Math.abs(2 * u - 1))) * (bands - 1);
            int i = Math.max(0, Math.min(bands - 2, (int) x));
            float t = Math.max(0, Math.min(1, x - i));
            t = t * t * (3 - 2 * t);   // round hills, not zigzags
            double when = run.now - u * later;
            float a = past.at(when, i);
            return Math.min(1, bands < 2 ? a : a + (past.at(when, i + 1) - a) * t);
        }
    }
}
