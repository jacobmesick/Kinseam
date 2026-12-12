/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Silk Ribbon brush
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.Color;
import java.util.List;

/** Silk Ribbon's maths: colour along a strand, the strands' sway, taper and sheen. No Swing. */
final class SilkMath {

    private SilkMath() {
    }

    /** The palette at x (wrapping 0..1), blended smoothly between neighbouring colours */
    static Color paletteAt(Color[] pal, double x) {
        if (pal == null || pal.length == 0) {
            return Color.WHITE;
        }
        if (pal.length == 1) {
            return pal[0];
        }
        x -= Math.floor(x);
        double f = x * pal.length;
        int i = Math.min(pal.length - 1, (int) f);
        double t = f - i;
        t = t * t * (3 - 2 * t);
        Color a = pal[i], b = pal[(i + 1) % pal.length];
        return new Color((int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
                (int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                (int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }

    /** Six hues, red to magenta */
    static Color[] spectrum() {
        Color[] out = new Color[6];
        for (int i = 0; i < 6; i++) {
            out[i] = Color.getHSBColor(i / 6f, 1f, 1f);
        }
        return out;
    }

    /**
     * Where a strand's colour starts in the palette. weave 0: follows its place across the
     * ribbon (u -1..1) so colour flows in waves; weave 1: the strand's own random value.
     */
    static double colourOffset(double u, double weave, double rnd, double jitter) {
        return u * 0.35 * (1 - weave) + weave * rnd + (1 - weave) * 0.04 * jitter;
    }

    /** Width along the stroke (s 0..1): 0 at both ends, 1 in the middle */
    static double taper(double s) {
        return Math.pow(Math.max(0, Math.sin(Math.PI * s)), 0.55);
    }

    /** Opacity across the ribbon: a sheen a little off the middle */
    static double sheenAlpha(double u) {
        double h = 0.5 + 0.5 * Math.cos(u * Math.PI * 1.3 - 0.6);
        return 0.3 + 0.6 * h * h;
    }

    /**
     * A strand's sway in px along the normal (added to u * halfWidth). phase 0: every strand
     * moves in step; phase 1: each has its own timing (rPh 0..2pi) and wavelength (rFq 2..6),
     * with a slow wide drift so strands cross.
     */
    static double sway(double s, double t, double u, double phase, double rPh, double rFq, double halfWidth) {
        double pk = u * 4 * (1 - phase) + phase * rPh * 3;
        double fk = 23 * (1 - phase) + phase * rFq * 4.5;
        double amp = 3.5 + phase * 6;
        return amp * Math.sin(s * fk + pk + t * 2.2 * (1 + phase * (rFq - 4) * 0.15))
                + phase * 0.25 * halfWidth * Math.sin(s * 2.3 + rPh * 2 + t * 0.9);
    }

    /** Points evenly spaced by arc length along a polyline (the last point included) */
    static float[][] resample(List<float[]> pts, float step) {
        int n = pts.size();
        if (n == 0) {
            return new float[0][];
        }
        double total = 0;
        for (int i = 1; i < n; i++) {
            total += Math.hypot(pts.get(i)[0] - pts.get(i - 1)[0], pts.get(i)[1] - pts.get(i - 1)[1]);
        }
        if (total < 1e-6) {
            return new float[][]{{pts.get(0)[0], pts.get(0)[1]}};
        }
        int count = (int) Math.round(total / step) + 1;
        double gap = total / (count - 1);
        float[][] out = new float[count][];
        out[0] = new float[]{pts.get(0)[0], pts.get(0)[1]};
        int seg = 1;
        double segStart = 0, segLen = Math.hypot(pts.get(1)[0] - pts.get(0)[0], pts.get(1)[1] - pts.get(0)[1]);
        for (int k = 1; k < count; k++) {
            double d = k * gap;
            while (seg < n - 1 && d > segStart + segLen) {
                segStart += segLen;
                seg++;
                segLen = Math.hypot(pts.get(seg)[0] - pts.get(seg - 1)[0], pts.get(seg)[1] - pts.get(seg - 1)[1]);
            }
            double f = segLen < 1e-9 ? 0 : Math.min(1, (d - segStart) / segLen);
            float[] p = pts.get(seg - 1), q = pts.get(seg);
            out[k] = new float[]{(float) (p[0] + (q[0] - p[0]) * f), (float) (p[1] + (q[1] - p[1]) * f)};
        }
        return out;
    }
}
