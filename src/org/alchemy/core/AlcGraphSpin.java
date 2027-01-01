/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.BasicStroke;
import java.awt.geom.Area;
import java.awt.geom.GeneralPath;
import java.awt.geom.PathIterator;
import java.awt.geom.Rectangle2D;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Marks;
import org.alchemy.core.AlcGraphParts.Path;

/** Kinseam: the Spin Shapes brush as nodes: strokes that turn about a point, straight runs, and strokes that cut holes in the ones before them */
public final class AlcGraphSpin {

    private AlcGraphSpin() {
    }

    /** The path turns about the canvas's middle, or its own, each stroke at a speed of its own */
    static final class Turntable extends AlcGraphLife.Living {

        private float beat;
        private double turned;

        @Override
        boolean lives() {
            return on("slow", "fast");
        }

        @Override
        boolean step(float dt) {
            beat = kick ? 1 : beat * (float) Math.exp(-dt / 0.14);
            if (run.ink.down) {
                return false;   // (it waits for the pen to lift)
            }
            float slow = now("slow"), fast = Math.max(slow, now("fast")), hit = Math.max((1.5f * bass + 1.2f * beat) / 2.7f, beat);
            double by = slow + (fast - slow) * AlcGraphParts.chance(seed(1), 1);
            by *= set("ways").index(run.mid) == 0 && AlcGraphParts.chance(seed(2), 2) < 0.5 ? -1 : 1;
            by *= dt * (1 + share("react") * (5 * hit - 1));
            turned = (turned + by) % 360;
            return by != 0;
        }

        @Override
        void make() {
            Path[] in = pathsIn();
            if (turned == 0) {
                paths = in;
                return;
            }
            boolean own = set("about").index(run.mid) == 1;
            float px = run.ink.cx * now("across") / 50, py = run.ink.cy * now("down") / 50;
            float cos = (float) Math.cos(Math.toRadians(turned)), sin = (float) Math.sin(Math.toRadians(turned));
            Path[] out = new Path[in.length];
            int points = 0;
            for (int k = 0; k < in.length; k++) {
                Path a = in[k];
                if (own) {
                    float x0 = Float.MAX_VALUE, y0 = x0, x1 = -x0, y1 = -x0;
                    for (int i = 0; i < a.n; i++) {
                        x0 = Math.min(x0, a.xs[i]);
                        x1 = Math.max(x1, a.xs[i]);
                        y0 = Math.min(y0, a.ys[i]);
                        y1 = Math.max(y1, a.ys[i]);
                    }
                    px = (x0 + x1) / 2;
                    py = (y0 + y1) / 2;
                }
                float[] xs = new float[a.n], ys = new float[a.n];
                for (int i = 0; i < a.n; i++) {
                    float dx = a.xs[i] - px, dy = a.ys[i] - py;
                    xs[i] = px + dx * cos - dy * sin;
                    ys[i] = py + dx * sin + dy * cos;
                }
                out[k] = new Path(a.n, xs, ys, a.thin, a.ink, a.id).as(a);
                points += a.n;
            }
            cost = points / 32 + 1;
            paths = out;
        }
    }

    /** The hand's line as straight runs along, across and slantwise, or part of the way there */
    static final class Runs extends AlcGraphNodes.Bend {

        @Override
        Path bend(Path a) {
            float much = set("amount").at(mid) / 100, snap = Math.max(1, set("corner").at(mid));
            if (a.n < 3 || much <= 0) {
                return a;
            }
            List<float[]> to = octilinear(a, snap);
            int n = to.size();
            float[] len = new float[n];
            for (int i = 1; i < n; i++) {
                len[i] = len[i - 1] + (float) Math.hypot(to.get(i)[0] - to.get(i - 1)[0], to.get(i)[1] - to.get(i - 1)[1]);
            }
            float[][] at = new float[2][a.n];
            for (int i = 0, j = 0; i < a.n; i++) {   // the point the same share of the way along the straight runs
                float want = a.u[i] * len[n - 1];
                while (j < n - 2 && len[j + 1] < want) {
                    j++;
                }
                float[] b = to.get(j), c = to.get(Math.min(j + 1, n - 1));
                float seg = len[Math.min(j + 1, n - 1)] - len[j], t = seg <= 0 ? 0 : Math.max(0, Math.min(1, (want - len[j]) / seg));
                at[0][i] = a.xs[i] + (b[0] + (c[0] - b[0]) * t - a.xs[i]) * much;
                at[1][i] = a.ys[i] + (b[1] + (c[1] - b[1]) * t - a.ys[i]) * much;
            }
            return moved(a, at);
        }

        private static int way(double dx, double dy) {
            return Math.floorMod((int) Math.round(Math.atan2(dy, dx) / (Math.PI / 4)), 8);
        }

