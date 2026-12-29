/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.geom.GeneralPath;
import java.awt.geom.PathIterator;
import java.nio.FloatBuffer;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Kinseam's new engine: a shape kept as what it is made of, not as an outline.
 *
 * A line is its points with the half width at each; marks (dots, sparks, stamps) are where each one sits and how it
 * is turned and sized. The graphics card works the shape out from that (AlcGpuInk), so no outline is built, taken
 * apart and sent for every stroke on every frame. Whatever else needs the outline (saving, SVG and PDF, Undo, Freeze,
 * Motion, Affects, drawing on the processor) asks the shape for its path as always: it is built then, by the same
 * code as without the engine.
 *
 * An ink never changes once it is on a shape: a stroke that moves gets a new one.
 */
public final class AlcInk {

    /** a line's points; the lines of one layer share them */
    public static final class Line {

        final float[] x, y, half;
        final int n;
        /** where they went in the frame being planned (Swing thread) */
        long frame;
        int at;
        private boolean measured;

        /** The arrays are kept, not copied */
        public Line(float[] x, float[] y, float[] half, int n) {
            this.x = x;
            this.y = y;
            this.half = half;
            this.n = n;
        }

        boolean isIn(long now, boolean measure) {
            return frame == now && (measured || !measure);
        }

        /** Its points: x, y, half width, and (measure) how far along the line, 0..1, for the Travel pulse */
        void put(FloatBuffer b, long now, boolean measure) {
            frame = now;
            at = b.position() / 4;
            measured = measure;
            double len = 0, so = 0;
            for (int i = 1; measure && i < n; i++) {
                len += Math.hypot(x[i] - x[i - 1], y[i] - y[i - 1]);
            }
            for (int i = 0; i < n; i++) {
                if (len > 0 && i > 0) {
                    so += Math.hypot(x[i] - x[i - 1], y[i] - y[i - 1]);
                }
                b.put(x[i]).put(y[i]).put(Math.max(0, half[i])).put(len > 0 ? (float) (so / len) : 0);
            }
        }
    }

    /** one mark's triangles: u, v, w for each corner. A corner is at p + a * (u + k * w) + b * v */
    static final class Mesh {

        final float[] uvw;
        final int corners;
        long frame;
        int at;

        Mesh(float[] uvw) {
            this.uvw = uvw;
            this.corners = uvw.length / 3;
        }
    }

    /** floats per mark: x, y, a.x, a.y, b.x, b.y, k, spare */
    static final int MARK = 8;

    /** outlines built because something asked for one (for the frame report and the tests) */
    static final AtomicLong OUTLINES = new AtomicLong();

    final Line line;
    /** a line: how far to the side of its points it runs */
    final float side;
    final float[] marks;
    final int count;
    final Mesh mesh;
    /** the unit shape the marks are made of (null: dots or sparks) */
    private final GeneralPath unit;
    private volatile GeneralPath made;

    private AlcInk(Line line, float side, float[] marks, int count, Mesh mesh, GeneralPath unit) {
        this.line = line;
        this.side = side;
        this.marks = marks;
        this.count = count;
        this.mesh = mesh;
        this.unit = unit;
    }

    /** A filled band along the line, moved sideways (as AlcLab.lines does); one point is a dot */
    public static AlcInk line(Line l, float side) {
        if (l.n == 1) {
            Marks m = dots(1);
            m.dot(l.x[0], l.y[0], l.half[0]);
            return m.ink();
        }
        return new AlcInk(l, side, null, 0, null, null);
    }

    //////////////////////////////////////////////////////////////
    // MARKS
    //////////////////////////////////////////////////////////////
    private static final int DOTS = 0, SPARKS = 1, UNITS = 2;

    /** Collects the marks of one shape */
    public static final class Marks {

        private final int kind;
        private final GeneralPath unit;
        private final Mesh mesh;
        private float[] m;
        private int n;
        private float biggest;

        private Marks(int kind, GeneralPath unit, Mesh mesh, int room) {
            this.kind = kind;
            this.unit = unit;
            this.mesh = mesh;
            m = new float[Math.max(1, room) * MARK];
        }

