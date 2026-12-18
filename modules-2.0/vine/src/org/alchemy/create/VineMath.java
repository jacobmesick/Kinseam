/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Vine brush maths
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.Color;
import java.awt.geom.GeneralPath;
import org.alchemy.core.AlcAudioSections;

/** The Vine brush's maths: no Swing, no canvas, so it can be tested on its own. */
final class VineMath {

    static final Color BROWN = new Color(112, 84, 46);
    /** how far a fresh leaf stands off the stem, radians */
    static final double LEAF_OUT = 0.9;
    /** the tip of the stem, as a share of the root's width */
    static final double TIP = 0.15;

    private VineMath() {
    }

    // ------------------------------------------------------------------ music

    /** Eases v towards target; secs is about the time to get most of the way */
    static double approach(double v, double target, double dt, double secs) {
        double k = 1 - Math.exp(-dt * 3 / Math.max(1e-3, secs));
        return v + (target - v) * k;
    }

    /** How open the flowers want to be: buds in a breakdown, opening through a build, wide on the drop */
    static double bloomTarget(int section, int sectionBars, float level, boolean ready) {
        if (!ready) {
            return 0.35 + 0.65 * Math.min(1, level * 1.5);
        }
        switch (section) {
            case AlcAudioSections.DROP:
                return 1;
            case AlcAudioSections.BUILD:
                return Math.min(0.95, 0.35 + 0.15 * sectionBars);
            case AlcAudioSections.BREAKDOWN:
                return 0.2;
            default:
                return 0.55 + 0.45 * Math.min(1, level * 1.5);
        }
    }

    /** Under this loudness (after auto-gain) the music counts as gone */
    static final float QUIET = 0.03f;

    static boolean isQuiet(float level) {
        return level < QUIET;
    }

    /** How alive the vine is: 1 = green and perky, 0 = wilted. Quiet for over 1.5 s wilts it */
    static double vigorTarget(float level, double quietSecs, int section) {
        if (isQuiet(level) && quietSecs > 1.5) {
            return Math.max(0, 1 - (quietSecs - 1.5) / 3);
        }
        return section == AlcAudioSections.BREAKDOWN ? 0.6 : 1;
    }

    /** How fast the stem grows along the stroke, px a second */
    static double growSpeed(int grow, float level) {
        double base = 40 + Math.pow(grow / 100.0, 2) * 1400;
        return base * (0.6 + 0.8 * Math.min(1, level * 1.5));
    }

    // ------------------------------------------------------------------ shape

    /** Stem width at arc position s of a stem grown to 'grown' px */
    static double width(double s, double grown, double base) {
        double t = grown <= 0 ? 1 : Math.max(0, Math.min(1, s / grown));
        return base * (1 - (1 - TIP) * t);
    }

    /** Arc positions of the leaf nodes: every 'spacing' px, half a gap in */
    static double[] nodes(double length, double spacing) {
        if (spacing <= 0 || length <= 0) {
            return new double[0];
        }
        int n = (int) Math.floor((length - spacing / 2) / spacing) + 1;
        n = Math.max(0, n);
        double[] r = new double[n];
        for (int i = 0; i < n; i++) {
            r[i] = spacing / 2 + i * spacing;
        }
        return r;
    }

    /** Signed difference a - b, in -PI..PI */
    static double angleDiff(double a, double b) {
        double d = (a - b) % (2 * Math.PI);
        if (d > Math.PI) {
            d -= 2 * Math.PI;
        } else if (d < -Math.PI) {
            d += 2 * Math.PI;
        }
        return d;
    }

    /** Blend from angle a to b the short way round */
    static double lerpAngle(double a, double b, double t) {
        return a + angleDiff(b, a) * t;
    }

    /** A leaf's angle: off the stem to one side (side -1 or 1), hanging down as it wilts, plus sway */
    static double leafAngle(double stemAngle, int side, double wilt, double sway) {
        double fresh = stemAngle + side * LEAF_OUT;
        return lerpAngle(fresh, Math.PI / 2, Math.max(0, Math.min(1, wilt)) * 0.8) + sway;
    }

    /** An almond leaf from its base (x, y), pointing at 'angle' */
    static GeneralPath leaf(double x, double y, double angle, double len, double width) {
        GeneralPath p = new GeneralPath();
        if (len <= 0.2) {
            return p;
        }
        double c = Math.cos(angle), s = Math.sin(angle);
        double nx = -s, ny = c;
        double tx = x + c * len, ty = y + s * len;
        // the widest point a little before the middle; the control points sit past it
        double mx = x + c * len * 0.42, my = y + s * len * 0.42;
        double w = width * 0.95;
        p.moveTo((float) x, (float) y);
        p.quadTo((float) (mx + nx * w), (float) (my + ny * w), (float) tx, (float) ty);
        p.quadTo((float) (mx - nx * w), (float) (my - ny * w), (float) x, (float) y);
        p.closePath();
        return p;
    }

