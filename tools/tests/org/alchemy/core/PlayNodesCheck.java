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
        return run("node x " + type + " 0 0\nnode l layer 0 0\n" + sets + "wire pen.o -> x.a\nwire x.o -> l.a\nwire l.o -> out.1\n" + more, k);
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
        // a real pen's points are on whole pixels: a slope of 1 in 5 comes as steps
        k = level(200, 400);
        for (int i = 0; i < k.n; i++) {
            k.xs[i] = 50 + 2 * i;
            k.ys[i] = Math.round(200 + 0.4f * i);
        }
        r = marks("rays", s, "", k);
        double lean = 0;
        for (int i = 0; i < r.op("x").marks.count(); i++) {
            AlcGraphParts.At p = new AlcGraphParts.At();
            r.op("x").marks.at(i, p);
            lean = Math.max(lean, Math.abs(Math.toDegrees(p.angle) - Math.toDegrees(Math.atan(0.2))));
        }
        need(lean < 6, "rays stand evenly on a line of whole pixels: off by " + lean + " degrees");
        for (int i = 0; i < k.n; i++) {   // a square corner
            k.xs[i] = 50 + 2 * Math.min(i, 100);
            k.ys[i] = 200 + 2 * Math.max(0, i - 100);
        }
        r = marks("rays", s, "", k);
        AlcGraphParts.At p0 = new AlcGraphParts.At(), p1 = new AlcGraphParts.At();
        r.op("x").marks.at(17, p0);
        r.op("x").marks.at(23, p1);
        need(near(p0.angle, 0, 0.01) && near(p1.angle, Math.PI / 2, 0.01), "...and still turn a corner in one go");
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

    // ---------------------------------------------------------------- overshoot

    static AlcGraphParts.Path[] thrownLines(String sets, String more, AlcGraphParts.Ink k) {
        return run("node x overshoot 0 0\nnode r ribbon 0 0\nnode l layer 0 0\nwire pen.o -> x.a\nwire x.o -> r.a\nwire r.o -> l.a\nwire l.o -> out.1\n" + sets + more, k).op("x").paths;
    }

    /** a round stroke, its points about 5 px apart, with a hand that shakes by so much */
    static AlcGraphParts.Ink round(int n, float shake) {
        AlcGraphParts.Ink k = level(n, 400);
        java.util.Random r = new java.util.Random(3);
        for (int i = 0; i < n; i++) {
            double a = 5.0 * i / 120;
            k.xs[i] = 300 + (float) (120 * Math.cos(a) + shake * (r.nextFloat() * 2 - 1));
            k.ys[i] = 200 + (float) (120 * Math.sin(a) + shake * (r.nextFloat() * 2 - 1));
        }
        return k;
    }

    static void overshoot() {
        String s = "set x.throw = 60\n";
        AlcGraphParts.Path[] p = thrownLines(s + "set x.copies = 0\n", "", level(90, 400));
        need(p.length == 1, "no copies: just the line");
        p = thrownLines(s + "set x.copies = 8\n", "", level(90, 400));
        boolean on = p.length == 9, same = p.length == 9;
        for (int i = 0; on && i < 90; i++) {
            same &= p[0].xs[i] == 50 + 400 * i / 89f && p[0].ys[i] == 200;
            on &= near(p[8].ys[i], 200, 0.01) && near(p[8].xs[i] - p[0].xs[i], 30, 0.5) && near(p[4].xs[i] - p[0].xs[i], 15, 0.5);
        }
        need(same, "eight copies are nine lines, the one you drew first: " + p.length);
        need(on, "at one speed a straight line is only pushed on, each copy further");
        p = thrownLines(s + "set x.copies = 1\nset x.sideways = 100\n", "", level(90, 400));
        need(near(p[1].ys[45], 230, 0.5) && near(p[1].xs[45], p[0].xs[45], 0.5), "Sideways 100 throws it square off the line");
        AlcGraphParts.Ink k = level(90, 400);
        for (int i = 0; i < 90; i++) {
            k.sp[i] = i < 45 ? 0.1f : 0.9f;
        }
        p = thrownLines(s + "set x.copies = 1\nset x.sideways = 100\n", "", k);
        need(p[1].ys[80] - 200 > 5 * (p[1].ys[10] - 200), "the fast half is thrown further: " + (p[1].ys[10] - 200) + " and " + (p[1].ys[80] - 200));
        AlcGraphParts.Path a = thrownLines(s + "set x.copies = 1\n", "", round(120, 0))[1], b = thrownLines(s + "set x.copies = 1\n", "", round(120, 0.4f))[1];
        double worst = 0;
        for (int i = 0; i < 120; i++) {
            worst = Math.max(worst, Math.hypot(a.xs[i] - b.xs[i], a.ys[i] - b.ys[i]));
        }
        need(worst < 3, "a shaky hand doesn't show in what is thrown: " + worst + " px");
        // as a real pen reports it: close together, on whole pixels, not evenly, the speed jumping about
        AlcGraphParts.Ink k0 = level(320, 400), k1 = level(320, 400);
        java.util.Random rnd = new java.util.Random(4);
        double turn = 0;
        for (int i = 0; i < 320; i++) {
            turn += (0.3 + 1.4 * rnd.nextDouble()) * 2 / 150;
            k0.xs[i] = 300 + (float) (150 * Math.cos(turn));
            k0.ys[i] = 200 + (float) (150 * Math.sin(turn));
            k1.xs[i] = Math.round(k0.xs[i]);
            k1.ys[i] = Math.round(k0.ys[i]);
            k1.sp[i] = 0.5f + 0.2f * (rnd.nextFloat() - 0.5f);
        }
        a = thrownLines("set x.throw = 190\nset x.copies = 1\n", "", k0)[1];
        b = thrownLines("set x.throw = 190\nset x.copies = 1\n", "", k1)[1];
        worst = 0;
        for (int i = 6; i < 314; i++) {   // ragged: how far a throw sticks out from its neighbours' (it may drift with the speed)
            double ex = 0, ey = 0;
            for (int j = i - 6; j <= i + 6; j++) {
                ex += (b.xs[j] - k1.xs[j] - a.xs[j] + k0.xs[j]) / 13;
                ey += (b.ys[j] - k1.ys[j] - a.ys[j] + k0.ys[j]) / 13;
            }
            worst = Math.max(worst, Math.hypot(b.xs[i] - k1.xs[i] - a.xs[i] + k0.xs[i] - ex, b.ys[i] - k1.ys[i] - a.ys[i] + k0.ys[i] - ey));
        }
        need(worst < 1.5, "nor do whole pixels and a jumping speed, thrown 95 px: ragged by " + worst + " px");
        AlcGraphRun r = run("node m rows 0 0\nset m.copies = 24\nset m.rowstep = 5\nnode m2 rows 0 0\nset m2.copies = 7\nset m2.rowstep = 9\nnode x overshoot 0 0\nset x.copies = 24\nnode r ribbon 0 0\nnode l layer 0 0\n"
                + "wire pen.o -> m.a\nwire m.o -> m2.a\nwire m2.o -> x.a\nwire x.o -> r.a\nwire r.o -> l.a\nwire l.o -> out.1\n", level(200, 400));
        p = r.op("x").paths;
        int in = r.op("m2").paths.length;
        long points = 0;
        for (AlcGraphParts.Path q : p) {
            points += q.n;
        }
        need(p.length <= AlcGraphRun.MAX_PATHS && points <= AlcGraphRun.MAX_POINTS * r.longest && p.length % in == 0 && p.length > in && r.op("x").trimmed > 0,
                in + " lines in: every one gets the same, within the limits: " + p.length + ", " + points + " points");
        for (int n = 1; n < 3; n++) {
            p = thrownLines(s, "", level(n, 0));
            need(p.length > 0 && !Float.isNaN(p[p.length - 1].xs[0]), "a tap (" + n + ")");
        }
    }

    // ---------------------------------------------------------------- weave

    static AlcGraphRun weave(String sets, String more, AlcGraphParts.Ink k) {
        return marks("weave", "set x.width = 1\n" + sets, more, k);
    }

    /** the two ends of thread i, from its box's middle line: {x0, y0, x1, y1} */
    static float[] ends(AlcGraphRun r, int i) {
        return ((AlcGraphPlay.Threads) r.op("x").marks).ends(i);
    }

    static boolean shows(String join, String key) {
        AlcGraph g = AlcGraph.read("nodebrush = 1\nnode out brush 0 0\nnode pen pen 0 0\nnode x weave 0 0\nset x.join = " + join + "\n");
        return AlcNodes.shown(g, g.node("x"), AlcNodes.get("weave").setting(key));
    }

    static void weave() {
        need(shows("near", "reach") && !shows("times", "reach") && shows("times", "times") && !shows("in step", "times") && shows("in step", "spacing"), "Weave shows only what its Join uses");
        String two = "node m rows 0 0\nset m.copies = 1\nset m.rowstep = 100\nset m.rowangle = 90\nset m.rowscale = 0\nwire pen.o -> m.a\nwire m.o -> x.a\n";
        AlcGraphRun r = weave("set x.spacing = 10\n", two, level(90, 400));
        boolean ok = r.op("x").marks.count() == 41;
        for (int i = 0; ok && i < 41; i++) {
            float[] e = ends(r, i);
            ok &= near(e[0], 50 + i * 10, 0.5) && near(e[2], e[0], 0.5) && near(Math.abs(e[3] - e[1]), 100, 0.5);
        }
        need(ok, "in step: two lines 100 px apart are joined by upright threads: " + r.op("x").marks.count());
        Rectangle2D b = box(r, 5);
        need(near(b.getWidth(), 1, 0.1) && near(b.getHeight(), 100, 0.5), "...as thin as Width " + b);
        r = weave("set x.spacing = 10\nset x.bow = 50\n", two, level(90, 400));
        need(near(box(r, 5).getWidth(), 26, 3), "Bow bends them: " + box(r, 5).getWidth());
        r = weave("set x.spacing = 10\n", "node m rows 0 0\nset m.copies = 1\nset m.rowstep = 60\nset m.rowangle = 90\nwire pen.o -> m.a\nwire m.o -> x.b\n", level(90, 400));
        need(r.op("x").marks.count() == 41 && r.op("x").failed == null, "With sews to another path: " + r.op("x").marks.count());

        AlcGraphParts.Ink k = level(181, 400);
        for (int i = 0; i <= 180; i++) {
            k.xs[i] = 300 + 100 * (float) Math.cos(i * Math.PI / 90);
            k.ys[i] = 200 + 100 * (float) Math.sin(i * Math.PI / 90);
        }
        r = weave("set x.join = times\nset x.times = 2\nset x.spacing = 6.283\n", "", k);
        double worst = 0;
        for (int i = 0; i < r.op("x").marks.count(); i++) {
            float[] e = ends(r, i);
            double a0 = Math.atan2(e[1] - 200, e[0] - 300), a1 = Math.atan2(e[3] - 200, e[2] - 300);
            worst = Math.max(worst, Math.abs(Math.IEEEremainder(a1 - 2 * a0, 2 * Math.PI)));
        }
        need(r.op("x").marks.count() > 95 && worst < 0.05, "times 2: each place on a circle goes to the one twice as far round (" + worst + ")");

        k = round(150, 0);   // more than once round
        r = weave("set x.join = near\nset x.reach = 48\nset x.spacing = 8\n", "", k);
        int c = r.op("x").marks.count();
        ok = c > 20;
        for (int i = 0; i < c; i++) {
            float[] e = ends(r, i);
            double d = Math.hypot(e[2] - e[0], e[3] - e[1]);
            ok &= d <= 48.01 && d > 8.5;
        }
        need(ok, "near: no thread longer than Reach, and none to the place next door: " + c);
        AlcGraphRun r2 = weave("set x.join = near\nset x.reach = 48\nset x.spacing = 8\n", "", round(150, 0));
        need(GraphRunCheck.print(r.shown()).equals(GraphRunCheck.print(r2.shown())), "the same stroke is sewn the same way");
        AlcGraphParts.Ink half = round(150, 0);
        half.n = 100;
        r2 = weave("set x.join = near\nset x.reach = 48\nset x.spacing = 8\n", "", half);
        java.util.Set<String> all = new java.util.HashSet<String>();
        for (int i = 0; i < c; i++) {
            all.add(Math.round(ends(r, i)[0]) + "," + Math.round(ends(r, i)[1]) + "," + Math.round(ends(r, i)[2]) + "," + Math.round(ends(r, i)[3]));
        }
        int kept = 0, was = r2.op("x").marks.count();
        for (int i = 0; i < was; i++) {
            float[] e = ends(r2, i);
            kept += all.contains(Math.round(e[0]) + "," + Math.round(e[1]) + "," + Math.round(e[2]) + "," + Math.round(e[3])) ? 1 : 0;
        }
        need(was > 10 && kept >= was - 6, "threads stay as you go on drawing: " + kept + " of " + was);

        k = level(8000, 400);
        java.util.Random rnd = new java.util.Random(5);
        double at = 0;
        for (int i = 1; i < 8000; i++) {   // 40,000 px of scribble in 600 x 400
            at += (rnd.nextDouble() - 0.5) * 0.9;
            k.xs[i] = Math.max(20, Math.min(620, k.xs[i - 1] + 5 * (float) Math.cos(at)));
            k.ys[i] = Math.max(20, Math.min(420, k.ys[i - 1] + 5 * (float) Math.sin(at)));
        }
        long best = Long.MAX_VALUE;
        for (int i = 0; i < 6; i++) {
            r = weave("set x.join = near\n", "", k);
            best = Math.min(best, r.op("x").ns);
        }
        c = r.op("x").marks.count();
        need(c <= AlcGraphPlay.MAX_THREADS * r.longest && c > 0.7 * AlcGraphPlay.MAX_THREADS * r.longest && r.op("x").trimmed > 0, "a huge scribble stays within the limit: " + c);
        need(best < 30e6, "...and is sewn in " + best / 1000000.0 + " ms");
        int early = 0;
        for (int i = 0; i < c; i++) {
            AlcGraphParts.At p = new AlcGraphParts.At();
            r.op("x").marks.at(i, p);
            early += p.u < 0.5 ? 1 : 0;
        }
        need(early > 0.3 * c && early < 0.7 * c, "...evenly, not only where it started: " + early + " in the first half");
        for (String join : new String[]{"in step", "times", "near"}) {
            r = weave("set x.join = " + join + "\n", "", level(90, 400));
            need(r.op("x").marks.count() > 5 && r.shown().size() == 1 && r.shown().get(0).path.getBounds2D().getWidth() > 100, "one line alone, " + join + ": sewn to itself " + r.op("x").marks.count());
            for (int n = 1; n < 3; n++) {
                r = weave("set x.join = " + join + "\n", "", level(n, 0));
                for (AlcGraphRun.Piece q : r.shown()) {
                    need(!Double.isNaN(q.path.getBounds2D().getX()), "a tap, " + join);
                }
            }
        }
        r = weave("set x.join = in step\n", "node o overshoot 0 0\nset o.copies = 6\nset o.sideways = 60\nwire pen.o -> o.a\nwire o.o -> x.a\n", round(120, 0));
        float[] e = ends(r, 40);
        need(r.op("x").marks.count() > 6 * 40 && Math.hypot(e[2] - e[0], e[3] - e[1]) < 15, "Overshoot's copies are sewn each to the next: " + r.op("x").marks.count());
        r = weave("node f feedback 0 0\nset f.echoes = 5\nset x.join = times\n", "wire x.o -> f.a\nwire f.o -> l.a\n", round(120, 0));
        need(r.op("f").failed == null && r.shown().size() == 6, "Weave into Feedback: " + r.shown().size() + " shapes");
    }

    // ---------------------------------------------------------------- travel, spectrum along

    static final String ALONG = "node b rays 0 0\nset b.spacing = 10\nset b.length = 100\nnode l layer 0 0\nwire pen.o -> b.a\nwire b.o -> l.a\nwire l.o -> out.1\n";

    /** 41 rays along a level line, x feeding their length */
    static AlcGraphRun along(String node, String sets, AlcGraphParts.Ink k) {
        return GraphRunCheck.run(ALONG + node + "wire x.o -> b.length\n" + sets, k, new AlcGraphPins());
    }

    static final String BASS = "node g src-bass 0 0\nnode x travel 0 0\nwire g.o -> x.a\n";

    /** how long ray i is, in hundredths: what x says there */
    static double says(AlcGraphRun r, int i) {
        GeneralPath p = new GeneralPath();
        r.op("b").marks.draw(i, p);
        return p.getBounds2D().getHeight() / 100;
    }

    static boolean say(AlcGraphRun r, double a, double b, double c) {
        return near(says(r, 0), a, 0.03) && near(says(r, 20), b, 0.03) && near(says(r, 40), c, 0.03);
    }

    static String said(AlcGraphRun r) {
        return " " + says(r, 0) + ", " + says(r, 20) + ", " + says(r, 40);
    }

    static void travel() {
        GraphRunCheck.Fake m = new GraphRunCheck.Fake();
        for (double dt : new double[]{1000 / 30.0, 1000 / 120.0}) {
            String at = " (" + Math.round(1000 / dt) + " frames a second)";
            for (String from : new String[]{"start", "end", "middle"}) {
                m.set("Bass", 0.2f);
                AlcGraphRun r = along(BASS, "set x.takes = 1\nset x.from = " + from + "\n", level(90, 400));
                go(r, m, 1200, dt);
                need(r.op("x").failed == null && say(r, 0.2, 0.2, 0.2), "a steady bass is the same all along" + at + said(r));
                boolean s = "start".equals(from), mid = "middle".equals(from);
                m.set("Bass", 1);
                go(r, m, 100, dt);
                m.set("Bass", 0.2f);
                need(say(r, s ? 1 : 0.2, mid ? 1 : 0.2, s || mid ? 0.2 : 1), "a kick starts at the " + from + " at once" + at + said(r));
                go(r, m, 450, dt);
                need(mid ? near(says(r, 10), 1, 0.03) && near(says(r, 30), 1, 0.03) && says(r, 20) < 0.25 : say(r, 0.2, 1, 0.2), "...is half way after half the time" + at + said(r));
                go(r, m, 500, dt);
                need(say(r, s ? 0.2 : 1, 0.2, s || mid ? 1 : 0.2), "...and at the other end after all of it" + at + said(r));
                go(r, m, 200, dt);
                need(say(r, 0.2, 0.2, 0.2), "...then gone" + at);
                long t = r.op("b").times;
                go(r, m, 1000, dt);
                need(r.op("b").times == t && !r.changed(), "and nothing is worked out any more" + at + " " + (r.op("b").times - t));
            }
        }
        AlcGraphRun r = along(BASS, "set x.takes = 0\n", level(90, 400));
        m.set("Bass", 0.3f);
        go(r, m, 100, 16);
        m.set("Bass", 0.9f);
        go(r, m, 16, 16);
        need(say(r, 0.9, 0.9, 0.9), "Takes 0: everywhere at once" + said(r));
        r = along(BASS, "set x.takes = 0\nset x.fades = 100\n", level(90, 400));
        go(r, m, 16, 16);
        need(say(r, 0.9, 0.45, 0), "Fades 100: nothing left at the far end");

        // a stroke that rested through a quiet minute: the kick after it is sharp, not a slow ramp from a minute ago
        r = along(BASS, "set x.takes = 1\n", level(90, 400));
        m.set("Bass", 0.2f);
        go(r, m, 200, 16);
        clock += 60000;
        m.set("Bass", 1);
        go(r, m, 100, 16);
        need(near(says(r, 0), 1, 0.03) && says(r, 20) < 0.25, "after a rest a kick is still sharp:" + said(r));

        // on the beat: 120 a minute, so 0.8 s becomes two beats, 1 s
        m.set("Bass", 0.2f);
        r = along(BASS, "set x.takes = 0.8\nset x.step = on the beat\n", level(90, 400));
        go(r, m, 1200, 16);
        m.set("Bass", 1);
        go(r, m, 100, 16);
        m.set("Bass", 0.2f);
        go(r, m, 450, 16);
        need(says(r, 20) > 0.97, "on the beat: it takes the nearest number of beats" + said(r));

        // the pen's own signals are where they were drawn already
        AlcGraphParts.Ink k = level(90, 400);
        for (int i = 0; i < 90; i++) {
            k.ps[i] = 0.2f + 0.6f * i / 89f;
        }
        r = along("node g src-pressure 0 0\nnode x travel 0 0\nwire g.o -> x.a\n", "set x.fades = 50\n", k);
        go(r, m, 100, 16);
        need(say(r, 0.2, 0.5, 0.8) && !r.lives(), "Pressure goes straight through" + said(r));
        r = along("node x travel 0 0\n", "", level(90, 400));
        go(r, m, 100, 16);
        need(r.op("x").failed == null && say(r, 1, 1, 1), "nothing plugged in: the slider as it is" + said(r));

        // Reaction
        m.set("Bass", 0.2f);
        r = along(BASS, "set x.takes = 1\n", level(90, 400));
        r.advance(16, m, 100000, 0);
        r.layout(100000);
        need(say(r, 1, 1, 1), "Reaction 0 stills it, as it stills Bass" + said(r));
        for (int n = 0; n < 3; n++) {
            r = along(BASS, "", level(n, 0));
            go(r, m, 50, 16);
            need(r.op("x").failed == null && (n == 0 || !Double.isNaN(says(r, 0))), "a tap (" + n + ")");
        }
    }

    /** a sound in some of the eight bands */
    static GraphRunCheck.Fake sound(final float... b) {
        return new GraphRunCheck.Fake() {
            @Override
            public float[] bands() {
                return b.length == 0 ? null : b;
            }
        };
    }

    static void spectrum() {
        String x = "node x spectrumalong 0 0\n";
        GraphRunCheck.Fake low = sound(1, 0, 0, 0, 0, 0, 0, 0), high = sound(0, 0, 0, 0, 0, 0, 0, 1), none = sound();
        AlcGraphRun r = along(x, "", level(90, 400));
        go(r, low, 50, 16);
        need(r.op("x").failed == null && r.lives() && near(says(r, 0), 1, 0.03) && r.op("b").marks.count() == 41 && says(r, 40) < 0.03, "only the lowest notes: the start moves, the end doesn't");
        go(r, high, 50, 16);
        need(says(r, 0) < 0.03 && near(says(r, 40), 1, 0.03), "only the highest: the end");
        r = along(x, "set x.way = down\n", level(90, 400));
        go(r, low, 50, 16);
        need(says(r, 0) < 0.03 && near(says(r, 40), 1, 0.03), "down: the other way round");
        r = along(x, "set x.way = there and back\n", level(90, 400));
        go(r, low, 50, 16);
        need(near(says(r, 0), 1, 0.03) && near(says(r, 40), 1, 0.03) && says(r, 20) < 0.03, "there and back: low at both ends");
        r = along(x, "set x.low = 50\n", level(90, 400));
        go(r, sound(1, 1, 1, 0.2f, 0.2f, 0.4f, 0.4f, 0.6f), 50, 16);
        need(near(says(r, 0), 0.2, 0.03) && near(says(r, 40), 0.6, 0.03), "From 50: only the upper half" + said(r));
        r = along(x, "", level(90, 400));
        go(r, sound(0, 1, 0, 1, 0, 1, 0, 1), 50, 16);
        double most = 0, step = 0;
        for (int i = 0; i < 41; i++) {
            most = Math.max(most, says(r, i));
            step = Math.max(step, i == 0 ? 0 : Math.abs(says(r, i) - says(r, i - 1)));
        }
        need(most <= 1.001 && step < 0.35, "smooth from one band to the next, never over the top: " + most + ", steps of " + step);
        go(r, none, 50, 16);
        need(says(r, 10) < 0.01, "silence: nothing");
        long t = r.op("b").times;
        go(r, none, 1000, 16);
        need(r.op("b").times == t && !r.changed(), "...and it rests");
        r = along(x, "set x.later = 1\nset x.way = there and back\n", level(90, 400));
        go(r, none, 1200, 16);
        go(r, low, 100, 16);
        need(near(says(r, 0), 1, 0.03) && says(r, 40) < 0.03, "Later: the far end hears it later" + said(r));
        go(r, low, 1000, 16);
        need(near(says(r, 40), 1, 0.03), "...but it does" + said(r));
        r = along(x, "", level(90, 400));
        r.advance(16, low, 100000, 0);
        r.layout(100000);
        need(say(r, 1, 1, 1), "Reaction 0 stills it" + said(r));
        for (int n = 0; n < 3; n++) {
            r = along(x, "set x.later = 1\n", level(n, 0));
            go(r, low, 50, 16);
            need(r.op("x").failed == null && (n == 0 || !Double.isNaN(says(r, 0))), "a tap (" + n + ")");
        }
    }

    public static void main(String[] args) {
        travel();
        spectrum();
        overshoot();
        weave();
        feedback();
        scatterThrow();
        rays();
        System.out.println(GraphRunCheck.fails == 0 ? "PLAY NODES OK" : "PLAY NODES FAILED");
        System.exit(GraphRunCheck.fails == 0 ? 0 : 1);
    }
}