        private void add(float x, float y, float ax, float ay, float bx, float by, float k) {
            int o = n * MARK;
            if (o + MARK > m.length) {
                m = java.util.Arrays.copyOf(m, m.length * 2);
            }
            m[o] = x;
            m[o + 1] = y;
            m[o + 2] = ax;
            m[o + 3] = ay;
            m[o + 4] = bx;
            m[o + 5] = by;
            m[o + 6] = k;
            n++;
        }

        /** AlcLab.dot */
        public void dot(float x, float y, float r) {
            r = Math.max(0.25f, r);
            biggest = Math.max(biggest, r);
            add(x, y, r, 0, 0, r, 0);
        }

        /** AlcLab.mark with no rough edge: the unit shape size x stretch long along the angle (radians), size wide */
        public void place(float x, float y, float size, float stretch, float angle) {
            float c = (float) Math.cos(angle), s = (float) Math.sin(angle);
            add(x, y, c * size * stretch, s * size * stretch, -s * size, c * size, 0);
        }

        /** AlcEmit.mark: one particle, as a dot, a spark along (vx, vy) or a stamp turned angle degrees */
        public void particle(float x, float y, float s, float angle, float vx, float vy, float stretch) {
            if (s <= 0.05f) {
                return;
            }
            if (kind == DOTS) {
                dot(x, y, s / 2);
            } else if (kind == UNITS) {
                place(x, y, s, 1, (float) Math.toRadians(angle));
            } else {
                float v = (float) Math.sqrt(vx * vx + vy * vy);
                float ux = v > 1e-3f ? vx / v : (float) Math.cos(Math.toRadians(angle)), uy = v > 1e-3f ? vy / v : (float) Math.sin(Math.toRadians(angle));
                float len = Math.max(s, (s + v * 0.04f) * Math.max(0.2f, stretch)), hw = s * 0.25f;
                add(x, y, ux * s * 0.5f, uy * s * 0.5f, -uy * hw, ux * hw, -2 * len / s);
            }
        }

        public AlcInk ink() {
            return new AlcInk(null, 0, m, n, kind == DOTS ? circle(biggest) : mesh, unit);
        }
    }

    public static Marks dots(int room) {
        return new Marks(DOTS, null, null, room);
    }

    /** Particles as Emit draws them ("sparks", "stamps" with their unit shape, the rest dots); null: only an outline will do */
    public static Marks particles(String particle, GeneralPath unit, int room) {
        return "sparks".equals(particle) ? new Marks(SPARKS, null, SPARK, room)
                : "stamps".equals(particle) && unit != null ? units(unit, room) : dots(room);
    }

    /** Round marks that can be stretched (AlcLab.circleUnit) */
    public static Marks rounds(int room) {
        return units(AlcLab.circleUnit(), room);
    }

    /** Marks of a unit shape (about 1 across, centred on 0, 0); null: only an outline will do for this shape */
    public static Marks units(GeneralPath unit, int room) {
        Mesh m = meshOf(unit);
        return m.corners == 0 ? null : new Marks(UNITS, unit, m, room);
    }

    /** the thin diamond of AlcEmit.mark: its point, one side, its tail; its point, its tail, the other side */
    private static final Mesh SPARK = new Mesh(new float[]{1, 0, 0, 0, 1, 0.3f, 0, 0, 1, 1, 0, 0, 0, 0, 1, 0, -1, 0.3f});
    private static final Mesh[] CIRCLES = new Mesh[7];
    private static final int[] SIDES = {8, 12, 16, 24, 32, 48, 72};

    /** a circle with enough sides to look round at this radius (within a tenth of a pixel, drawn twice as big) */
    private static synchronized Mesh circle(float r) {
        double need = Math.PI / Math.acos(Math.max(0, 1 - 0.1 / Math.max(0.2, r * 2)));
        int i = 0;
        while (i < SIDES.length - 1 && SIDES[i] < need) {
            i++;
        }
        if (CIRCLES[i] == null) {
            int n = SIDES[i];
            float[] p = new float[n * 2];
            for (int k = 0; k < n; k++) {
                p[k * 2] = (float) Math.cos(2 * Math.PI * k / n);
                p[k * 2 + 1] = (float) Math.sin(2 * Math.PI * k / n);
            }
            CIRCLES[i] = fan(p, n, p[0], p[1], 1);
        }
        return CIRCLES[i];
    }

    private static final Map<GeneralPath, Mesh> MESHES = new WeakHashMap<GeneralPath, Mesh>();
    private static final Mesh NONE = new Mesh(new float[0]);