    /** A flower: 'left' of its 'petals' petals, opening from a bud (open 0) to wide (open 1) */
    static GeneralPath flower(double x, double y, double r, int petals, double open, double rot, int left) {
        GeneralPath p = new GeneralPath();
        if (left <= 0 || r <= 0) {
            return p;
        }
        double o = Math.max(0, Math.min(1, open));
        double len = r * (0.35 + 0.65 * o);
        double half = Math.max(0.6, len * (0.18 + 0.32 * o) * 5.0 / Math.max(3, petals));
        for (int i = 0; i < left; i++) {
            double a = rot + i * 2 * Math.PI / petals;
            // a bud: petals folded together, pointing the same way
            a = lerpAngle(rot, a, 0.25 + 0.75 * o);
            p.append(petal(x, y, a, len, half), false);
        }
        return p;
    }

    /** A petal, also used for a falling one */
    static GeneralPath petal(double x, double y, double a, double len, double half) {
        double c = Math.cos(a), s = Math.sin(a);
        double nx = -s, ny = c;
        GeneralPath p = new GeneralPath();
        p.moveTo((float) x, (float) y);
        double mx = x + c * len * 0.6, my = y + s * len * 0.6;
        p.curveTo((float) (x + nx * half), (float) (y + ny * half), (float) (mx + nx * half * 1.4), (float) (my + ny * half * 1.4),
                (float) (x + c * len), (float) (y + s * len));
        p.curveTo((float) (mx - nx * half * 1.4), (float) (my - ny * half * 1.4), (float) (x - nx * half), (float) (y - ny * half),
                (float) x, (float) y);
        p.closePath();
        return p;
    }

    /** A tendril: a spiral of 'turns' from the node, curling to one side, grown 0..1 */
    static GeneralPath tendril(double x, double y, double angle, int side, double len, double grown) {
        GeneralPath p = new GeneralPath();
        double g = Math.max(0, Math.min(1, grown));
        if (g <= 0 || len <= 0) {
            return p;
        }
        int steps = 18;
        double a = angle, px = x, py = y;
        p.moveTo((float) px, (float) py);
        double seg = len * g / steps;
        for (int i = 1; i <= steps; i++) {
            // the curl tightens towards the end
            a += side * (0.12 + 0.5 * i / (double) steps);
            px += Math.cos(a) * seg * (1 - 0.5 * i / (double) steps);
            py += Math.sin(a) * seg * (1 - 0.5 * i / (double) steps);
            p.lineTo((float) px, (float) py);
        }
        return p;
    }

    /** A colour wilting to brown: vigor 1 keeps it, 0 is brown as far as 'wilt' (0..1) allows */
    static Color tint(Color c, double vigor, double wilt) {
        double t = Math.max(0, Math.min(1, (1 - vigor) * wilt));
        if (t <= 0) {
            return c;
        }
        return new Color(
                (int) Math.round(c.getRed() + (BROWN.getRed() - c.getRed()) * t),
                (int) Math.round(c.getGreen() + (BROWN.getGreen() - c.getGreen()) * t),
                (int) Math.round(c.getBlue() + (BROWN.getBlue() - c.getBlue()) * t));
    }

    // ------------------------------------------------------------------ shedding

    /** Petals dropped on a drop */
    static int shedCount(int left, int shed) {
        if (left <= 0 || shed <= 0) {
            return 0;
        }
        return Math.max(1, Math.min(left, (int) Math.round(left * shed / 100.0)));
    }

    /** Whether a leaf falls on a drop, for a random r in 0..1 */
    static boolean leafFalls(double r, int shed) {
        return r < shed / 100.0 * 0.35;
    }

    /** A falling petal or leaf: drifts down, rocking side to side, and fades */
    static final class Bit {

        double x, y, vx, vy, rot, vr, phase, life = 1;
        final double lifeSecs;
        boolean leaf;
        double size;

        Bit(double x, double y, double rot, long seed) {
            java.util.Random r = new java.util.Random(seed);
            this.x = x;
            this.y = y;
            this.rot = rot;
            vx = (r.nextDouble() - 0.5) * 60;
            vy = -20 - r.nextDouble() * 40;
            vr = (r.nextDouble() - 0.5) * 4;
            phase = r.nextDouble() * 6.28;
            lifeSecs = 2.5 + r.nextDouble() * 2;
        }

        void step(double dt) {
            vy = Math.min(90, vy + 120 * dt);    // light things reach a slow fall
            vx *= Math.exp(-dt * 1.5);
            phase += dt * 3;
            x += (vx + Math.sin(phase) * 25) * dt;
            y += vy * dt;
            rot += (vr + Math.cos(phase) * 0.8) * dt;
            life -= dt / lifeSecs;
        }

        boolean alive() {
            return life > 0;
        }
    }
}
