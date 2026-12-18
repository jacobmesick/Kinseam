/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Frequency Bloom brush: the maths, kept apart so it can be tested headless
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.Color;
import java.awt.geom.GeneralPath;

/** Petal shapes, how open the rings are, and their colours */
final class BloomMath {

    static final int BASS = 0, MID = 1, HIGH = 2;
    /** The golden angle: petal k of a spiral sits k of these round (sunflower seeds) */
    static final double GOLDEN = Math.PI * (3 - Math.sqrt(5));
    /** How open the Open slider at 100 holds a bloom in silence */
    static final double REST = 0.6;
    /** Petal length of each ring, outside in, as a share of the bloom's size */
    private static final double[] RING_SCALE = {1.0, 0.72, 0.46};

    private BloomMath() {
    }

    /**
     * One petal: base, left controls, tip, right controls (6 points). It points along
     * 'angle' from (cx, cy), starts 'inner' out and is 'length' long and 2 * 'half' wide.
     */
    static double[][] petal(double cx, double cy, double angle, double inner, double length, double half) {
        double c = Math.cos(angle), s = Math.sin(angle);
        double[][] local = {{inner, 0}, {inner + 0.2 * length, -half}, {inner + 1.05 * length, -0.8 * half},
            {inner + length, 0}, {inner + 1.05 * length, 0.8 * half}, {inner + 0.2 * length, half}};
        double[][] out = new double[6][];
        for (int i = 0; i < 6; i++) {
            out[i] = new double[]{cx + c * local[i][0] - s * local[i][1], cy + s * local[i][0] + c * local[i][1]};
        }
        return out;
    }

    /** Adds a petal from {@link #petal} to a path */
    static void append(GeneralPath g, double[][] p) {
        g.moveTo((float) p[0][0], (float) p[0][1]);
        g.curveTo((float) p[1][0], (float) p[1][1], (float) p[2][0], (float) p[2][1], (float) p[3][0], (float) p[3][1]);
        g.curveTo((float) p[4][0], (float) p[4][1], (float) p[5][0], (float) p[5][1], (float) p[0][0], (float) p[0][1]);
        g.closePath();
    }

    /** How open a ring is, 0 (bud) to 1: the rest openness plus the music, scaled by React */
    static double openness(double rest, double level, double hit, double react) {
        double o = rest * REST + react * (0.7 * level + 0.6 * hit);
        return Math.max(0, Math.min(1, o));
    }

    /** A hit's envelope at a bloom 'delay' ms down the stroke: 1 when it arrives, then decays */
    static double hitEnv(long now, long hitAt, long delay, double tau) {
        if (hitAt < 0) {
            return 0;
        }
        double t = now - hitAt - delay;
        return t < 0 ? 0 : Math.exp(-t / tau);
    }

    /** Where petal k (petal i of ring r) points: evenly round each ring, or on the golden spiral */
    static double layoutAngle(int k, int perRing, int ring, double spiral) {
        double ringA = 2 * Math.PI * (k % perRing) / perRing + ring * Math.PI / perRing;
        return ringA + (k * GOLDEN - ringA) * spiral;
    }

    static double petalLength(double size, int ring, double open) {
        return size * RING_SCALE[Math.min(ring, RING_SCALE.length - 1)] * (0.3 + 0.7 * open);
    }

    /** Half a petal's width: wider when open, narrower when there are more petals */
    static double halfWidth(double length, int perRing, double open) {
        return length * (0.14 + 0.3 * open) * Math.min(1.2, 7.0 / perRing);
    }

    /** The band that drives a ring (ring 0 is the outside) */
    static int band(int ring, int rings) {
        if (ring == 0) {
            return BASS;
        }
        return ring == rings - 1 ? HIGH : MID;
    }

    /** A ring's colour: two colours run outside to inside; a palette cycles round */
    static Color ringColour(Color[] pal, int ring, int rings, double shift) {
        if (pal == null || pal.length == 0) {
            return Color.WHITE;
        }
        if (pal.length == 2) {
            double t = rings <= 1 ? 0 : ring / (double) (rings - 1);
            return mix(pal[0], pal[1], t);
        }
        return paletteAt(pal, ring / (double) Math.max(1, rings) + shift);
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

    /** How many rings (from the outside) get a gold rim with this many petals moving */
    static int rimRings(int petalsLive, int budget) {
        if (petalsLive <= budget) {
            return 3;
        }
        return petalsLive <= 2 * budget ? 1 : 0;
    }

    /** A new bloom growing in, t from 0 to 1 (and on): ease out with a small overshoot */
    static double grow(double t) {
        if (t <= 0) {
            return 0;
        }
        if (t >= 1) {
            return 1;
        }
        double k = 1.2, u = t - 1;
        return 1 + u * u * ((k + 1) * u + k);
    }
}
