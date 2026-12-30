/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Roots brush maths
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.geom.GeneralPath;
import java.util.List;
import java.util.Random;

/** Kinseam: the shapes of a root, for the Roots node. The same as the Roots brush's own (RootMath) until that brush goes: RootsNodeCheck compares them */
final class AlcRoot {

    static final double STEP = 5;   // px between a root's points

    /** One root, planned in full; it grows from 'start' (growth clock, px) to its length */
    static final class Root {

        float[][] path;
        double len, width, start, shade;
        int depth, parent;
    }

    private AlcRoot() {
    }

    /** Plan a root and its branches, down to maxDepth levels; stops at cap roots */
    static void plan(List<Root> out, Random r, double x, double y, double angle, double len, double width,
            int maxDepth, double wiggle, double start, int cap) {
        add(out, r, x, y, angle, len, width, 0, maxDepth, wiggle, start, -1, cap);
    }

    private static void add(List<Root> out, Random r, double x, double y, double angle, double len, double width,
            int depth, int maxDepth, double wiggle, double start, int parent, int cap) {
        if (out.size() >= cap) {
            return;
        }
        int n = Math.max(1, (int) Math.round(len / STEP));
        Root root = new Root();
        root.path = new float[n + 1][];
        root.path[0] = new float[]{(float) x, (float) y};
        double[] ang = new double[n + 1];
        double a = angle, px = x, py = y;
        double pull = depth == 0 ? 0.07 : 0.035;   // branches spread wider before they turn down
        ang[0] = a;
        for (int i = 1; i <= n; i++) {
            a += r.nextGaussian() * 0.22 * wiggle;
            double toDown = Math.atan2(Math.sin(Math.PI / 2 - a), Math.cos(Math.PI / 2 - a));
            a += toDown * pull;
            px += Math.cos(a) * STEP;
            py += Math.sin(a) * STEP;
            root.path[i] = new float[]{(float) px, (float) py};
            ang[i] = a;
        }
        root.len = n * STEP;
        root.width = width;
        root.start = start;
        root.depth = depth;
        root.parent = parent;
        root.shade = r.nextDouble();
        int me = out.size();
        out.add(root);
        if (depth >= maxDepth || n < 8) {
            return;
        }
        int count = depth == 0 ? 1 + r.nextInt(3) : r.nextInt(3);
        int[] at = new int[count];
        for (int k = 0; k < count; k++) {
            at[k] = (int) (n * (0.15 + r.nextDouble() * 0.65));
        }
        java.util.Arrays.sort(at);
        for (int i : at) {
            i = Math.max(1, Math.min(n - 2, i));
            double f = i / (double) n;
            double side = r.nextBoolean() ? 1 : -1;
            double ca = ang[i] + side * (0.5 + r.nextDouble() * 0.6);
            double cl = (n - i) * STEP * (0.45 + r.nextDouble() * 0.3);
            double cw = width * (1 - 0.8 * f) * 0.7;
            add(out, r, root.path[i][0], root.path[i][1], ca, cl, cw, depth + 1, maxDepth, wiggle, start + i * STEP, me, cap);
        }
    }

    /** A straight root, for tests */
    static Root line(double x0, double y0, double x1, double y1, double width) {
        double d = Math.hypot(x1 - x0, y1 - y0);
        int n = Math.max(1, (int) Math.round(d / STEP));
        Root root = new Root();
        root.path = new float[n + 1][];
        for (int i = 0; i <= n; i++) {
            root.path[i] = new float[]{(float) (x0 + (x1 - x0) * i / n), (float) (y0 + (y1 - y0) * i / n)};
        }
        root.len = d;
        root.width = width;
        root.parent = -1;
        return root;
    }

    /** {x, y, normal x, normal y} at arc length s */
    private static double[] at(Root root, double s) {
        int n = root.path.length - 1;
        double step = root.len / n;
        double f = Math.max(0, Math.min(n, s / step));
        int i = Math.min(n - 1, (int) Math.floor(f));
        double t = f - i;
        float[] a = root.path[i], b = root.path[i + 1];
        double dx = b[0] - a[0], dy = b[1] - a[1], d = Math.hypot(dx, dy);
        if (d < 1e-9) {
            d = 1;
        }
        return new double[]{a[0] + dx * t, a[1] + dy * t, -dy / d, dx / d};
    }

    /** Half width at arc length s: thick at the base, fine at the tip */
    static double halfWidth(Root root, double s) {
        return root.width / 2 * (1 - 0.85 * Math.max(0, Math.min(1, s / root.len)));
    }

    /** The outline of the first 'grown' px of the root, ending in a point. False if none */
    static boolean outline(Root root, double grown, GeneralPath p) {
        grown = Math.min(grown, root.len);
        if (grown <= 0) {
            return false;
        }
        int k = Math.max(1, (int) Math.ceil(grown / STEP));
        double[][] pts = new double[k + 1][];
        for (int i = 0; i <= k; i++) {
            pts[i] = at(root, Math.min(grown, i * STEP));
        }
        for (int i = 0; i < k; i++) {
            double w = halfWidth(root, Math.min(grown, i * STEP));
            float x = (float) (pts[i][0] + pts[i][2] * w), y = (float) (pts[i][1] + pts[i][3] * w);
            if (i == 0) {
                p.moveTo(x, y);
            } else {
                p.lineTo(x, y);
            }
        }
        p.lineTo((float) pts[k][0], (float) pts[k][1]);   // the tip
        for (int i = k - 1; i >= 0; i--) {
            double w = halfWidth(root, Math.min(grown, i * STEP));
            p.lineTo((float) (pts[i][0] - pts[i][2] * w), (float) (pts[i][1] - pts[i][3] * w));
        }
        p.closePath();
        return true;
    }

    /** The stretch of the root from s0 to s1, 'scale' x its width. False if empty */
    static boolean stretch(Root root, double s0, double s1, double scale, GeneralPath p) {
        s0 = Math.max(0, s0);
        s1 = Math.min(root.len, s1);
        if (s1 <= s0) {
            return false;
        }
        int k = Math.max(1, (int) Math.ceil((s1 - s0) / STEP));
        double[][] pts = new double[k + 1][];
        double[] ws = new double[k + 1];
        for (int i = 0; i <= k; i++) {
            double s = s0 + (s1 - s0) * i / k;
            pts[i] = at(root, s);
            ws[i] = halfWidth(root, s) * scale;
        }
        for (int i = 0; i <= k; i++) {
            float x = (float) (pts[i][0] + pts[i][2] * ws[i]), y = (float) (pts[i][1] + pts[i][3] * ws[i]);
            if (i == 0) {
                p.moveTo(x, y);
            } else {
                p.lineTo(x, y);
            }
        }
        for (int i = k; i >= 0; i--) {
            p.lineTo((float) (pts[i][0] - pts[i][2] * ws[i]), (float) (pts[i][1] - pts[i][3] * ws[i]));
        }
        p.closePath();
        return true;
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

    static Color[] earth() {
        return new Color[]{new Color(0x8A5A3B), new Color(0xC08A5B), new Color(0xE3C08E), new Color(0x6E4A33)};
    }

    static Color[] spectrum() {
        Color[] c = new Color[6];
        for (int q = 0; q < 6; q++) {
            c[q] = Color.getHSBColor(q / 6f, 1f, 1f);
        }
        return c;
    }
}
