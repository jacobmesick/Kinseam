/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Erode: the maths, shared by the Erode affect and Brush Lab's Wear, kept apart so it can be tested
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.BasicStroke;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.PathIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Erode's maths. A stroke's age runs from 0 (as drawn) to 1 (gone). Filled strokes lose
 * bites that start on their edges and grow, and their edges wear in; lines break into
 * dashes whose gaps grow and get thinner. Everything fades out over the last quarter.
 */
public final class AlcErodeMath {

    /** Where the fade-out starts */
    public static final double FADE_FROM = 0.75;

    private AlcErodeMath() {
    }

    /** Age after dtMs more, for a life of lifeBars bars of barMs each */
    public static double step(double age, double dtMs, double barMs, double lifeBars) {
        double life = Math.max(1, barMs * Math.max(0.25, lifeBars));
        return Math.min(1, age + dtMs / life);
    }

    /** A kick chips some off: Kick 0..100 % adds up to 8 % of the life */
    public static double chip(double age, double kick) {
        return Math.min(1, age + Math.max(0, kick) / 100.0 * 0.08);
    }

    /** Which of n steps the age is in (the outline is only rebuilt when this changes) */
    public static int stage(double age, int n) {
        return (int) Math.max(0, Math.min(n, Math.floor(age * n + 1e-9)));
    }

    /** 1 while it erodes, then out over the last quarter */
    public static double fade(double age) {
        if (age <= FADE_FROM) {
            return 1;
        }
        double t = Math.min(1, (age - FADE_FROM) / (1 - FADE_FROM));
        return 1 - t * t * (3 - 2 * t);
    }

    /** A line's width as it ages: Thin 100 % takes it down to 40 % */
    public static double width(double w, double age, double thin) {
        return w * (1 - Math.max(0, Math.min(100, thin)) / 100.0 * 0.6 * age);
    }

    /** How far the edges of a filled stroke have worn in, px each side */
    public static double wear(double age, double thin) {
        return Math.max(0, Math.min(100, thin)) / 100.0 * 2.5 * age;
    }

    /** A bite's radius: none at first, growing with age; Crumble 0..100 % scales it */
    public static double bite(double size, double age, double crumble) {
        if (age <= 0) {
            return 0;
        }
        double k = 0.3 + 1.7 * Math.max(0, Math.min(100, crumble)) / 100.0;
        return size * k * Math.pow(age, 1.3);
    }

    /** Bite seeds on a single outline {x0,y0,x1,y1,...}: x, y, size each */
    public static float[] seeds(Random r, float[] outline, int n, float maxSize) {
        List<float[]> one = new ArrayList<float[]>();
        one.add(outline);
        return seeds(r, one, n, maxSize);
    }

    /** Bite seeds spread along the outlines by length (so the edges erode first): x, y, size each */
    public static float[] seeds(Random r, List<float[]> lines, int n, float maxSize) {
        double total = 0;
        for (float[] l : lines) {
            total += length(l);
        }
        float[] out = new float[n * 3];
        for (int i = 0; i < n; i++) {
            double at = r.nextDouble() * total;
            float x = 0, y = 0;
            boolean found = false;
            for (float[] l : lines) {
                for (int j = 0; j + 3 < l.length && !found; j += 2) {
                    double seg = Math.hypot(l[j + 2] - l[j], l[j + 3] - l[j + 1]);
                    if (at <= seg) {
                        double f = seg > 0 ? at / seg : 0;
                        x = (float) (l[j] + (l[j + 2] - l[j]) * f);
                        y = (float) (l[j + 1] + (l[j + 3] - l[j + 1]) * f);
                        found = true;
                    } else {
                        at -= seg;
                    }
                }
                if (found) {
                    break;
                }
            }
            if (!found && !lines.isEmpty() && lines.get(0).length >= 2) {
                x = lines.get(0)[0];
                y = lines.get(0)[1];
            }
            out[i * 3] = x;
            out[i * 3 + 1] = y;
            out[i * 3 + 2] = (float) (maxSize * (0.2 + 0.8 * r.nextDouble() * r.nextDouble() + 0.2 * r.nextDouble()));
        }
        return out;
    }

    /** Pits: bites that start inside a filled stroke (tried at random points in its bounds): x, y, size each */
    public static float[] pits(Random r, GeneralPath path, int n, float maxSize) {
        java.awt.geom.Rectangle2D b = path.getBounds2D();
        List<float[]> found = new ArrayList<float[]>();
        if (b.getWidth() > 0 && b.getHeight() > 0) {
            for (int tries = 0; tries < n * 8 && found.size() < n; tries++) {
                double x = b.getMinX() + r.nextDouble() * b.getWidth(), y = b.getMinY() + r.nextDouble() * b.getHeight();
                if (path.contains(x, y)) {
                    found.add(new float[]{(float) x, (float) y, (float) (maxSize * (0.2 + 0.5 * r.nextDouble()))});
                }
            }
        }
        float[] out = new float[found.size() * 3];
        for (int i = 0; i < found.size(); i++) {
            System.arraycopy(found.get(i), 0, out, i * 3, 3);
        }
        return out;
    }

    /** Two sets of seeds as one, in a shuffled order (so edge bites and pits take turns) */
    public static float[] mix(Random r, float[] a, float[] b) {
        int n = (a.length + b.length) / 3;
        float[] out = new float[n * 3];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        for (int i = n - 1; i > 0; i--) {
            int j = r.nextInt(i + 1);
            for (int k = 0; k < 3; k++) {
                float t = out[i * 3 + k];
                out[i * 3 + k] = out[j * 3 + k];
                out[j * 3 + k] = t;
            }
        }
        return out;
    }

