/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.FlatteningPathIterator;
import java.awt.geom.GeneralPath;
import java.awt.geom.PathIterator;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Kinseam: an artist's own drawing, for the My SVG node: coloured shapes, back to front, centred on
 * 0,0 with its longer side 1. Never changed once made, so undo, copies and strokes share one. It is
 * saved in the brush's file as text, a shape a line, and what was saved is exactly what draws.
 */
public final class AlcDrawing {

    /** colours a drawing may be made of: what a layer has room for */
    static final int MAX_PARTS = AlcGraphRun.SLOTS;
    /** path commands read back from a brush's file: some shapes are saved with a few more than they came with */
    private static final int READ_POINTS = AlcSvg.MAX_POINTS * 2;
    /** even-odd shapes up to this many commands, and this many in all, are worked out exactly (it is slow) */
    private static final int EXACT = 300, EXACT_IN_ALL = 1000;

    /** Neighbouring shapes of one colour. Its path is for non-zero winding, also among other marks */
    static final class Part {

        final GeneralPath path = new GeneralPath(GeneralPath.WIND_NON_ZERO);
        /** null: the Layer's */
        final Color colour;
        final int alpha;
        int points;

        Part(Color colour, int alpha) {
            this.colour = colour;
            this.alpha = alpha;
        }

        boolean looks(Color c, int a) {
            return alpha == a && (c == null ? colour == null : c.equals(colour));
        }
    }

    /** the file it came from */
    public final String name;
    final List<Part> parts;
    /** all of it as one shape */
    final GeneralPath whole = new GeneralPath(GeneralPath.WIND_NON_ZERO);
    final int shapes, points;
    /** what was left out or joined, for the artist ("": nothing) */
    final String note;
    /** its lines in the file, without "svg" and the node */
    private final List<String> text;

    private AlcDrawing(String name, List<Part> parts, int shapes, String note, List<String> text) {
        this.name = AlcGraph.clean(name);
        this.parts = Collections.unmodifiableList(parts);
        this.shapes = shapes;
        this.note = note;
        this.text = text;
        int n = 0;
        for (Part p : parts) {
            whole.append(p.path, false);
            n += p.points;
        }
        points = n;
    }

    /** From an SVG file; null if there is nothing left of it at this size */
    static AlcDrawing from(AlcSvg.Doc d, String name) {
        List<Shape> l = new ArrayList<Shape>();
        for (AlcSvg.Item i : d.items) {
            l.add(new Shape(i.path, i.colour, i.alpha));
        }
        return make(l, name, d.left.isEmpty() ? "" : "Left out: " + AlcSvg.words(d.left) + ".");
    }

    /** the last picture made of it, for the Lab's window only */
    private BufferedImage picture;
    private Color pictureLayer;

    /** It, small: so many pixels each way. Layer: the colour for shapes without one */
    BufferedImage picture(int px, Color layer) {
        if (picture == null || picture.getWidth() != px || !layer.equals(pictureLayer)) {
            BufferedImage im = new BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g2 = im.createGraphics();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g2.translate(px / 2.0, px / 2.0);
            g2.scale(px, px);
            for (Part p : parts) {
                Color k = p.colour == null ? layer : p.colour;
                g2.setColor(new Color(k.getRed(), k.getGreen(), k.getBlue(), p.alpha));
                g2.fill(p.path);
            }
            g2.dispose();
            picture = im;
            pictureLayer = layer;
        }
        return picture;
    }

    /** "7 shapes, 3 colours" */
    String size() {
        java.util.Set<Color> c = new java.util.HashSet<Color>();
        for (Part p : parts) {
            c.add(p.colour);
        }
        return shapes + (shapes == 1 ? " shape, " : " shapes, ") + c.size() + (c.size() == 1 ? " colour" : " colours");
    }

    /** The lines it is saved as */
    List<String> lines(String id) {
        List<String> l = new ArrayList<String>();
        l.add("svg " + id + " name = " + name);
        for (String s : text) {
            l.add("svg " + id + " " + s);
        }
        return l;
    }