    /** a unit shape as triangles round its middle; NONE if it has holes, several parts, or can't be seen whole from there */
    private static Mesh meshOf(GeneralPath unit) {
        synchronized (MESHES) {
            Mesh m = MESHES.get(unit);
            if (m == null) {
                m = triangles(unit);
                MESHES.put(unit, m);
            }
            return m;
        }
    }

    private static Mesh triangles(GeneralPath unit) {
        float[] p = new float[64], c = new float[6];
        int n = 0, parts = 0;
        for (PathIterator it = unit.getPathIterator(null, 0.002); !it.isDone(); it.next()) {
            int type = it.currentSegment(c);
            if (type == PathIterator.SEG_CLOSE) {
                continue;
            }
            if (type == PathIterator.SEG_MOVETO && ++parts > 1) {
                return NONE;
            }
            if (n * 2 + 2 > p.length) {
                p = java.util.Arrays.copyOf(p, p.length * 2);
            }
            p[n * 2] = c[0];
            p[n * 2 + 1] = c[1];
            n++;
        }
        while (n > 1 && Math.abs(p[0] - p[n * 2 - 2]) < 1e-5f && Math.abs(p[1] - p[n * 2 - 1]) < 1e-5f) {
            n--;
        }
        if (n < 3) {
            return NONE;
        }
        float sum = 0;
        for (int i = 0; i < n; i++) {
            sum += turn(p, i, (i + 1) % n);
        }
        for (int i = 0; i < n; i++) {
            if (turn(p, i, (i + 1) % n) * Math.signum(sum) < -1e-6f) {
                return NONE;
            }
        }
        return fan(p, n, 0, 0, 0);
    }

    private static float turn(float[] p, int i, int j) {
        return p[i * 2] * p[j * 2 + 1] - p[i * 2 + 1] * p[j * 2];
    }

    private static Mesh fan(float[] p, int n, float cx, float cy, int from) {
        int t = from == 0 ? n : n - 2;
        float[] o = new float[t * 9];
        for (int i = 0; i < t; i++) {
            int a = (from + i) % n, b = (from + i + 1) % n, k = i * 9;
            o[k] = cx;
            o[k + 1] = cy;
            o[k + 3] = p[a * 2];
            o[k + 4] = p[a * 2 + 1];
            o[k + 6] = p[b * 2];
            o[k + 7] = p[b * 2 + 1];
        }
        return new Mesh(o);
    }

    /** This ink moved, turned or flipped by t, which scales by scale all round (a clip's or a living drawing's stand-in) */
    public AlcInk moved(java.awt.geom.AffineTransform t, float scale) {
        if (t.isIdentity()) {
            return this;
        }
        boolean flips = t.getDeterminant() < 0;
        if (line != null) {
            float[] x = new float[line.n], y = new float[line.n], h = new float[line.n], q = new float[2];
            for (int i = 0; i < line.n; i++) {
                q[0] = line.x[i];
                q[1] = line.y[i];
                t.transform(q, 0, q, 0, 1);
                x[i] = q[0];
                y[i] = q[1];
                h[i] = line.half[i] * scale;
            }
            return new AlcInk(new Line(x, y, h, line.n), (flips ? -side : side) * scale, null, 0, null, null);
        }
        float[] m = new float[Math.max(1, count) * MARK];
        boolean dots = unit == null && mesh != SPARK;
        float biggest = 0;
        for (int o = 0; o < count * MARK; o += MARK) {
            t.transform(marks, o, m, o, 1);
            if (dots) {
                m[o + 2] = m[o + 5] = marks[o + 2] * scale;   // (a dot stays as it is, however it is turned)
                biggest = Math.max(biggest, m[o + 2]);
            } else {
                turned(t, marks, o + 2, m);
                turned(t, marks, o + 4, m);
            }
            m[o + 6] = marks[o + 6];
        }
        return new AlcInk(null, 0, m, count, dots ? circle(biggest) : mesh, unit);
    }

    private static void turned(java.awt.geom.AffineTransform t, float[] from, int o, float[] to) {
        float x = from[o], y = from[o + 1];
        to[o] = (float) (t.getScaleX() * x + t.getShearX() * y);
        to[o + 1] = (float) (t.getShearY() * x + t.getScaleY() * y);
    }