    /** A filled stroke at an age: its bites (each starting a little later than the last) taken out */
    public static GeneralPath erode(GeneralPath path, float[] seeds, double age, double crumble) {
        return erode(path, seeds, age, crumble, 0);
    }

    /** ... and its edges worn in by wearPx each side */
    public static GeneralPath erode(GeneralPath path, float[] seeds, double age, double crumble, double wearPx) {
        if (age <= 0) {
            return new GeneralPath(path);
        }
        int n = seeds.length / 3;
        GeneralPath holes = new GeneralPath(GeneralPath.WIND_NON_ZERO);
        boolean any = false;
        for (int i = 0; i < n; i++) {
            double start = 0.5 * i / Math.max(1, n);   // bites come one after another
            double local = (age - start) / (1 - start);
            double rad = bite(seeds[i * 3 + 2], local, crumble);
            if (rad > 0.3) {
                holes.append(new Ellipse2D.Double(seeds[i * 3] - rad, seeds[i * 3 + 1] - rad, rad * 2, rad * 2), false);
                any = true;
            }
        }
        Area a = new Area(path);
        if (wearPx > 0.2) {
            a.subtract(new Area(new BasicStroke((float) (wearPx * 2), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND).createStrokedShape(path)));
        }
        if (any) {
            a.subtract(new Area(holes));
        }
        return new GeneralPath(a);
    }

    /** A line {x0,y0,...} at an age: the dashes left. The cells stay put, only the gaps grow */
    public static List<float[]> dash(float[] line, Random r, double age, double crumble) {
        List<float[]> out = new ArrayList<float[]>();
        double total = length(line);
        if (age <= 0 || total <= 0) {
            out.add(line.clone());
            return out;
        }
        double k = (0.3 + 1.7 * Math.max(0, Math.min(100, crumble)) / 100.0) * Math.pow(age, 1.3);
        double pos = 0;
        while (pos < total) {
            double cell = 20 + 40 * r.nextDouble();
            double gap = Math.min(cell, cell * k * (0.5 + r.nextDouble()) * 0.5);
            double end = Math.min(total, pos + cell - gap);
            if (end > pos) {
                out.add(piece(line, pos, end));
            }
            pos += cell;
        }
        return out;
    }

    /** Total length of dashes */
    public static double dashedLength(List<float[]> dashes) {
        double t = 0;
        for (float[] d : dashes) {
            t += length(d);
        }
        return t;
    }

    public static double length(float[] l) {
        double t = 0;
        for (int j = 0; j + 3 < l.length; j += 2) {
            t += Math.hypot(l[j + 2] - l[j], l[j + 3] - l[j + 1]);
        }
        return t;
    }

    /** The part of a polyline between two distances along it */
    public static float[] piece(float[] l, double from, double to) {
        List<Float> pts = new ArrayList<Float>();
        double at = 0;
        for (int j = 0; j + 3 < l.length; j += 2) {
            double seg = Math.hypot(l[j + 2] - l[j], l[j + 3] - l[j + 1]);
            double a = at, b = at + seg;
            if (b >= from && a <= to && seg > 0) {
                double f0 = Math.max(0, (from - a) / seg), f1 = Math.min(1, (to - a) / seg);
                if (pts.isEmpty()) {
                    pts.add((float) (l[j] + (l[j + 2] - l[j]) * f0));
                    pts.add((float) (l[j + 1] + (l[j + 3] - l[j + 1]) * f0));
                }
                pts.add((float) (l[j] + (l[j + 2] - l[j]) * f1));
                pts.add((float) (l[j + 1] + (l[j + 3] - l[j + 1]) * f1));
            }
            at = b;
        }
        float[] out = new float[pts.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = pts.get(i);
        }
        return out;
    }

    /** A path as polylines (curves flattened), one {x0,y0,...} per subpath */
    public static List<float[]> flatten(GeneralPath p) {
        List<float[]> out = new ArrayList<float[]>();
        List<Float> cur = new ArrayList<Float>();
        float[] c = new float[6];
        float sx = 0, sy = 0;
        for (PathIterator it = p.getPathIterator(null, 0.5); !it.isDone(); it.next()) {
            int t = it.currentSegment(c);
            if (t == PathIterator.SEG_MOVETO) {
                close(cur, out);
                cur.add(c[0]);
                cur.add(c[1]);
                sx = c[0];
                sy = c[1];
            } else if (t == PathIterator.SEG_LINETO) {
                cur.add(c[0]);
                cur.add(c[1]);
            } else if (t == PathIterator.SEG_CLOSE) {
                cur.add(sx);
                cur.add(sy);
                close(cur, out);
            }
        }
        close(cur, out);
        return out;
    }

    private static void close(List<Float> cur, List<float[]> out) {
        if (cur.size() >= 4) {
            float[] a = new float[cur.size()];
            for (int i = 0; i < a.length; i++) {
                a[i] = cur.get(i);
            }
            out.add(a);
        }
        cur.clear();
    }

    /** Dashes back into one path */
    public static GeneralPath toPath(List<float[]> dashes) {
        GeneralPath g = new GeneralPath();
        for (float[] d : dashes) {
            if (d.length < 4) {
                continue;
            }
            g.moveTo(d[0], d[1]);
            for (int j = 2; j + 1 < d.length; j += 2) {
                g.lineTo(d[j], d[j + 1]);
            }
        }
        return g;
    }
}