    /** From a brush's lines, each without "svg" and the node. The ones that can't be used go in bad. Null: none can */
    static AlcDrawing read(List<String> lines, List<String> bad) {
        String name = "";
        List<Shape> l = new ArrayList<Shape>();
        int points = 0;
        for (String s : lines) {
            if (s.matches("name\\s*=.*")) {
                name = s.substring(s.indexOf('=') + 1).trim();
                continue;
            }
            String[] w = s.split("\\s+", 3);
            Shape q = null;
            try {
                if (w.length == 3 && (w[0].equals("layer") || w[0].matches("#[0-9a-fA-F]{6}")) && w[1].matches("[0-9]{1,3}") && l.size() < AlcSvg.MAX_SHAPES) {
                    q = new Shape(AlcSvg.parsePath(w[2]), w[0].equals("layer") ? null : new Color(Integer.parseInt(w[0].substring(1), 16)),
                            Math.max(1, Math.min(255, Integer.parseInt(w[1]))));
                }
            } catch (RuntimeException ex) {
                q = null;
            }
            if (q == null || !q.sound() || points + q.count > READ_POINTS) {
                bad.add(s);
                continue;
            }
            points += q.count;
            l.add(q);
        }
        return make(l, name, "");
    }

    private static final class Shape {

        GeneralPath path;
        Color colour;
        int alpha, count;

        Shape(GeneralPath path, Color colour, int alpha) {
            this.path = path;
            this.colour = colour;
            this.alpha = alpha;
            float[] c = new float[6];
            for (PathIterator it = path.getPathIterator(null); !it.isDone(); it.next()) {
                count++;
            }
        }

        /** something to draw, in numbers that make sense */
        boolean sound() {
            float[] c = new float[6];
            for (PathIterator it = path.getPathIterator(null); !it.isDone(); it.next()) {
                for (int i = 0, n = numbers(it.currentSegment(c)); i < n; i++) {
                    if (!(Math.abs(c[i]) < 1e7f)) {
                        return false;
                    }
                }
            }
            return count > 1;
        }
    }

    private static int numbers(int segment) {
        return segment == PathIterator.SEG_CLOSE ? 0 : segment == PathIterator.SEG_CUBICTO ? 6 : segment == PathIterator.SEG_QUADTO ? 4 : 2;
    }

    private static AlcDrawing make(List<Shape> l, String name, String note) {
        Rectangle2D box = null;
        for (Shape s : l) {
            Rectangle2D r = s.path.getBounds2D();
            box = box == null ? r : box.createUnion(r);
        }
        double size = box == null ? 0 : Math.max(box.getWidth(), box.getHeight());
        if (!(size > 1e-6)) {
            return null;
        }
        AffineTransform t = null;
        if (Math.abs(size - 1000) > 1 || Math.abs(box.getCenterX()) > 1 || Math.abs(box.getCenterY()) > 1) {   // one that was saved fits already
            t = AffineTransform.getScaleInstance(1000 / size, 1000 / size);
            t.translate(-box.getCenterX(), -box.getCenterY());
        }
        List<Part> parts = new ArrayList<Part>();
        List<List<String>> lines = new ArrayList<List<String>>();
        int exact = EXACT_IN_ALL, shapes = 0, joined = 0;
        Part last = null;   // the part the shape before went in, whether its own or one it was joined to
        Shape before = null;
        for (Shape s : l) {
            GeneralPath p = s.path;
            if (t != null) {
                p = new GeneralPath(p);
                p.transform(t);
            }
            boolean area = p.getWindingRule() == GeneralPath.WIND_EVEN_ODD && s.count <= EXACT && s.count <= exact;
            if (area) {
                exact -= s.count;
            }
            String d = text(area ? new GeneralPath(new Area(p)) : p, !area && p.getWindingRule() == GeneralPath.WIND_EVEN_ODD);
            if (d.length() == 0) {
                continue;
            }
            shapes++;
            if (last == null || !(before.alpha == s.alpha && (s.colour == null ? before.colour == null : s.colour.equals(before.colour)))) {
                if (parts.size() < MAX_PARTS) {
                    last = parts.size() > 0 && parts.get(parts.size() - 1).looks(s.colour, s.alpha) ? parts.get(parts.size() - 1) : null;
                    if (last == null) {
                        parts.add(last = new Part(s.colour, s.alpha));
                        lines.add(new ArrayList<String>());
                    }
                } else {
                    joined++;
                    last = nearest(parts, s);
                }
            }
            before = s;
            GeneralPath q = AlcSvg.parsePath(d);
            q.transform(AffineTransform.getScaleInstance(0.001, 0.001));
            last.path.append(q, false);
            for (PathIterator it = q.getPathIterator(null); !it.isDone(); it.next()) {
                last.points++;
            }
            lines.get(parts.indexOf(last)).add((last.colour == null ? "layer" : AlcGraph.hex(last.colour)) + " " + last.alpha + " " + d);
        }
        if (parts.isEmpty()) {
            return null;
        }
        List<String> text = new ArrayList<String>();
        for (List<String> q : lines) {
            text.addAll(q);
        }
        if (joined > 0) {
            note += (note.length() > 0 ? " " : "") + (joined == 1 ? "Part " + (MAX_PARTS + 1) + " was" : "Parts " + (MAX_PARTS + 1) + " to " + (MAX_PARTS + joined) + " were")
                    + " joined to the nearest colour.";
        }
        return new AlcDrawing(name, parts, shapes, note, text);
    }

