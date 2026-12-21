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
import java.awt.geom.GeneralPath;
import java.awt.geom.PathIterator;
import java.awt.geom.Rectangle2D;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Kinseam dot nibs: up to five drawn shapes a Brush Lab Dots layer lays down instead of round dots.
 * A nib is kept in the brush file as SVG path text, one closed path per shape, the shapes
 * separated by "|" (L1.nib = M -0.5 0 L 0.5 0 ... Z|M ...). Points live in the nib's box, -0.5 to
 * 0.5 each way, centred on the stroke; a dot's Size is the box's width.
 */
public final class AlcNib {

    public static final int MAX_SLOTS = 5, MAX_POINTS = 40, MAX_TEXT = 12000;
    /** how a Dots layer with more than one shape uses them */
    public static final String[] PICKS = {"order", "random"};

    /** One point: where it is, and its two curve handles (a corner's handles sit on the point) */
    public static final class Point {

        public float x, y, ix, iy, ox, oy;

        public Point(float x, float y) {
            this.x = ix = ox = x;
            this.y = iy = oy = y;
        }

        Point copy() {
            Point p = new Point(x, y);
            p.ix = ix;
            p.iy = iy;
            p.ox = ox;
            p.oy = oy;
            return p;
        }

        /** has curve handles (a smooth point) */
        public boolean smooth() {
            return ix != x || iy != y || ox != x || oy != y;
        }

        /** move the point and its handles together */
        public void moveBy(float dx, float dy) {
            x += dx;
            y += dy;
            ix += dx;
            iy += dy;
            ox += dx;
            oy += dy;
        }
    }

    /** One closed shape */
    public static final class Shape {

        public final List<Point> pts = new ArrayList<Point>();

        public Shape copy() {
            Shape s = new Shape();
            for (Point p : pts) {
                s.pts.add(p.copy());
            }
            return s;
        }
    }

    private static final Map<String, List<GeneralPath>> UNITS = Collections.synchronizedMap(new LinkedHashMap<String, List<GeneralPath>>(16, 0.75f, true) {

        @Override
        protected boolean removeEldestEntry(Map.Entry<String, List<GeneralPath>> e) {
            return size() > 64;
        }
    });

    private AlcNib() {
    }

    // ------------------------------------------------------------ shapes

    /** a regular polygon (sides 3..12); depth 0..0.9 pulls every other corner in, making a star */
    public static Shape polygon(int sides, float depth) {
        sides = Math.max(3, Math.min(12, sides));
        depth = Math.max(0, Math.min(0.9f, depth));
        Shape s = new Shape();
        int n = depth > 0 ? sides * 2 : sides;
        for (int i = 0; i < n; i++) {
            double a = -Math.PI / 2 + i * 2 * Math.PI / n;
            float r = depth > 0 && i % 2 == 1 ? 0.5f * (1 - depth) : 0.5f;
            s.pts.add(new Point(round((float) (r * Math.cos(a))), round((float) (r * Math.sin(a)))));
        }
        return s;
    }

    /** a circle the size of the box: four smooth points */
    public static Shape circle() {
        Shape s = new Shape();
        float k = 0.5f * 0.5523f;
        float[][] xy = {{0, -0.5f}, {0.5f, 0}, {0, 0.5f}, {-0.5f, 0}};
        for (float[] c : xy) {
            Point p = new Point(c[0], c[1]);
            // handles along the tangent (clockwise)
            float tx = -c[1] * 2 * k, ty = c[0] * 2 * k;
            p.ix = round(p.x - tx);
            p.iy = round(p.y - ty);
            p.ox = round(p.x + tx);
            p.oy = round(p.y + ty);
            s.pts.add(p);
        }
        return s;
    }

