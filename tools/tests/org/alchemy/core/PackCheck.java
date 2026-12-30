/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.Random;

/** Outlines packed for the graphics card: what is packed covers just what the outline fills, and the rest is refused */
public class PackCheck {

    static int bad;

    static void check(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        bad += ok ? 0 : 1;
    }

    static BufferedImage picture() {
        return new BufferedImage(400, 400, BufferedImage.TYPE_INT_RGB);
    }

    static BufferedImage filled(Shape s) {
        BufferedImage i = picture();
        Graphics2D g = i.createGraphics();
        g.setColor(Color.WHITE);
        g.fill(s);
        g.dispose();
        return i;
    }

    /** the triangles the card makes of a pack */
    static BufferedImage packed(AlcPack p) {
        BufferedImage i = picture();
        Graphics2D g = i.createGraphics();
        g.setColor(Color.WHITE);
        for (int a = 0; a + 1 < p.n; a++) {
            int o = a * 4;
            if (p.t[o] > 1e29f || p.t[o + 4] > 1e29f) {
                continue;
            }
            three(g, p.t, o, o + 4, o + 2);
            three(g, p.t, o + 4, o + 6, o + 2);
        }
        g.dispose();
        return i;
    }

    static void three(Graphics2D g, float[] t, int a, int b, int c) {
        Path2D.Float f = new Path2D.Float();
        f.moveTo(t[a], t[a + 1]);
        f.lineTo(t[b], t[b + 1]);
        f.lineTo(t[c], t[c + 1]);
        f.closePath();
        g.fill(f);
    }

    /** pixels that differ, but for a few along its edges */
    static int differ(BufferedImage a, BufferedImage b) {
        int c = 0;
        for (int y = 0; y < 400; y++) {
            for (int x = 0; x < 400; x++) {
                c += a.getRGB(x, y) != b.getRGB(x, y) ? 1 : 0;
            }
        }
        return c;
    }

    static void same(String what, Shape s) {
        AlcPack p = new AlcPack();
        boolean ok = p.fill(s, 0.1);
        Path2D.Float flat = new Path2D.Float();   // (the card draws curves as short lines either way)
        flat.append(s.getPathIterator(null, 0.1), false);
        int d = ok ? differ(filled(flat), packed(p)) : -1;
        check(ok && d <= 8, what + ": packed, " + d + " pixels differ, " + p.corners() + " corners");
    }

    static void refused(String what, Shape s) {
        check(!new AlcPack().fill(s, 0.1), what + ": drawn as it always was");
    }

    static GeneralPath band(float x, float y, float half, float amp, boolean back) {
        GeneralPath g = new GeneralPath(GeneralPath.WIND_NON_ZERO);
        int n = 60;
        for (int i = 0; i < n * 2; i++) {
            int k = i < n ? i : n * 2 - 1 - i;
            float side = i < n == back ? -half : half;
            float px = x + k * 5, py = y + amp * (float) Math.sin(k * 0.15) + side;
            if (i == 0) {
                g.moveTo(px, py);
            } else {
                g.lineTo(px, py);
            }
        }
        g.closePath();
        return g;
    }

    static GeneralPath star(float x, float y, float r, int points) {
        GeneralPath g = new GeneralPath(GeneralPath.WIND_NON_ZERO);
        for (int i = 0; i < points * 2; i++) {
            double a = Math.PI * i / points, q = i % 2 == 0 ? r : r * 0.4;
            if (i == 0) {
                g.moveTo(x + q * Math.cos(a), y + q * Math.sin(a));
            } else {
                g.lineTo(x + q * Math.cos(a), y + q * Math.sin(a));
            }
        }
        g.closePath();
        return g;
    }

    static GeneralPath of(Shape... s) {
        GeneralPath g = new GeneralPath(GeneralPath.WIND_NON_ZERO);
        for (Shape q : s) {
            g.append(q, false);
        }
        return g;
    }

