/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Light Painting brush maths
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.create;

import java.awt.Color;
import java.awt.geom.GeneralPath;
import java.util.List;

/** The trail's outline, sparks and colours: no Swing */
final class LightMath {

    private LightMath() {
    }

    /** Points evenly spaced by arc length along the polyline (x, y only) */
    static float[][] resample(List<float[]> pts, float step) {
        int n = pts.size();
        if (n == 0) {
            return new float[0][];
        }
        double total = 0;
        for (int i = 1; i < n; i++) {
            total += Math.hypot(pts.get(i)[0] - pts.get(i - 1)[0], pts.get(i)[1] - pts.get(i - 1)[1]);
        }
        if (n == 1 || total < 1e-6) {
            return new float[][]{{pts.get(0)[0], pts.get(0)[1]}};
        }
        int m = (int) Math.floor(total / step + 1e-6) + 1;
        float[][] out = new float[m][];
        int seg = 1;
        double segStart = 0, segLen = Math.hypot(pts.get(1)[0] - pts.get(0)[0], pts.get(1)[1] - pts.get(0)[1]);
        for (int k = 0; k < m; k++) {
            double d = k * step;
            while (seg < n - 1 && d > segStart + segLen) {
                segStart += segLen;
                seg++;
                segLen = Math.hypot(pts.get(seg)[0] - pts.get(seg - 1)[0], pts.get(seg)[1] - pts.get(seg - 1)[1]);
            }
            double t = segLen < 1e-9 ? 0 : Math.min(1, (d - segStart) / segLen);
            float[] a = pts.get(seg - 1), b = pts.get(seg);
            out[k] = new float[]{(float) (a[0] + (b[0] - a[0]) * t), (float) (a[1] + (b[1] - a[1]) * t)};
        }
        return out;
    }

    /** Unit normals along the spine */
    static float[][] normals(float[][] sp) {
        int m = sp.length;
        float[][] nr = new float[m][2];
        for (int i = 0; i < m; i++) {
            int a = Math.max(0, i - 1), b = Math.min(m - 1, i + 1);
            float dx = sp[b][0] - sp[a][0], dy = sp[b][1] - sp[a][1];
            float d = (float) Math.hypot(dx, dy);
            if (d < 1e-6f) {
                nr[i][0] = 0;
                nr[i][1] = 1;
            } else {
                nr[i][0] = -dy / d;
                nr[i][1] = dx / d;
            }
        }
        return nr;
    }

    /** A filled strip from spine point i0 to i1, hw[i] out to each side */
    static void strip(GeneralPath p, float[][] sp, float[][] nr, double[] hw, int i0, int i1) {
        for (int i = i0; i <= i1; i++) {
            float x = (float) (sp[i][0] + nr[i][0] * hw[i]), y = (float) (sp[i][1] + nr[i][1] * hw[i]);
            if (i == i0) {
                p.moveTo(x, y);
            } else {
                p.lineTo(x, y);
            }
        }
        for (int i = i1; i >= i0; i--) {
            p.lineTo((float) (sp[i][0] - nr[i][0] * hw[i]), (float) (sp[i][1] - nr[i][1] * hw[i]));
        }
        p.closePath();
    }

    /** {x, y, vx, vy} of a spark t seconds after it left (x0, y0), gravity g down */
    static double[] sparkAt(double x0, double y0, double vx, double vy, double g, double t) {
        return new double[]{x0 + vx * t, y0 + vy * t + 0.5 * g * t * t, vx, vy + g * t};
    }

    /** Blend towards white by k (0..1) */
    static Color hot(Color c, float k) {
        k = Math.max(0, Math.min(1, k));
        return new Color(Math.round(c.getRed() + (255 - c.getRed()) * k), Math.round(c.getGreen() + (255 - c.getGreen()) * k),
                Math.round(c.getBlue() + (255 - c.getBlue()) * k));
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

    static Color[] spectrum() {
        Color[] c = new Color[6];
        for (int q = 0; q < 6; q++) {
            c[q] = Color.getHSBColor(q / 6f, 1f, 1f);
        }
        return c;
    }
}