    private static Part nearest(List<Part> parts, Shape s) {
        Part best = parts.get(0);
        long d = Long.MAX_VALUE;
        for (Part p : parts) {
            long a = p.alpha - s.alpha, e = a * a;
            if (p.colour == null || s.colour == null) {
                e += p.colour == s.colour ? 0 : 1000000;
            } else {
                long r = p.colour.getRed() - s.colour.getRed(), g = p.colour.getGreen() - s.colour.getGreen(), b = p.colour.getBlue() - s.colour.getBlue();
                e += r * r + g * g + b * b;
            }
            if (e <= d) {
                d = e;
                best = p;
            }
        }
        return best;
    }

    // ---------------------------------------------------------------- outlines

    /** One closed line of a shape */
    private static final class Ring {

        final List<float[]> to = new ArrayList<float[]>();
        final List<Integer> how = new ArrayList<Integer>();
        boolean closed;
        /** its corners, curves cut into short lines */
        double[] xs, ys;
        double area, left = Double.MAX_VALUE, top = left, right = -left, bottom = -left;

        void flat() {
            GeneralPath p = new GeneralPath();
            for (int i = 0; i < to.size(); i++) {
                float[] c = to.get(i);
                switch (how.get(i)) {
                    case PathIterator.SEG_MOVETO:
                        p.moveTo(c[0], c[1]);
                        break;
                    case PathIterator.SEG_LINETO:
                        p.lineTo(c[0], c[1]);
                        break;
                    case PathIterator.SEG_QUADTO:
                        p.quadTo(c[0], c[1], c[2], c[3]);
                        break;
                    default:
                        p.curveTo(c[0], c[1], c[2], c[3], c[4], c[5]);
                }
            }
            List<double[]> l = new ArrayList<double[]>();
            for (PathIterator it = new FlatteningPathIterator(p.getPathIterator(null), 0.5, 4); !it.isDone(); it.next()) {
                double[] c = new double[6];
                it.currentSegment(c);
                l.add(c);
            }
            int n = l.size();
            xs = new double[n];
            ys = new double[n];
            for (int i = 0; i < n; i++) {
                xs[i] = l.get(i)[0];
                ys[i] = l.get(i)[1];
                left = Math.min(left, xs[i]);
                right = Math.max(right, xs[i]);
                top = Math.min(top, ys[i]);
                bottom = Math.max(bottom, ys[i]);
            }
            for (int i = 0, j = n - 1; i < n; j = i++) {
                area += xs[j] * ys[i] - xs[i] * ys[j];
            }
        }