    /** smooth a corner (handles along its neighbours, a third of the way) or make a smooth point a corner */
    public static void toggleSmooth(Shape s, int i) {
        Point p = s.pts.get(i);
        if (p.smooth()) {
            p.ix = p.ox = p.x;
            p.iy = p.oy = p.y;
            return;
        }
        int n = s.pts.size();
        Point a = s.pts.get((i - 1 + n) % n), b = s.pts.get((i + 1) % n);
        float dx = (b.x - a.x) / 6, dy = (b.y - a.y) / 6;
        p.ix = round(p.x - dx);
        p.iy = round(p.y - dy);
        p.ox = round(p.x + dx);
        p.oy = round(p.y + dy);
    }

    /** a variation: every point (and its handles) moved by up to amount (0..1) of the box's half, from the seed */
    public static Shape randomized(Shape s, float amount, long seed) {
        Shape r = s.copy();
        float k = Math.max(0, Math.min(1, amount)) * 0.25f;
        if (k <= 0) {
            return r;
        }
        for (int i = 0; i < r.pts.size(); i++) {
            Point p = r.pts.get(i);
            float dx = (float) AlcLab.hash(seed, i * 4 + 1) * k, dy = (float) AlcLab.hash(seed, i * 4 + 2) * k;
            p.moveBy(dx, dy);
            if (p.smooth()) {
                float hx = (float) AlcLab.hash(seed, i * 4 + 3) * k * 0.5f, hy = (float) AlcLab.hash(seed, i * 4 + 4) * k * 0.5f;
                p.ix += hx;
                p.iy += hy;
                p.ox -= hx;
                p.oy -= hy;
            }
            clamp(p);
        }
        return r;
    }

    private static void clamp(Point p) {
        float dx = Math.max(-0.5f, Math.min(0.5f, p.x)) - p.x, dy = Math.max(-0.5f, Math.min(0.5f, p.y)) - p.y;
        p.moveBy(dx, dy);
        p.x = round(p.x);
        p.y = round(p.y);
        p.ix = round(p.ix);
        p.iy = round(p.iy);
        p.ox = round(p.ox);
        p.oy = round(p.oy);
    }

    /** the shape as a path */
    public static GeneralPath path(Shape s) {
        GeneralPath g = new GeneralPath(GeneralPath.WIND_NON_ZERO);
        int n = s.pts.size();
        if (n == 0) {
            return g;
        }
        Point first = s.pts.get(0);
        g.moveTo(first.x, first.y);
        for (int i = 1; i <= n; i++) {
            Point a = s.pts.get(i - 1), b = s.pts.get(i % n);
            if (a.ox == a.x && a.oy == a.y && b.ix == b.x && b.iy == b.y) {
                g.lineTo(b.x, b.y);
            } else {
                g.curveTo(a.ox, a.oy, b.ix, b.iy, b.x, b.y);
            }
        }
        g.closePath();
        return g;
    }

    // ------------------------------------------------------------ text

    /** the shapes as nib text ("" for none) */
    public static String write(List<Shape> shapes) {
        StringBuilder b = new StringBuilder();
        for (Shape s : shapes) {
            int n = s.pts.size();
            if (n < 2) {
                continue;
            }
            if (b.length() > 0) {
                b.append('|');
            }
            Point first = s.pts.get(0);
            b.append("M ").append(num(first.x)).append(' ').append(num(first.y));
            for (int i = 1; i <= n; i++) {
                Point a = s.pts.get(i - 1), p = s.pts.get(i % n);
                if (a.ox == a.x && a.oy == a.y && p.ix == p.x && p.iy == p.y) {
                    b.append(" L ");
                } else {
                    b.append(" C ").append(num(a.ox)).append(' ').append(num(a.oy)).append(' ')
                            .append(num(p.ix)).append(' ').append(num(p.iy)).append(' ');
                }
                b.append(num(p.x)).append(' ').append(num(p.y));
            }
            b.append(" Z");
        }
        return b.toString();
    }

