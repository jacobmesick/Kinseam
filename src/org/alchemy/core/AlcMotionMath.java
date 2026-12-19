/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;

/**
 * Kinseam Motion maths, kept apart from the canvas so it can be tested:
 * how one frame of motion moves one stroke in each style, Breathe, and the
 * settings as one line (for Scenes).
 */
final class AlcMotionMath {

    static final int TOGETHER = 0, EACH = 1, SCATTER = 2, WHIRLPOOL = 3, TUNNEL = 4;
    static final String[] STYLES = {"Together", "Each stroke", "Scatter", "Whirlpool", "Tunnel"};
    static final String[] STYLE_TIPS = {
        "The whole drawing turns, zooms and drifts as one - zoom in for a tunnel, out for a vortex",
        "Every stroke turns and grows (or shrinks) around its own middle, where it is",
        "Strokes fly straight out from the centre (Zoom sets the speed) without growing; Spin turns them around it",
        "Strokes near the centre turn much faster than far ones, like water down a drain",
        "Strokes fly out of the centre and speed up as they come at you; off the page they are gone. "
        + "Zoom below zero pulls them back in until they vanish. Fog dims them near the centre"};
    /** Fog for lines without one (scenes and sets saved before Tunnel) */
    static final int FOG_DEFAULT = 40;
    static final int CENTRE_MIDDLE = 0, CENTRE_LAST = 1, CENTRE_PEN = 2;
    static final String[] CENTRES = {"Middle", "Last stroke", "Pen"};
    static final int[] BREATHE_BARS = {0, 1, 2, 4, 8};

    private AlcMotionMath() {
    }

    /**
     * One frame's move for a stroke.
     * @param style  TOGETHER, EACH, SCATTER, WHIRLPOOL or TUNNEL
     * @param c      the motion centre
     * @param b      the stroke's bounds (EACH, SCATTER and WHIRLPOOL use its middle)
     * @param view   the canvas (WHIRLPOOL uses its size)
     * @param angle  turn this frame, radians
     * @param factor zoom this frame (1 = none)
     */
    static AffineTransform transform(int style, Point2D.Float c, Rectangle2D b, Rectangle2D view,
            double angle, double factor, float dx, float dy) {
        AffineTransform t = new AffineTransform();
        double mx = b.getCenterX(), my = b.getCenterY();
        switch (style) {
            case EACH:
                t.translate(mx + dx, my + dy);
                t.rotate(angle);
                t.scale(factor, factor);
                t.translate(-mx, -my);
                return t;
            case SCATTER:
                // turn around the centre, then push the stroke out along its line from the centre
                t.translate(c.x + dx, c.y + dy);
                t.rotate(angle);
                t.translate(-c.x, -c.y);
                t.translate((mx - c.x) * (factor - 1), (my - c.y) * (factor - 1));
                return t;
            case WHIRLPOOL:
                double r = Math.max(1, Math.hypot(view.getWidth(), view.getHeight()) / 2);
                double d = Math.hypot(mx - c.x, my - c.y);
                double w = r / (d + r * 0.25);
                t.translate(c.x + dx, c.y + dy);
                t.rotate(angle * w);
                t.scale(factor, factor);
                t.translate(-c.x, -c.y);
                return t;
            case TUNNEL:
                // perspective: the further out a stroke is, the faster it comes at you
                double rr = Math.max(1, Math.hypot(view.getWidth(), view.getHeight()) / 2);
                double k = Math.pow(factor, 1 + 2 * Math.hypot(mx - c.x, my - c.y) / rr);
                t.translate(c.x + dx, c.y + dy);
                t.rotate(angle);
                t.scale(k, k);
                t.translate(-c.x, -c.y);
                return t;
            default:
                t.translate(c.x + dx, c.y + dy);
                t.rotate(angle);
                t.scale(factor, factor);
                t.translate(-c.x, -c.y);
                return t;
        }
    }

    /**
     * Breathe: which way and how hard the zoom goes now, 1 (as set) to -1 (the other way),
     * easing over the given number of bars. 0 bars = off (always 1).
     * @param beats beats since the bar grid's start (AlcAudioClock.beatsNow())
     */
    static double breathe(double beats, int bars) {
        if (bars <= 0) {
            return 1;
        }
        return Math.cos(Math.PI * beats / (4.0 * bars));
    }

    /**
     * Tunnel fog: how much of a stroke shows, 0 (lost in the fog) to 1 (clear). Strokes small
     * and close to the vanishing point are dim; by 60% of the way to the corner they are clear.
     * @param fog 0 (off) to 100
     */
    static float fog(int fog, Point2D.Float c, Rectangle2D b, Rectangle2D view) {
        if (fog <= 0) {
            return 1f;
        }
        double r = Math.max(1, Math.hypot(view.getWidth(), view.getHeight()) / 2);
        double d = Math.hypot(b.getCenterX() - c.x, b.getCenterY() - c.y);
        double near = Math.max(d, Math.hypot(b.getWidth(), b.getHeight()) / 2) / r;
        double x = Math.min(1, near / 0.6);
        double smooth = x * x * (3 - 2 * x);
        return (float) (1 - Math.min(100, fog) / 100.0 * (1 - smooth));
    }

    static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** Every Motion setting, as one line "on;style;spin;zoom;driftX;driftY;music;kick;breathe;centre;fog"
     *  (lines from before Tunnel have no fog: they read with FOG_DEFAULT) */
    static final class Settings {

        boolean on;
        int style, spin, zoom, driftX, driftY, react, kick, breathe, centre;
        int fog = FOG_DEFAULT;

        @Override
        public String toString() {
            return (on ? "on" : "off") + ";" + style + ";" + spin + ";" + zoom + ";" + driftX + ";" + driftY + ";"
                    + react + ";" + kick + ";" + breathe + ";" + centre + ";" + fog;
        }

        /** null if it isn't a Motion line; numbers out of range are clamped, unknown styles and centres become the first */
        static Settings parse(String line) {
            if (line == null) {
                return null;
            }
            String[] p = line.trim().split(";");
            if ((p.length != 10 && p.length != 11) || !(p[0].equals("on") || p[0].equals("off"))) {
                return null;
            }
            try {
                Settings s = new Settings();
                s.on = p[0].equals("on");
                s.style = Integer.parseInt(p[1].trim());
                if (s.style < 0 || s.style >= STYLES.length) {
                    s.style = TOGETHER;
                }
                s.spin = clamp(Integer.parseInt(p[2].trim()), -100, 100);
                s.zoom = clamp(Integer.parseInt(p[3].trim()), -100, 100);
                s.driftX = clamp(Integer.parseInt(p[4].trim()), -100, 100);
                s.driftY = clamp(Integer.parseInt(p[5].trim()), -100, 100);
                s.react = clamp(Integer.parseInt(p[6].trim()), 0, 100);
                s.kick = clamp(Integer.parseInt(p[7].trim()), 0, 100);
                s.breathe = clamp(Integer.parseInt(p[8].trim()), 0, 8);
                s.centre = Integer.parseInt(p[9].trim());
                if (s.centre < 0 || s.centre >= CENTRES.length) {
                    s.centre = CENTRE_MIDDLE;
                }
                s.fog = p.length > 10 ? clamp(Integer.parseInt(p[10].trim()), 0, 100) : FOG_DEFAULT;
                return s;
            } catch (NumberFormatException e) {
                return null;
            }
        }
    }
}
