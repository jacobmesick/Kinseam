/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Harmonic Lattice brush: the maths, kept apart so it can be tested headless
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.Color;
import java.awt.geom.GeneralPath;

/** Lattice points, standing waves on the strings, plucks and note colours */
final class LatticeMath {

    static final int TRIANGLES = 0, SQUARES = 1;
    private static final double R3 = Math.sqrt(3);
    /** Below this many px a string is drawn straight (one thin quad) */
    static final double STILL = 0.3;

    private LatticeMath() {
    }

    /** Where lattice point (i, j) sits, relative to the lattice's origin */
    static double[] node(int type, double s, int i, int j) {
        if (type == SQUARES) {
            return new double[]{i * s, j * s};
        }
        return new double[]{i * s + j * s / 2, j * s * R3 / 2};
    }

    /** The string directions: offsets (di, dj) to a neighbour, one per direction */
    static int[][] neighbours(int type) {
        if (type == SQUARES) {
            return new int[][]{{1, 0}, {0, 1}};
        }
        return new int[][]{{1, 0}, {0, 1}, {-1, 1}};
    }

    /** i0, i1, j0, j1 of every lattice point that can be inside the box */
    static int[] range(int type, double s, double x0, double y0, double x1, double y1) {
        double jl, jh;
        if (type == SQUARES) {
            jl = y0 / s;
            jh = y1 / s;
        } else {
            jl = y0 / (s * R3 / 2);
            jh = y1 / (s * R3 / 2);
        }
        int j0 = (int) Math.floor(jl) - 1, j1 = (int) Math.ceil(jh) + 1;
        double shift = type == SQUARES ? 0 : 0.5;
        double il = Math.min(x0 / s - shift * j1, x0 / s - shift * j0), ih = Math.max(x1 / s - shift * j0, x1 / s - shift * j1);
        return new int[]{(int) Math.floor(il) - 1, (int) Math.ceil(ih) + 1, j0, j1};
    }

    static long key(int i, int j) {
        return ((long) i << 32) ^ (j & 0xffffffffL);
    }

    /** A string's standing wave at t (0..1 along it) for harmonic n (n between whole numbers blends) */
    static double mode(double t, double n) {
        int n0 = (int) Math.floor(n);
        double f = n - n0;
        double a = Math.sin(n0 * Math.PI * t);
        return f < 1e-9 ? a : (1 - f) * a + f * Math.sin((n0 + 1) * Math.PI * t);
    }

    /** The harmonic for a note (0 = low, 1 = high on Kinseam's pitch scale) */
    static double harmonic(double pitch01, int top) {
        return 1 + Math.max(0, Math.min(1, pitch01)) * (top - 1);
    }

    /** 0 = C ... 9 = A ... 11 = B, or -1 with no pitch */
    static int pitchClass(double hz) {
        if (hz <= 0) {
            return -1;
        }
        int k = (int) Math.round(12 * Math.log(hz / 440.0) / Math.log(2)) + 9;
        return ((k % 12) + 12) % 12;
    }

    /** A pluck that started at 'at' reaches 's' px down the stroke at 'speed' px/s, then decays */
    static double pluck(long now, long at, double s, double speed, double tau) {
        if (at < 0) {
            return 0;
        }
        double t = now - at - s / speed * 1000;
        return t < 0 ? 0 : Math.exp(-t / tau);
    }

    /**
     * Adds a string from (x0, y0) to (x1, y1) as a filled strip 2 * half wide, swung sideways by
     * amp x the standing wave for harmonic n, in k pieces (a still string is one quad).
     */
    static void string(GeneralPath g, double x0, double y0, double x1, double y1, double amp, double n, double half, int k) {
        double dx = x1 - x0, dy = y1 - y0, len = Math.hypot(dx, dy);
        if (len < 1e-9) {
            return;
        }
        double nx = -dy / len, ny = dx / len;
        if (Math.abs(amp) < STILL) {
            g.moveTo((float) (x0 + nx * half), (float) (y0 + ny * half));
            g.lineTo((float) (x1 + nx * half), (float) (y1 + ny * half));
            g.lineTo((float) (x1 - nx * half), (float) (y1 - ny * half));
            g.lineTo((float) (x0 - nx * half), (float) (y0 - ny * half));
            g.closePath();
            return;
        }
        double[] d = new double[k + 1];
        for (int q = 0; q <= k; q++) {
            d[q] = amp * mode(q / (double) k, n);
        }
        for (int q = 0; q <= k; q++) {
            double t = q / (double) k, o = d[q] + half;
            float x = (float) (x0 + dx * t + nx * o), y = (float) (y0 + dy * t + ny * o);
            if (q == 0) {
                g.moveTo(x, y);
            } else {
                g.lineTo(x, y);
            }
        }
        for (int q = k; q >= 0; q--) {
            double t = q / (double) k, o = d[q] - half;
            g.lineTo((float) (x0 + dx * t + nx * o), (float) (y0 + dy * t + ny * o));
        }
        g.closePath();
    }

    static Color noteColour(int pc) {
        return Color.getHSBColor((((pc % 12) + 12) % 12) / 12f, 0.8f, 1f);
    }

    static Color mix(Color c, Color d, double t) {
        return new Color((int) Math.round(c.getRed() + (d.getRed() - c.getRed()) * t),
                (int) Math.round(c.getGreen() + (d.getGreen() - c.getGreen()) * t),
                (int) Math.round(c.getBlue() + (d.getBlue() - c.getBlue()) * t));
    }

    static Color paletteAt(Color[] pal, double x) {
        if (pal == null || pal.length == 0) {
            return Color.WHITE;
        }
        if (pal.length == 1) {
            return pal[0];
        }
        x -= Math.floor(x);
        double f = x * pal.length;
        int a = (int) f % pal.length, b = (a + 1) % pal.length;
        double t = f - Math.floor(f);
        return mix(pal[a], pal[b], t * t * (3 - 2 * t));
    }

    static Color[] spectrum() {
        Color[] c = new Color[6];
        for (int q = 0; q < 6; q++) {
            c[q] = Color.getHSBColor(q / 6f, 1f, 1f);
        }
        return c;
    }
}