    /** is this nib text (path letters M L C Z, numbers, spaces and |, not too long) */
    public static boolean valid(String t) {
        if (t == null || t.length() > MAX_TEXT) {
            return false;
        }
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (!(c >= '0' && c <= '9') && " .-MLCZ|".indexOf(c) < 0) {
                return false;
            }
        }
        return !parse(t).isEmpty() || t.trim().isEmpty();
    }

    /** read nib text; anything it can't read gives no shapes */
    public static List<Shape> parse(String t) {
        List<Shape> out = new ArrayList<Shape>();
        if (t == null || t.trim().isEmpty() || t.length() > MAX_TEXT) {
            return out;
        }
        try {
            for (String part : t.split("\\|")) {
                if (out.size() >= MAX_SLOTS) {
                    break;
                }
                String[] w = part.trim().split("\\s+");
                if (w.length < 3 || !"M".equals(w[0])) {
                    return new ArrayList<Shape>();
                }
                Shape s = new Shape();
                s.pts.add(new Point(f(w[1]), f(w[2])));
                int i = 3;
                boolean closed = false;
                while (i < w.length) {
                    String c = w[i];
                    Point prev = s.pts.get(s.pts.size() - 1);
                    if ("L".equals(c)) {
                        s.pts.add(new Point(f(w[i + 1]), f(w[i + 2])));
                        i += 3;
                    } else if ("C".equals(c)) {
                        prev.ox = f(w[i + 1]);
                        prev.oy = f(w[i + 2]);
                        Point p = new Point(f(w[i + 5]), f(w[i + 6]));
                        p.ix = f(w[i + 3]);
                        p.iy = f(w[i + 4]);
                        s.pts.add(p);
                        i += 7;
                    } else if ("Z".equals(c)) {
                        closed = true;
                        i++;
                    } else {
                        return new ArrayList<Shape>();
                    }
                }
                // the closing segment ends on the first point: its handle is the first point's
                Point first = s.pts.get(0), last = s.pts.get(s.pts.size() - 1);
                if (s.pts.size() > 1 && last.x == first.x && last.y == first.y) {
                    first.ix = last.ix;
                    first.iy = last.iy;
                    s.pts.remove(s.pts.size() - 1);
                }
                if (!closed || s.pts.size() < 2 || s.pts.size() > MAX_POINTS) {
                    return new ArrayList<Shape>();
                }
                out.add(s);
            }
        } catch (RuntimeException ex) {
            return new ArrayList<Shape>();
        }
        return out;
    }

    /** the nib's shapes as paths to draw with, one per shape (kept: the same text gives the same list) */
    public static List<GeneralPath> units(String t) {
        List<GeneralPath> u = UNITS.get(t);
        if (u == null) {
            List<GeneralPath> l = new ArrayList<GeneralPath>();
            for (Shape s : parse(t)) {
                l.add(path(s));
            }
            u = Collections.unmodifiableList(l);
            UNITS.put(t, u);
        }
        return u;
    }

    // ------------------------------------------------------------ SVG files

    /** write the shapes as an SVG (100 x 100, one path per shape) */
    public static void exportSvg(List<Shape> shapes, File f) throws java.io.IOException {
        StringBuilder b = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        b.append("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"100\" height=\"100\" viewBox=\"0 0 100 100\">\n");
        b.append("  <!-- Kinseam dot nib: one path per shape -->\n");
        int i = 1;
        for (Shape s : shapes) {
            Shape big = s.copy();
            for (Point p : big.pts) {
                p.x = p.x * 100 + 50;
                p.y = p.y * 100 + 50;
                p.ix = p.ix * 100 + 50;
                p.iy = p.iy * 100 + 50;
                p.ox = p.ox * 100 + 50;
                p.oy = p.oy * 100 + 50;
            }
            b.append("  <path id=\"nib-").append(i++).append("\" fill=\"#000000\" d=\"")
                    .append(write(java.util.Arrays.asList(big))).append("\"/>\n");
        }
        b.append("</svg>\n");
        java.nio.file.Files.write(f.toPath(), b.toString().getBytes("UTF-8"));
    }

    /** an SVG's shapes (at most 5), each fitted to the nib's box; curves stay curves */
    public static List<Shape> importSvg(File f) {
        List<Shape> out = new ArrayList<Shape>();
        List<GeneralPath> parts = AlcSvg.read(f);
        for (GeneralPath g : parts) {
            Rectangle2D b = g.getBounds2D();
            double size = Math.max(b.getWidth(), b.getHeight());
            if (size <= 0) {
                continue;
            }
            AffineTransform t = new AffineTransform();
            t.scale(1 / size, 1 / size);
            t.translate(-b.getCenterX(), -b.getCenterY());
            Shape s = fromPath(g.getPathIterator(t));
            if (s != null) {
                out.add(s);
            }
            if (out.size() >= MAX_SLOTS) {
                break;
            }
        }
        return out;
    }

    /** the first closed outline of a path as a nib shape (lines and cubic curves; quadratics made cubic) */
    private static Shape fromPath(PathIterator it) {
        Shape s = new Shape();
        float[] c = new float[6];
        float cx = 0, cy = 0;
        while (!it.isDone()) {
            int type = it.currentSegment(c);
            if (type == PathIterator.SEG_MOVETO) {
                if (s.pts.size() >= 2) {
                    break;   // the next outline: only the first is kept
                }
                s.pts.clear();
                s.pts.add(new Point(round(c[0]), round(c[1])));
                cx = c[0];
                cy = c[1];
            } else if (type == PathIterator.SEG_LINETO) {
                s.pts.add(new Point(round(c[0]), round(c[1])));
                cx = c[0];
                cy = c[1];
            } else if (type == PathIterator.SEG_QUADTO || type == PathIterator.SEG_CUBICTO) {
                if (s.pts.isEmpty()) {
                    s.pts.add(new Point(round(cx), round(cy)));
                }
                float o1x, o1y, i2x, i2y, ex, ey;
                if (type == PathIterator.SEG_QUADTO) {
                    o1x = cx + 2f / 3 * (c[0] - cx);
                    o1y = cy + 2f / 3 * (c[1] - cy);
                    i2x = c[2] + 2f / 3 * (c[0] - c[2]);
                    i2y = c[3] + 2f / 3 * (c[1] - c[3]);
                    ex = c[2];
                    ey = c[3];
                } else {
                    o1x = c[0];
                    o1y = c[1];
                    i2x = c[2];
                    i2y = c[3];
                    ex = c[4];
                    ey = c[5];
                }
                Point prev = s.pts.get(s.pts.size() - 1);
                prev.ox = round(o1x);
                prev.oy = round(o1y);
                Point p = new Point(round(ex), round(ey));
                p.ix = round(i2x);
                p.iy = round(i2y);
                s.pts.add(p);
                cx = ex;
                cy = ey;
            } else if (type == PathIterator.SEG_CLOSE) {
                if (s.pts.size() >= 2) {
                    break;
                }
            }
            it.next();
        }
        if (s.pts.size() > 1) {
            Point first = s.pts.get(0), last = s.pts.get(s.pts.size() - 1);
            if (Math.abs(last.x - first.x) < 0.002f && Math.abs(last.y - first.y) < 0.002f) {
                first.ix = last.ix;
                first.iy = last.iy;
                s.pts.remove(s.pts.size() - 1);
            }
        }
        if (s.pts.size() < 2) {
            return null;
        }
        while (s.pts.size() > MAX_POINTS) {
            // too detailed: keep every other point (as corners)
            Shape t = new Shape();
            for (int i = 0; i < s.pts.size(); i += 2) {
                Point p = s.pts.get(i);
                t.pts.add(new Point(p.x, p.y));
            }
            s = t;
        }
        return s;
    }

    // ------------------------------------------------------------ helpers

    static float round(float v) {
        return Math.round(v * 1000) / 1000f;
    }

    private static String num(float v) {
        float r = round(v);
        if (r == 0) {
            return "0";
        }
        String s = String.format(Locale.ROOT, "%.3f", r);
        while (s.endsWith("0")) {
            s = s.substring(0, s.length() - 1);
        }
        return s.endsWith(".") ? s.substring(0, s.length() - 1) : s;
    }

    private static float f(String s) {
        float v = Float.parseFloat(s);
        if (Float.isNaN(v) || Float.isInfinite(v) || Math.abs(v) > 1000) {
            throw new NumberFormatException(s);
        }
        return v;
    }
}