    public static void main(String[] args) {
        same("a band", band(40, 200, 8, 60, false));
        same("a band the other way round", band(40, 200, 8, 60, true));
        same("bands across each other", of(band(40, 200, 6, 60, false), band(40, 200, 6, -60, false)));
        same("a round dot", of(new Ellipse2D.Float(100, 100, 90, 90)));
        same("a tile", of(new Rectangle2D.Float(50, 60, 120, 70)));
        same("a star", star(200, 200, 120, 7));
        same("dots and a band apart from them, turning the other way",
                of(new Ellipse2D.Float(40, 20, 30, 30), new Ellipse2D.Float(300, 330, 30, 30), band(40, 200, 6, 60, false), band(40, 230, 6, 60, true)));

        GeneralPath ring = of(new Ellipse2D.Float(100, 100, 200, 200));
        refused("a ring (a hole turning the other way)", new Path2D.Float(ringOf()));
        GeneralPath even = new GeneralPath(GeneralPath.WIND_EVEN_ODD);
        even.append(ring, false);
        refused("an even-odd outline", even);
        refused("a band with one turning the other way across it", of(band(40, 200, 6, 60, false), band(40, 200, 6, -60, true)));
        GeneralPath c = new GeneralPath(GeneralPath.WIND_NON_ZERO);
        float[] q = {50, 50, 350, 50, 350, 100, 100, 100, 100, 300, 350, 300, 350, 350, 50, 350};
        c.moveTo(q[0], q[1]);
        for (int i = 2; i < q.length; i += 2) {
            c.lineTo(q[i], q[i + 1]);
        }
        c.closePath();
        AlcPack bent = new AlcPack();
        check(!bent.fill(c, 0.1) || differ(filled(c), packed(bent)) <= 8, "a bent shape: right, or drawn as it always was");

        // any shape at all: whatever is packed is right
        Random r = new Random(5);
        int did = 0, wrong = 0;
        for (int k = 0; k < 3000; k++) {
            GeneralPath g = new GeneralPath(GeneralPath.WIND_NON_ZERO);
            for (int part = 1 + r.nextInt(3); part > 0; part--) {
                float x = 80 + r.nextInt(240), y = 80 + r.nextInt(240);
                int n = 3 + r.nextInt(5), way = r.nextBoolean() ? 1 : -1;
                for (int i = 0; i < n; i++) {
                    double a = way * 2 * Math.PI * i / n, d = 15 + r.nextInt(60);
                    if (i == 0) {
                        g.moveTo(x + d * Math.cos(a), y + d * Math.sin(a));
                    } else {
                        g.lineTo(x + d * Math.cos(a), y + d * Math.sin(a));
                    }
                }
                g.closePath();
            }
            AlcPack p = new AlcPack();
            if (p.fill(g, 0.1)) {
                did++;
                wrong += differ(filled(g), packed(p)) > 16 ? 1 : 0;
            }
        }
        check(did > 300 && wrong == 0, "3,000 shapes at random: " + did + " packed, " + wrong + " of them wrong");

        AlcPack line = new AlcPack();
        GeneralPath l = new GeneralPath();
        l.moveTo(10, 10);
        l.lineTo(50, 10);
        l.lineTo(50, 60);
        l.moveTo(100, 100);
        l.lineTo(140, 100);
        check(line.line(l, 3, 0.1) && line.lines && line.n == 3 && line.half == 1.5f, "lines: one four to a piece");
        l.moveTo(200, 200);
        l.lineTo(200, 200);
        check(!line.line(l, 3, 0.1), "a line of one point is a dot: drawn as it always was");
        check(!new AlcPack().fill(new GeneralPath(), 0.1), "nothing: nothing packed");
        System.out.println(bad == 0 ? "PackCheck ok" : "PackCheck: " + bad + " FAILED");
        System.exit(bad == 0 ? 0 : 1);
    }

    private static Shape ringOf() {
        Area a = new Area(new Ellipse2D.Float(100, 100, 200, 200));
        a.subtract(new Area(new Ellipse2D.Float(150, 150, 100, 100)));
        GeneralPath g = new GeneralPath(GeneralPath.WIND_NON_ZERO);
        g.append(a, false);
        return g;
    }
}