        /** A run turns when the hand strays more than snap to the side, or doubles back by more than a third of it */
        private static List<float[]> octilinear(Path a, float snap) {
            List<float[]> out = new ArrayList<float[]>();
            float ax = a.xs[0], ay = a.ys[0];
            out.add(new float[]{ax, ay});
            int dir = -1;
            double far = 0;   // the furthest the hand got along this run
            float least = Math.max(3, snap * 0.3f), back = Math.max(4, snap / 3);
            for (int i = 1; i < a.n; i++) {
                double vx = a.xs[i] - ax, vy = a.ys[i] - ay;
                if (dir < 0) {
                    if (Math.hypot(vx, vy) >= least) {
                        dir = way(vx, vy);
                    }
                    continue;
                }
                double cx = Math.cos(dir * Math.PI / 4), cy = Math.sin(dir * Math.PI / 4), along = vx * cx + vy * cy, side = Math.abs(vx * cy - vy * cx);
                far = Math.max(far, along);
                if (side > snap || along < far - back) {
                    if (far > 0.5) {   // it ends at the furthest point reached, then heads for the hand
                        ax += (float) (cx * far);
                        ay += (float) (cy * far);
                        out.add(new float[]{ax, ay});
                    }
                    double nx = a.xs[i] - ax, ny = a.ys[i] - ay;
                    dir = Math.hypot(nx, ny) < 0.5 ? (dir + 4) % 8 : way(nx, ny);
                    far = Math.max(0, nx * Math.cos(dir * Math.PI / 4) + ny * Math.sin(dir * Math.PI / 4));
                }
            }
            double vx = a.xs[a.n - 1] - ax, vy = a.ys[a.n - 1] - ay;
            dir = dir < 0 ? way(vx, vy) : dir;
            double cx = Math.cos(dir * Math.PI / 4), cy = Math.sin(dir * Math.PI / 4), along = Math.max(0, vx * cx + vy * cy);
            out.add(new float[]{ax + (float) (cx * along), ay + (float) (cy * along)});
            return out;
        }
    }

    /** The strokes with a Cutter in them, in the order they were drawn: the later ones cut holes in the earlier */
    public static final class Table {

        private final List<Entry> all = new ArrayList<Entry>();

        private static final class Entry {

            final WeakReference<AlcGraphRun> run;
            final Cutter of;
            /** what it cuts away (null: it cuts nothing), new each time it moves */
            volatile Area cuts;

            Entry(AlcGraphRun run, Cutter of) {
                this.run = new WeakReference<AlcGraphRun>(run);
                this.of = of;
            }
        }

        private Entry enter(AlcGraphRun run, Cutter of) {
            for (int i = all.size() - 1; i >= 0; i--) {
                if (all.get(i).run.get() == null) {
                    all.remove(i);
                }
            }
            Entry e = new Entry(run, of);
            all.add(e);
            return e;
        }

        /** what the strokes after this one cut away now, those that reach into a box */
        private List<Area> after(Entry me, Rectangle2D box) {
            List<Area> l = new ArrayList<Area>();
            for (int i = all.size() - 1; i >= 0 && all.get(i) != me; i--) {
                Entry e = all.get(i);
                AlcGraphRun r = e.run.get();
                Area a = e.cuts;
                if (a != null && r != null && !r.ink.down && (r.ink.here == null || r.ink.here.here()) && a.getBounds2D().intersects(box)) {
                    l.add(a);
                }
            }
            return l;
        }
    }

    /** Marks with the holes later strokes cut in them; or a stroke that cuts them. And a line round what is left */
    static final class Cutter extends AlcGraphLife.Living {

        private Table.Entry me;
        private Rectangle2D box;
        private List<Area> by = new ArrayList<Area>();
        private Marks edge;
        private boolean cutting;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            super.begin(g, n);
            me = run.ink.cuts == null ? null : run.ink.cuts.enter(run, this);
        }

        @Override
        boolean lives() {
            return true;
        }

        @Override
        Marks marks(String out) {
            return "edge".equals(out) ? edge : marks;
        }

        @Override
        boolean step(float dt) {
            // where the cutters were a frame ago: all have been made by now, so it doesn't matter which is made first
            List<Area> now = me == null || box == null || cutting ? new ArrayList<Area>() : run.ink.cuts.after(me, box);
            boolean same = now.size() == by.size();
            for (int i = 0; same && i < now.size(); i++) {
                same = now.get(i) == by.get(i);
            }
            by = now;
            return !same;
        }

