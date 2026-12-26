package org.alchemy.core;

import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;
import java.util.Arrays;
import java.util.List;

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

    // ---------------------------------------------------------------- feedback

    static final String LOOP = "node b ribbon 0 0\nset b.width = 10\nnode x feedback 0 0\nnode l layer 0 0\nwire pen.o -> b.a\nwire b.o -> x.a\nwire x.o -> l.a\nwire l.o -> out.1\n";

    static AlcGraphRun loop(String sets, AlcGraphParts.Ink k) {
        return GraphRunCheck.run(LOOP + sets, k, new AlcGraphPins());
    }

    /** go on for ms, a frame every dt ms */
    static void go(AlcGraphRun r, AlcGraphParts.Music m, double ms, double dt) {
        for (double t = 0; t < ms - 0.01; t += dt) {
            clock += dt;
            r.advance(dt, m, Math.round(clock), 100);
            r.layout(Math.round(clock));
        }
    }

    static double clock = 5000;

    /** echo k's box: the newest is drawn last */
    static Rectangle2D echo(AlcGraphRun r, int k) {
        return box(r, r.op("x").marks.count() - 1 - k);
    }

    static void feedback() {
        GraphRunCheck.Fake m = new GraphRunCheck.Fake();
        String still = "set x.echoes = 10\nset x.every = 0.1\nset x.zoom = -10\nset x.turn = 0\nset x.fade = 20\n";
        AlcGraphRun r = loop(still, level(90, 400));
        go(r, m, 16, 16);
        need(r.op("x").failed == null && r.op("x").marks.count() == 11, "a finished stroke has all its echoes at once: " + r.op("x").marks.count());
        boolean ok = true;
        for (int k = 0; k <= 10; k++) {
            Rectangle2D b = echo(r, k);
            double z = Math.pow(0.9, k);
            ok &= near(b.getWidth(), 400 * z, 0.5) && near(b.getCenterX(), 320 + (250 - 320) * z, 0.5) && near(b.getHeight(), 10 * z, 0.5);
            ok &= near(r.op("x").marks.alpha(10 - k), Math.pow(0.8, k), 0.01);
        }
        need(ok, "each echo is smaller, nearer the middle and fainter than the one before");
        List<AlcGraphRun.Piece> l = r.shown();
        ok = l.size() == 11;
        for (int i = 1; i < l.size(); i++) {
            ok &= l.get(i).alpha > l.get(i - 1).alpha;
        }
        need(ok && l.get(l.size() - 1).alpha >= 254, "the line itself is on top, the faintest at the back: " + l.size() + " shapes");
        r = loop(still + "set x.turn = 90\n", level(90, 400));
        go(r, m, 16, 16);
        need(echo(r, 1).getHeight() > 300 && echo(r, 2).getHeight() < 20, "Turn turns each a step further");
        r = loop(still + "set x.zoom = 0\nset x.driftx = 20\n", level(90, 400));
        go(r, m, 16, 16);
        need(near(echo(r, 3).getX() - echo(r, 0).getX(), 60, 0.5), "Drift moves each a step further");
        r = loop(still + "set x.middle = stroke\n", level(90, 400));
        go(r, m, 16, 16);
        need(near(echo(r, 5).getCenterX(), 250, 1), "round the stroke's own middle: " + echo(r, 5).getCenterX());

        // the echoes hear the music later
        String swell = "node g src-bass 0 0\nwire g.o -> b.width\n";
        for (double dt : new double[]{1000 / 30.0, 1000 / 120.0}) {
            r = loop(still + "set x.zoom = 0\nset b.width = 40\n" + swell, level(90, 400));
            m.set("Bass", 0.2f);
            go(r, m, 1500, dt);
            m.set("Bass", 1);
            go(r, m, 150, dt);
            need(echo(r, 1).getHeight() > 39 && echo(r, 2).getHeight() < 9, "a swell is on its first echo after one step (" + Math.round(1000 / dt) + " frames a second)");
            go(r, m, 400, dt);
            need(echo(r, 5).getHeight() > 39 && echo(r, 6).getHeight() < 9, "...and on its fifth after five");
        }
        m.set("Bass", 0.5f);
        go(r, m, 3000, 16);
        long times = r.op("x").times, drawn = r.op("l").times;
        go(r, m, 1000, 16);
        need(!r.changed() && r.op("x").times == times && r.op("l").times == drawn, "when nothing moves any more it rests");

        // while the pen draws, the echoes are the line as it was
        AlcGraphParts.Ink full = level(100, 400), k = level(100, 400);
        k.down = true;
        k.n = 1;
        r = loop(still + "set x.zoom = 0\n", k);
        for (int i = 2; i <= 100; i++) {
            k.n = i;
            go(r, new GraphRunCheck.Fake(), 10, 10);
        }
        double w0 = echo(r, 0).getWidth(), w3 = echo(r, 3).getWidth();
        need(near(w0 - w3, 3 * 0.1 * 1000 / 10 * 400 / 99, 15), "under the pen, echo 3 is the line three steps ago: " + w0 + " and " + w3);
        need(r.op("x").marks.count() <= 11, "never more than Echoes: " + r.op("x").marks.count());
        k.down = false;
        go(r, new GraphRunCheck.Fake(), 1300, 16);
        need(near(echo(r, 10).getWidth(), 400, 1), "after it lifts they all catch up");

        k = level(2, 0);
        k.down = true;
        r = loop(still, k);
        go(r, new GraphRunCheck.Fake(), 16, 16);
        need(r.op("x").marks.count() == 1, "a dot under the pen has no past yet");
        go(r, new GraphRunCheck.Fake(), 550, 16);
        need(r.op("x").marks.count() == 6, "...and gets an echo every step though nothing changes: " + r.op("x").marks.count());

        // limits, and what it is plugged into
        r = loop(still + "set x.echoes = 40\nset x.zoom = 0\n", level(8000, 30000));
        go(r, m, 16, 16);
        long points = 0;
        for (int i = 0; i < r.op("x").marks.count(); i++) {
            points += r.op("x").marks.draw(i, new GeneralPath());
        }
        need(points <= AlcGraphRun.MAX_POINTS * r.longest && r.op("x").marks.count() > 2 && r.op("x").trimmed > 0, "a huge line keeps its newest echoes: " + r.op("x").marks.count() + ", " + points + " points");
        r = loop(still + "set x.zoom = 50\nset x.echoes = 40\nset x.fade = 0\n", level(90, 400));
        go(r, m, 16, 16);
        need(echo(r, r.op("x").marks.count() - 1).getWidth() < 400 * 31, "growing echoes stop before they are endless");
        r = loop(still + "set x.zoom = -50\nset x.echoes = 40\nset x.fade = 0\n", level(90, 400));
        go(r, m, 16, 16);
        need(r.op("x").marks.count() < 12, "and shrinking ones before they are nothing: " + r.op("x").marks.count());
        r = loop(still + "node p repeat 0 0\nset p.kind = kaleido\nset p.copies = 3\nwire b.o -> p.a\nwire p.o -> x.a\n", level(90, 400));
        go(r, m, 16, 16);
        need(echo(r, 0).getHeight() > 300 && near(echo(r, 1).getHeight(), 0.9 * echo(r, 0).getHeight(), 2), "Repeat marks into Feedback: the whole pattern echoes");
        r = loop(still + "node p repeat 0 0\nset p.kind = kaleido\nset p.copies = 3\nwire x.o -> p.a\nwire p.o -> l.a\n", level(90, 400));
        go(r, m, 16, 16);
        need(r.shown().size() == 11 && r.shown().get(10).path.getBounds2D().getHeight() > 300, "Feedback into Repeat marks: the echoes are repeated");
        r = loop(still + "node c alternate 0 0\nset c.c1 = #ff0000\nset c.c2 = #0000ff\nwire c.o -> l.c\n", level(90, 400));
        go(r, m, 16, 16);
        java.util.Set<Integer> seen = new java.util.HashSet<Integer>();
        for (AlcGraphRun.Piece q : r.shown()) {
            seen.add(q.colour.getRGB());
        }
        need(seen.size() == 2, "Alternate still gives its two colours: " + seen.size());
        r = loop(still + "set x.hue = 20\nset l.c1 = #ff2020\n", level(90, 400));
        go(r, m, 16, 16);
        java.awt.Color c = r.shown().get(7).colour;
        need(c.getGreen() > 150 && r.shown().get(10).colour.getRGB() == 0xffff2020, "Hue moves each a step round the colour wheel: " + c);
        r = loop(still + "node c ramp 0 0\nwire c.o -> l.c\nset x.echoes = 40\nset x.fade = 5\n", level(90, 400));
        go(r, m, 16, 16);
        need(r.shown().size() <= AlcGraphRun.SLOTS && r.op("l").trimmed == 0, "a Ramp along the line still fits in a layer: " + r.shown().size() + " shapes");
        r = loop(still + "set x.every = 0.4\nset x.step = on the beat\n", level(90, 400));
        go(r, m, 16, 16);
        need(near(((AlcGraphPlay.Feedback) r.op("x")).every(), 500, 1), "on the beat, 0.4 s at 120 BPM is one beat: " + ((AlcGraphPlay.Feedback) r.op("x")).every());
        for (int n = 1; n < 3; n++) {
            r = loop(still, level(n, 0));
            go(r, m, 16, 16);
            Rectangle2D b = echo(r, 1);
            need(r.op("x").failed == null && !Double.isNaN(b.getX()), "a tap doesn't upset it (" + n + ")");
        }
        r = GraphRunCheck.run("node al along 0 0\nset al.spacing = 80\nnode s mysvg 0 0\nnode x feedback 0 0\nnode l layer 0 0\n" + SvgNodeCheck.BUG
                + "wire pen.o -> al.a\nwire al.o -> s.a\nwire s.o -> x.a\nwire x.o -> l.a\nwire l.o -> out.1\n" + still, level(90, 400), new AlcGraphPins());
        go(r, m, 16, 16);
        java.util.List<AlcGraphRun.Piece> bugs = r.shown();
        need(bugs.size() > 9 && bugs.size() <= AlcGraphRun.SLOTS && r.op("x").failed == null, "your own drawing echoes in its own colours: " + bugs.size() + " shapes");
        need(bugs.get(bugs.size() - 1).alpha == 255 && bugs.get(0).alpha < 120 && bugs.get(0).path.getBounds2D().getWidth() < 0.7 * bugs.get(bugs.size() - 1).path.getBounds2D().getWidth(), "...the oldest at the back, faint and small");
        r = run("node x feedback 0 0\nnode l layer 0 0\nwire x.o -> l.a\nwire l.o -> out.1\n", level(90, 400));
        need(r.shown().isEmpty(), "with nothing plugged in it draws nothing");
    }

    public static void main(String[] args) {
        feedback();
        scatterThrow();
        rays();
        System.out.println(GraphRunCheck.fails == 0 ? "PLAY NODES OK" : "PLAY NODES FAILED");
        System.exit(GraphRunCheck.fails == 0 ? 0 : 1);
    }
}
