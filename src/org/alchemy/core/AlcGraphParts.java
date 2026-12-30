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
import java.awt.geom.GeneralPath;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Kinseam: what flows along the wires of a node brush. A result, once made, is never changed: the next node may keep it */
public final class AlcGraphParts {

    private AlcGraphParts() {
    }

    /** What was drawn, and the settings of the moment it was */
    public static final class Ink {

        public int n;
        /** each point's place, pressure, speed, tilt (0..1) and time (ms after born) */
        public float[] xs, ys, ps, sp, tilt, ts;
        /** the pen's own pressure (0..1, not squared), how suddenly it was pressed (-1: the tablet didn't say) and which way
         *  it leaned, radians clockwise from straight up (NaN: no way). Null: nobody knows */
        public float[] raw, hit, lean;
        /** counts what the pen felt while it stayed in one place; how long it has been down, ms after born */
        public long felt;
        public float held;
        public long seed, born;
        /** Primary and Secondary, and the palette strip */
        public Color c1 = Color.BLACK, c2 = Color.WHITE;
        public List<Color> strip = new ArrayList<Color>();
        /** the toolbar's Steps, and Size (1 = 100%) */
        public int steps = 8;
        public float scale = 1;
        /** the canvas's middle, for copies */
        public float cx, cy;
        /** after the pen lifts: where a Flow has taken what is drawn (null: nowhere), and a count of its moves */
        public Mover mover;
        public long moved;
        /** is the pen still drawing it? */
        public boolean down;
        /** the other strokes on the canvas, for branches that seek them (null: none) */
        public Others others;
        /** the land its Topography nodes share with the other strokes, and whether this stroke is on the canvas (null: it is alone) */
        public AlcGraphLand.Ground ground;
        public AlcGraphLand.Here here;
        /** the strokes it counts itself among, for Strokes back (null: it is alone) */
        public AlcGraphTrail.Row row;
        /** where strokes with a Cutter find each other (null: it is alone) */
        public AlcGraphSpin.Table cuts;
        /** the toolbar's line weight when it was drawn, and whether it fills shapes */
        public float weight = 1;
        public boolean filled;
        /** source name > its value (or hit count) as each point was drawn */
        public final Map<String, float[]> drawn = new HashMap<String, float[]>();
        /** a pen that fills: the area it closed when it lifted, or tapped in (null: none) */
        public java.awt.geom.Area region;
        public boolean tapped;
    }

    /** A Flow: where it has taken a place that came from point i of the ink */
    public interface Mover {

        void move(int i, float x, float y, float[] to);
    }

    /** The points of the other strokes: {xs, ys} */
    public interface Others {

        float[][] points();
    }

    /** The music, as the brush hears it */
    public interface Music {

        /** a source now, 0..1 */
        float now(String source);

        /** how many of a hit random's hits there have been */
        long hits(String source);

        /** the waveform, -1..1, a new array each frame (null: silence) */
        float[] wave();

        /** the spectrum, 0..1, low notes first (null: silence) */
        float[] bands();

        /** how loud the tones between two pitches are, 0..1, in hertz */
        default float range(float low, float high) {
            float[] b = bands();
            if (b == null || b.length == 0) {
                return 0;
            }
            int from = place(low, b.length), to = Math.max(from, place(high, b.length));
            float sum = 0;
            for (int i = from; i <= to; i++) {
                sum += b[i];
            }
            return sum / (to - from + 1);
        }

        /** which of so many bands, from 20 to 20,000 Hz, a pitch is in */
        static int place(float hz, int of) {
            return Math.max(0, Math.min(of - 1, (int) (Math.log(Math.max(20, hz) / 20) / Math.log(1000) * of)));
        }

        /** how loud it is and how much bass there is, as they come, 0..1; and how high the note is, 0..1 (how bright the sound, with no clear note) */
        float level();

        float bass();

        float note();

        /** beats a minute (0: not known) */
        float tempo();
    }

    /** One place on what is drawn: a point of a path, a mark, or a stroke's middle */
    static final class At {