        boolean holds(double x, double y) {
            if (x < left || x > right || y < top || y > bottom) {
                return false;
            }
            boolean in = false;
            for (int i = 0, j = xs.length - 1; i < xs.length; j = i++) {
                in ^= ys[i] > y != ys[j] > y && x < (xs[j] - xs[i]) * (y - ys[i]) / (ys[j] - ys[i]) + xs[i];
            }
            return in;
        }

        /** the same line, drawn the other way round */
        void turn() {
            List<float[]> t = new ArrayList<float[]>();
            List<Integer> h = new ArrayList<Integer>();
            float[] end = to.get(to.size() - 1);
            int k = numbers(how.get(how.size() - 1));
            t.add(new float[]{end[k - 2], end[k - 1]});
            h.add(PathIterator.SEG_MOVETO);
            for (int i = to.size() - 1; i > 0; i--) {
                float[] c = to.get(i), was = to.get(i - 1);
                int n = numbers(how.get(i)), m = numbers(how.get(i - 1));
                float[] q = new float[n];
                for (int j = n - 4; j >= 0; j -= 2) {   // the points between, last first
                    q[n - 4 - j] = c[j];
                    q[n - 3 - j] = c[j + 1];
                }
                q[n - 2] = was[m - 2];
                q[n - 1] = was[m - 1];
                t.add(q);
                h.add(how.get(i));
            }
            to.clear();
            to.addAll(t);
            how.clear();
            how.addAll(h);
        }
    }

    /**
     * A shape as path data in tenths, "" if there is nothing of it. Its outside runs one way round
     * and its holes the other, so shapes that overlap never cancel out. nest: an even-odd shape: each
     * line is an edge or a hole by how many others it lies inside.
     */
    private static String text(GeneralPath p, boolean nest) {
        List<Ring> l = new ArrayList<Ring>();
        Ring r = null;
        for (PathIterator it = p.getPathIterator(null); !it.isDone(); it.next()) {
            float[] c = new float[6];
            int k = it.currentSegment(c);
            if (k == PathIterator.SEG_CLOSE) {
                if (r != null) {
                    r.closed = true;
                }
                continue;
            }
            if (k == PathIterator.SEG_MOVETO || r == null || r.closed) {
                Ring n = new Ring();
                if (k != PathIterator.SEG_MOVETO && r != null) {   // drawing on after a close starts where that line did
                    n.to.add(r.to.get(0));
                    n.how.add(PathIterator.SEG_MOVETO);
                }
                l.add(r = n);
            }
            r.to.add(c);
            r.how.add(k);
        }
        double all = 0;
        for (Ring q : l) {
            q.flat();
            all += q.area;
        }
        StringBuilder b = new StringBuilder();
        for (Ring q : l) {
            if (q.to.size() < 2) {
                continue;
            }
            boolean back = all < 0;
            if (nest) {
                int deep = 0;
                for (Ring o : l) {
                    deep += o != q && o.holds(q.xs[0], q.ys[0]) ? 1 : 0;
                }
                back = q.area < 0 == (deep % 2 == 0);
            }
            if (back) {
                q.turn();
            }
            for (int i = 0; i < q.to.size(); i++) {
                int k = q.how.get(i), n = numbers(k);
                b.append(k == PathIterator.SEG_MOVETO ? 'M' : k == PathIterator.SEG_LINETO ? 'L' : k == PathIterator.SEG_QUADTO ? 'Q' : 'C');
                for (int j = 0; j < n; j++) {
                    int v = Math.round(q.to.get(i)[j] * 10);
                    if (j > 0 && v >= 0) {
                        b.append(' ');
                    }
                    if (v < 0) {
                        b.append('-');
                        v = -v;
                    }
                    b.append(v / 10);
                    if (v % 10 != 0) {
                        b.append('.').append(v % 10);
                    }
                }
            }
            b.append('Z');
        }
        return b.toString();
    }
}