        private static Area area(GeneralPath p, float width) {
            return new Area(Float.isNaN(width) ? p : new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND).createStrokedShape(p));
        }

        /** An Area can come in pieces that touch: only the lines that are not between two of them */
        private static GeneralPath edges(GeneralPath a) {
            List<float[]> lines = new ArrayList<float[]>();
            Map<List<Float>, Integer> count = new HashMap<List<Float>, Integer>();
            float[] c = new float[6];
            float sx = 0, sy = 0, lx = 0, ly = 0;
            for (PathIterator it = a.getPathIterator(null, 0.5); !it.isDone(); it.next()) {
                int t = it.currentSegment(c);
                if (t == PathIterator.SEG_MOVETO) {
                    sx = lx = c[0];
                    sy = ly = c[1];
                    continue;
                }
                float x = t == PathIterator.SEG_CLOSE ? sx : c[0], y = t == PathIterator.SEG_CLOSE ? sy : c[1];
                if (x != lx || y != ly) {
                    lines.add(new float[]{lx, ly, x, y});
                    count.merge(key(lx, ly, x, y), 1, Integer::sum);
                }
                lx = x;
                ly = y;
            }
            GeneralPath out = new GeneralPath();
            float px = Float.NaN, py = Float.NaN;
            for (float[] l : lines) {
                float mx = (l[0] + l[2]) / 2, my = (l[1] + l[3]) / 2;
                if (count.get(key(l[0], l[1], l[2], l[3])) > 1
                        || Math.abs(l[1] - l[3]) < 0.01f && Math.abs(l[0] - l[2]) > 3 && a.contains(mx, my - 0.3) && a.contains(mx, my + 0.3)) {   // (it splits them level)
                    px = Float.NaN;
                    continue;
                }
                if (l[0] != px || l[1] != py) {
                    out.moveTo(l[0], l[1]);
                }
                out.lineTo(l[2], l[3]);
                px = l[2];
                py = l[3];
            }
            return out;
        }

        /** a line, whichever way it runs, to about a pixel's fraction */
        private static List<Float> key(float a, float b, float c, float d) {
            float x = Math.round(a * 10), y = Math.round(b * 10), z = Math.round(c * 10), w = Math.round(d * 10);
            return x < z || x == z && y <= w ? Arrays.asList(x, y, z, w) : Arrays.asList(z, w, x, y);
        }

        @Override
        void make() {
            final Marks in = this.in.get("a") == null ? null : this.in.get("a").op.marks(this.in.get("a").out);
            if (in == null) {
                marks = edge = null;
                box = null;
                return;
            }
            int n = in.count();
            float wide = in.width(), grow = Float.isNaN(wide) ? 0 : wide / 2;
            cutting = now("cuts") >= 50 && !run.ink.down;
            final GeneralPath[] left = new GeneralPath[n];
            final Area hole = cutting ? new Area() : null;
            Rectangle2D all = null;
            int points = 0;
            boolean cut = false;
            boolean[] cutUp = new boolean[n];
            for (int i = 0; i < n; i++) {
                GeneralPath p = left[i] = new GeneralPath(GeneralPath.WIND_NON_ZERO);
                points += in.draw(i, p);
                Rectangle2D b = p.getBounds2D();
                b.setRect(b.getX() - grow, b.getY() - grow, b.getWidth() + grow * 2, b.getHeight() + grow * 2);
                all = all == null ? b : all.createUnion(b);
                if (cutting) {
                    hole.add(area(p, wide));
                    continue;
                }
                Area a = null;
                for (Area c : by) {
                    if (c.getBounds2D().intersects(b)) {
                        a = a == null ? area(p, wide) : a;
                        a.subtract(c);
                    }
                }
                if (a != null) {
                    left[i] = new GeneralPath(a);
                    cut = cutUp[i] = true;
                }
            }
            if (cut && !Float.isNaN(wide)) {   // one of its lines was cut: all of them as filled shapes
                for (int i = 0; i < n; i++) {
                    left[i] = new GeneralPath(area(left[i], left[i].getWindingRule() == GeneralPath.WIND_EVEN_ODD ? Float.NaN : wide));
                    cutUp[i] = true;
                }
            }
            box = all;
            if (me != null) {
                me.cuts = hole;
            }
            marks = cutting ? new Left(in, left, Float.NaN, true) : new Left(in, left, cut ? Float.NaN : wide, false);   // (each mark stays whole, in one colour)
            if (cut) {
                points *= 2;
            }
            float line = now("edge") * run.ink.scale;
            if (line <= 0) {
                edge = null;
            } else {
                GeneralPath[] round = new GeneralPath[n];
                for (int i = 0; i < n; i++) {
                    round[i] = cutUp[i] ? edges(left[i]) : left[i];
                }
                edge = new Left(in, round, line, false);
            }
            cost = points / 8 * (1 + by.size()) + 1;
        }
    }

    /** marks as they are now */
    private static final class Left extends Marks {

        private final Marks in;
        private final GeneralPath[] left;
        private final float width;
        private final boolean none;

        Left(Marks in, GeneralPath[] left, float width, boolean none) {
            this.in = in;
            this.left = left;
            this.width = width;
            this.none = none;
        }

        @Override
        int count() {
            return none ? 0 : left.length;
        }

        @Override
        float width() {
            return width;
        }

        @Override
        void at(int i, At into) {
            in.at(i, into);
        }

        @Override
        int draw(int i, GeneralPath out) {
            GeneralPath p = left[i];
            out.append(p, false);
            int n = 0;
            for (PathIterator it = p.getPathIterator(null); !it.isDone(); it.next()) {
                n++;
            }
            return n;
        }
    }
}
