package org.alchemy.core;

import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;
import java.util.Arrays;

/** The Happy Accidents nodes: what each one draws, its limits, and what it does with next to nothing */
public class PlayNodesCheck {

    static void need(boolean ok, String what) {
        GraphRunCheck.need(ok, what);
    }

    /** a level stroke, len px to the right, even speed */
    static AlcGraphParts.Ink level(int n, float len) {
        AlcGraphParts.Ink k = GraphRunCheck.ink(n, 7);
        for (int i = 0; i < n; i++) {
            k.xs[i] = 50 + len * i / Math.max(1, n - 1);
            k.ys[i] = 200;
            k.sp[i] = 0.5f;
        }
        return k;
    }

    /** a node called x, with its line in and its marks out */
    static AlcGraphRun marks(String type, String sets, String more, AlcGraphParts.Ink k) {
        return run("node x " + type + " 0 0\nnode l layer 0 0\n" + sets + "wire pen.o -> x.a\n" + more + "wire x.o -> l.a\nwire l.o -> out.1\n", k);
    }

    static AlcGraphRun run(String nodes, AlcGraphParts.Ink k) {
        AlcGraphRun r = GraphRunCheck.run(nodes, k, new AlcGraphPins());
        GraphRunCheck.frame(r, new GraphRunCheck.Fake(), 100);
        if (r.op("x") == null || r.op("x").failed != null) {
            need(false, "node x works: " + (r.op("x") == null ? "it isn't there" : r.op("x").failed));
        }
        return r;
    }

    static Rectangle2D box(AlcGraphRun r, int i) {
        GeneralPath p = new GeneralPath();
        r.op("x").marks.draw(i, p);
        return p.getBounds2D();
    }

    static boolean near(double a, double b, double by) {
        return Math.abs(a - b) <= by;
    }

    static void rays() {
        String s = "set x.spacing = 10\nset x.length = 60\nset x.width = 2\n";
        AlcGraphRun r = marks("rays", s, "", level(90, 400));
        need(r.op("x").marks.count() == 41, "a ray every 10 px of 400: " + r.op("x").marks.count());
        Rectangle2D b = box(r, 20);
        need(near(b.getHeight(), 60, 1) && near(b.getWidth(), 2, 0.1) && near(b.getCenterY(), 200, 0.1), "across: upright, its middle on the line " + b);
        b = box(marks("rays", s + "set x.way = along\n", "", level(90, 400)), 20);
        need(near(b.getWidth(), 60, 1) && near(b.getHeight(), 2, 0.1), "along: lying on the line " + b);
        b = box(marks("rays", s + "set x.way = mirrored\n", "", level(90, 400)), 20);
        need(near(b.getHeight(), 60, 1), "mirrored: a level line has upright rays " + b);
        for (float a : new float[]{0, 0.5f, 2}) {
            need(near(AlcGraphPlay.way("mirrored", a), Math.PI / 2 - a, 1e-5), "mirrored turns the other way at " + a);
        }
        AlcGraphParts.Ink k = level(90, 400);
        for (int i = 0; i < k.n; i++) {
            k.sp[i] = i < 45 ? 0.2f : 0.9f;
        }
        r = marks("rays", s, "node v src-speed 0 0\nwire v.o -> x.length\n", k);
        need(box(r, 35).getHeight() > 3 * box(r, 5).getHeight(), "Speed into Length: long where it was fast, " + box(r, 5).getHeight() + " and " + box(r, 35).getHeight());
        r = marks("rays", "set x.spacing = 2\n", "", level(4000, 40000));
        int c = r.op("x").marks.count();
        b = box(r, c - 1);
        need(c <= 1500 * r.longest && c > 1400 * r.longest && r.op("x").trimmed > 0, "a very long stroke stops at the limit: " + c);
        need(near(b.getCenterX(), 40050, 400), "...and still reaches its end: " + b.getCenterX());
        for (int n = 1; n < 3; n++) {
            r = marks("rays", s, "", level(n, 0));
            need(r.op("x").marks.count() == 1 && box(r, 0).getHeight() > 1 && !Double.isNaN(box(r, 0).getX()), "a tap is one ray (" + n + " points)");
        }
        r = marks("rays", s, "node t mirror 0 0\nwire pen.o -> t.a\nwire t.o -> x.a\n", level(90, 400));
        need(r.op("x").marks.count() % 41 == 0 && r.op("x").marks.count() > 41, "every line coming in has its own: " + r.op("x").marks.count());
    }

    static AlcGraphParts.Points thrown(String sets, AlcGraphParts.Ink k) {
        return run("node a along 0 0\nset a.spacing = 10\nnode x scatter 0 0\nset x.scatter = 30\n" + sets + "node s stamps 0 0\nnode l layer 0 0\n"
                + "wire pen.o -> a.a\nwire a.o -> x.a\nwire x.o -> s.a\nwire s.o -> l.a\nwire l.o -> out.1\n", k).op("x").points;
    }

    static void scatterThrow() {
        AlcGraphParts.Points p = thrown("", GraphRunCheck.ink(90, 7));
        int h = Arrays.hashCode(Arrays.copyOf(p.xs, p.n)) * 31 + Arrays.hashCode(Arrays.copyOf(p.ys, p.n));
        need(p.n == OLD_N && h == OLD_HASH, "with no Throw the points are where .51 put them: " + p.n + ", " + h);
        AlcGraphParts.Points a = thrown("set x.throw = along\n", level(90, 400)), c = thrown("set x.throw = across\n", level(90, 400));
        boolean on = true, off = true, up = false, down = false;
        float far = 0;
        for (int i = 0; i < a.n; i++) {
            float x = 50 + i * 10;
            on &= near(a.ys[i], 200, 0.01) && a.xs[i] >= x - 0.01 && a.xs[i] <= x + 30.01;
            far = Math.max(far, a.xs[i] - x);
            off &= near(c.xs[i], x, 0.01) && Math.abs(c.ys[i] - 200) <= 30.01;
            up |= c.ys[i] < 190;
            down |= c.ys[i] > 210;
        }
        need(on && far > 20, "along: only forwards, and only along the line (as far as " + far + ")");
        need(off && up && down, "across: to both sides, and no further along");
    }

    /** what .51 gave: see scatterThrow */
    static final int OLD_N = 68, OLD_HASH = 217106863;

    public static void main(String[] args) {
        scatterThrow();
        rays();
        System.out.println(GraphRunCheck.fails == 0 ? "PLAY NODES OK" : "PLAY NODES FAILED");
        System.exit(GraphRunCheck.fails == 0 ? 0 : 1);
    }
}
