/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Frost brush maths
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.Color;
import java.util.List;
import java.util.Random;

/** The crystal: six-fold needles, their branches and how far each has grown. No Swing */
final class FrostMath {

    private static final double SIXTY = Math.PI / 3;

    /** One needle, planned in full; it grows from 'start' (growth clock, px) to its length */
    static final class Needle {

        double x, y, angle, maxLen, halfW, start, shade;
        int depth, parent;
    }

    private FrostMath() {
    }

    /** The nearest lattice direction (a multiple of 60 degrees), plus jitter */
    static double snap(double angle, double jitter) {
        return Math.round(angle / SIXTY) * SIXTY + jitter;
    }

    /** A thin triangle: base on (x, y), halfW out to each side, tip len along angle */
    static double[][] needle(double x, double y, double angle, double len, double halfW) {
        double c = Math.cos(angle), s = Math.sin(angle);
        return new double[][]{{x - s * halfW, y + c * halfW}, {x + s * halfW, y - c * halfW}, {x + c * len, y + s * len}};
    }

    /**
     * Plan a needle and its branches: pairs of branches at +-60 degrees (two pairs on the
     * main needle, one on the others), shorter and thinner, down to maxDepth levels. Stops
     * at cap needles.
     */
    static void plan(List<Needle> out, Random r, double x, double y, double angle, double len, double halfW,
            int maxDepth, double start, int cap) {
        add(out, r, x, y, angle, len, halfW, 0, maxDepth, start, -1, cap);
    }

    private static void add(List<Needle> out, Random r, double x, double y, double angle, double len, double halfW,
            int depth, int maxDepth, double start, int parent, int cap) {
        if (out.size() >= cap) {
            return;
        }
        Needle n = new Needle();
        n.x = x;
        n.y = y;
        n.angle = angle;
        n.maxLen = len;
        n.halfW = halfW;
        n.start = start;
        n.depth = depth;
        n.parent = parent;
        n.shade = r.nextDouble();
        int me = out.size();
        out.add(n);
        if (depth >= maxDepth) {
            return;
        }
        // the main needle branches at two points, every other needle at one
        double[] at = depth == 0 ? new double[]{0.3 + r.nextDouble() * 0.1, 0.6 + r.nextDouble() * 0.1}
                : new double[]{0.4 + r.nextDouble() * 0.15};
        for (double f : at) {
            double bx = x + Math.cos(angle) * len * f, by = y + Math.sin(angle) * len * f;
            for (int side = -1; side <= 1; side += 2) {
                double a = angle + side * SIXTY + (r.nextDouble() - 0.5) * 0.16;
                double l = len * (0.62 - 0.35 * f) * (0.75 + r.nextDouble() * 0.35);
                add(out, r, bx, by, a, l, halfW * 0.62, depth + 1, maxDepth, start + len * f, me, cap);
            }
        }
    }

    /** How long the needle is when the growth clock reads g */
    static double grown(Needle n, double g) {
        return Math.max(0, Math.min(n.maxLen, g - n.start));
    }

    /** x wraps into 0..1; smooth blend between neighbouring colours */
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
        t = t * t * (3 - 2 * t);
        Color c = pal[a], d = pal[b];
        return new Color((int) Math.round(c.getRed() + (d.getRed() - c.getRed()) * t),
                (int) Math.round(c.getGreen() + (d.getGreen() - c.getGreen()) * t),
                (int) Math.round(c.getBlue() + (d.getBlue() - c.getBlue()) * t));
    }

    static Color[] ice() {
        return new Color[]{new Color(0xFFFFFF), new Color(0xBFF4FF), new Color(0x7FD8FF), new Color(0xD2C4FF)};
    }

    static Color[] spectrum() {
        Color[] c = new Color[6];
        for (int q = 0; q < 6; q++) {
            c[q] = Color.getHSBColor(q / 6f, 1f, 1f);
        }
        return c;
    }
}