        float x, y, angle, u;
        /** which point of the ink it came from */
        int ink;
        /** its place in the row of marks: 0, 1, 2... */
        int k;
        /** its own number, the same every time it is worked out */
        long id;
        /** a mark's own shade, 0..1 (NaN: it has none) */
        float shade = Float.NaN;
        /** its number in what it is part of: the point of a line, the mark of a row, the cell of a pattern (a whole line: 0) */
        int m;
        /** which of so many lines side by side it is (of 0: it isn't one) */
        int line, of;
        /** which of so many colours it was made for already (-1: none) */
        int slot = -1, slots;
    }

    static final class Path {

        final int n;
        final float[] xs, ys;
        /** how far along each point is, 0..1 */
        final float[] u;
        /** thins what is drawn, 0..1 (null: nowhere) */
        final float[] thin;
        final int[] ink;
        final long id;

        Path(int n, float[] xs, float[] ys, float[] thin, int[] ink, long id) {
            this.n = n;
            this.xs = xs;
            this.ys = ys;
            this.thin = thin;
            this.ink = ink;
            this.id = id;
            u = AlcLab.arc(xs, ys, n);
            len = n < 1 ? 0 : u[n - 1];
            for (int i = 0; i < n; i++) {
                u[i] = len > 0 ? u[i] / len : n < 2 ? 0.5f : i / (n - 1f);
            }
        }

        final float len;
        /** converted brushes: how much it tapers (0..100) and whether it is a comet, worked out where it is drawn, as the sliders do */
        float taper;
        boolean comet;
        /** the outline of a tapped area: the area itself, which may have holes */
        java.awt.geom.Area area;
        /** which points of the line it was made from it kept, and how many that had (null: all) */
        int[] kept;
        int whole;
        /** ...and the line before this node, with how far this one pushed it: the next one adds its own to that */
        Path base;
        float[] off;

        /** keep a converted brush's taper and comet */
        Path as(Path a) {
            taper = a.taper;
            comet = a.comet;
            if (n == a.n) {
                kept = a.kept;
                whole = a.whole;
            }
            return this;
        }

        /** how much of its width is drawn at a point */
        float thin(int i) {
            float f = thin == null ? 1 : thin[i];
            f = taper > 0 ? f * AlcLab.taper(u[i], taper) : f;
            return comet ? f * AlcCopies.comet(u[i]) : f;
        }

        /** the same line for nodes that only know thin */
        Path plain() {
            if (!(taper > 0) && !comet) {
                return this;
            }
            float[] t = new float[n];
            for (int i = 0; i < n; i++) {
                t[i] = thin(i);
            }
            return new Path(n, xs, ys, t, ink, id);
        }

        void at(int i, At p) {
            p.x = xs[i];
            p.y = ys[i];
            p.u = u[i];
            p.ink = ink[i];
            p.k = p.m = i;
            p.id = mix(id, i);
        }

        /** the whole line, as one place */
        void middle(At p) {
            at(n / 2, p);
            p.u = 0.5f;
            p.id = id;
            p.m = 0;
        }
    }

    static final class Points {

        final int n;
        final float[] xs, ys, angle, u, thin;
        final int[] ink;
        final long[] id;
        /** placed one after another along lines, each line from its start */
        boolean rows;
        /** converted brushes: the line's taper (Path.taper) */
        float taper;
        /** how strong a mark on each is, 0..1 (null: as strong as any) */
        float[] alpha;
        /** what marks on them are cut off at (null: nothing) */
        AlcAreaFill.Region clip;

        /** add a mark to a shape, as much of it as is inside; the points added */
        int cut(GeneralPath one, GeneralPath out, int points) {
            int in = clip.classify(one.getBounds2D());
            if (in == 1) {
                out.append(one, false);
            } else if (in == -1) {
                clip.clipInto(out, one);
            }
            return in == 0 ? 0 : points;
        }

        float thin(int i) {
            float f = thin == null ? 1 : thin[i];
            return taper > 0 ? f * AlcLab.taper(u[i], taper) : f;
        }

        Points(int n, float[] xs, float[] ys, float[] angle, float[] u, float[] thin, int[] ink, long[] id) {
            this.n = n;
            this.xs = xs;
            this.ys = ys;
            this.angle = angle;
            this.u = u;
            this.thin = thin;
            this.ink = ink;
            this.id = id;
        }