    //////////////////////////////////////////////////////////////
    // THE OUTLINE, WHEN SOMETHING ASKS FOR IT
    //////////////////////////////////////////////////////////////
    /** The same outline the shape has without the engine (built once) */
    public GeneralPath outline() {
        GeneralPath g = made;
        if (g != null) {
            return g;
        }
        synchronized (this) {
            if (made == null) {
                OUTLINES.incrementAndGet();
                made = build();
            }
            return made;
        }
    }

    private GeneralPath build() {
        if (line != null) {
            GeneralPath g = new GeneralPath(GeneralPath.WIND_NON_ZERO, line.n * 2 + 2);
            if (side == 0) {
                AlcLab.ribbon(g, line.x, line.y, line.n, line.half);
            } else {
                float[][] o = AlcLab.offset(line.x, line.y, line.n, side);
                AlcLab.ribbon(g, o[0], o[1], line.n, line.half);
            }
            return g;
        }
        GeneralPath g = new GeneralPath(GeneralPath.WIND_NON_ZERO);
        for (int i = 0; i < count; i++) {
            int o = i * MARK;
            float x = marks[o], y = marks[o + 1], ax = marks[o + 2], ay = marks[o + 3], bx = marks[o + 4], by = marks[o + 5], k = marks[o + 6];
            if (unit != null) {
                g.append(unit.getPathIterator(new java.awt.geom.AffineTransform(ax, ay, bx, by, x, y)), false);
            } else if (k == 0) {
                AlcLab.dot(g, x, y, ax);
            } else {
                g.moveTo(x + ax, y + ay);
                g.lineTo(x + ax * k * 0.3f + bx, y + ay * k * 0.3f + by);
                g.lineTo(x + ax * k, y + ay * k);
                g.lineTo(x + ax * k * 0.3f - bx, y + ay * k * 0.3f - by);
                g.closePath();
            }
        }
        return g;
    }

    /** about how many pieces its outline has (nothing is built) */
    int segments() {
        return line != null ? line.n * 2 + 1 : count * (unit != null || mesh != SPARK ? 17 : 5);
    }

    /** about where it is (nothing is built) */
    java.awt.geom.Rectangle2D bounds() {
        float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
        for (int i = 0, n = line != null ? line.n : count; i < n; i++) {
            int o = i * MARK;
            float x = line != null ? line.x[i] : marks[o], y = line != null ? line.y[i] : marks[o + 1];
            float r = line != null ? line.half[i] + Math.abs(side)
                    : (Math.abs(marks[o + 2]) + Math.abs(marks[o + 3])) * Math.max(1, Math.abs(marks[o + 6])) + Math.abs(marks[o + 4]) + Math.abs(marks[o + 5]);
            x0 = Math.min(x0, x - r);
            y0 = Math.min(y0, y - r);
            x1 = Math.max(x1, x + r);
            y1 = Math.max(y1, y + r);
        }
        return x1 < x0 ? new java.awt.geom.Rectangle2D.Float() : new java.awt.geom.Rectangle2D.Float(x0, y0, x1 - x0, y1 - y0);
    }

    //////////////////////////////////////////////////////////////
    // FOR THE GRAPHICS CARD
    //////////////////////////////////////////////////////////////
    /** corners the card draws for it */
    int corners() {
        return line != null ? (line.n - 1) * 6 : count * mesh.corners;
    }

    /** floats its points or marks and its triangles take, unless they are in this frame already */
    int room(long frame, boolean measure) {
        return line != null ? (line.isIn(frame, measure) ? 0 : line.n * 4) : count * MARK + (mesh.frame == frame ? 0 : mesh.corners * 4);
    }

    /** Put its points or marks in the frame's data (once a frame); where they start, in fours */
    int put(FloatBuffer b, long frame, boolean measure) {
        if (line != null) {
            if (!line.isIn(frame, measure)) {
                line.put(b, frame, measure);
            }
            return line.at;
        }
        if (mesh.frame != frame) {
            mesh.frame = frame;
            mesh.at = b.position() / 4;
            for (int i = 0; i < mesh.corners; i++) {
                b.put(mesh.uvw, i * 3, 3).put(0);
            }
        }
        int at = b.position() / 4;
        b.put(marks, 0, count * MARK);
        return at;
    }

    /** The new engine is on and the graphics card can run it: brushes hand over inks instead of outlines */
    public static boolean wanted() {
        return AlcGpuInk.on();
    }
}