        void at(int i, At p) {
            p.x = xs[i];
            p.y = ys[i];
            p.angle = angle[i];
            p.u = u[i];
            p.ink = ink[i];
            p.k = p.m = i;
            p.id = id[i];
        }
    }

    interface Signal {

        float at(At p);
    }

    interface Colour {

        Color at(At p);
    }

    /** Finished shapes, made as their layer asks for them */
    abstract static class Marks {

        abstract int count();

        /** the place that decides mark i's colour */
        abstract void at(int i, At into);

        /** add mark i to a shape; the points added */
        abstract int draw(int i, GeneralPath out);

        /** the same marks cut up along their length, for a colour that changes along them */
        Marks cut(int steps) {
            return this;
        }

        /** the line they are drawn with (NaN: they are filled) */
        float width() {
            return Float.NaN;
        }

        /** ...where each sheet has a line of its own */
        float width(int sheet) {
            return width();
        }

        /** how much their shades differ when the layer has one colour, 0..1, and how many shades there are */
        float vary() {
            return 0;
        }

        int shades() {
            return 1;
        }

        /** does each mark have its own strength (alpha, 0..1)? */
        boolean fades() {
            return false;
        }

        float alpha(int i) {
            return 1;
        }

        /** its place in the row, for colours that take turns */
        int row(int i) {
            return i;
        }

        /** marks on different sheets never share a shape, even in the same colour: a later sheet lies on top */
        int sheet(int i) {
            return 0;
        }

        /** the colour its layer gave mark i, on its way through */
        Color tint(int i, Color c) {
            return c;
        }

        /** ...and the colour it blends into */
        Color tintTo(int i, Color c) {
            return tint(i, c);
        }

        /** mark i blends into the next one's colour, from x, y to x, y (null: one colour all over). A fifth number: into that slot's colour */
        float[] blend(int i) {
            return null;
        }

        /** one more shape on top of them all (null: none now) */
        Extra extra() {
            return null;
        }

        /** marks in several colours of their own: how many parts each has (0: a mark is one shape, in its layer's colour) */
        int parts() {
            return 0;
        }

        AlcDrawing.Part part(int j) {
            return null;
        }

        /** which of the sets 0, 1 and 2 mark i is drawn with: a set is drawn whole, over the one before */
        int set(int i) {
            return 0;
        }

        /** how many sets there are, and how strong one is, 0..1 */
        int sets() {
            return 3;
        }

        float setAlpha(int set) {
            return 1;
        }

        /** add part j of mark i to a shape; the points added */
        int drawPart(int i, int j, GeneralPath out) {
            return 0;
        }
    }

    /** A shape in the layer's first colour, lightened: a sparkle, a glow, the heavier lines of a map */
    static final class Extra {

        final GeneralPath path = new GeneralPath(GeneralPath.WIND_NON_ZERO);
        /** how far towards white, and how solid, 0..1 */
        float white, alpha = 1;
        /** its line (NaN: filled) */
        float width = Float.NaN;
    }

    static void copy(At a, At to) {
        to.x = a.x;
        to.y = a.y;
        to.angle = a.angle;
        to.u = a.u;
        to.ink = a.ink;
        to.k = a.k;
        to.id = a.id;
        to.shade = a.shade;
        to.m = a.m;
        to.line = a.line;
        to.of = a.of;
        to.slot = a.slot;
        to.slots = a.slots;
    }

    static final Path[] NO_PATHS = new Path[0];
    static final Points NO_POINTS = new Points(0, new float[0], new float[0], new float[0], new float[0], new float[0], new int[0], new long[0]);

    /** A new number from two: a child's id from its parent's and its place */
    static long mix(long a, long b) {
        long h = (a ^ (b + 0x9E3779B97F4A7C15L + (a << 6) + (a >>> 2))) * 0xBF58476D1CE4E5B9L;
        return h ^ (h >>> 29);
    }

    /** 0..1, by chance, the same for the same numbers */
    static float chance(long seed, long id) {
        return 0.5f + 0.5f * (float) AlcLab.hash(seed, id);
    }
}
