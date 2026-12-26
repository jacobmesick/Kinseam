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
        AlcGraphParts.Path[] p = run("node x overshoot 0 0\nnode r ribbon 0 0\nnode l layer 0 0\nwire pen.o -> x.a\nwire x.o -> r.a\nwire r.o -> l.a\nwire l.o -> out.1\n" + sets + more, k).op("x").paths;
        AlcGraphParts.Path[] all = new AlcGraphParts.Path[p.length];
        for (int i = 0; i < p.length; i++) {
            all[i] = whole(p[i], p[0], k);
        }
        return all;
    }

    /** a line with fewer points than the pen gave, at every one of the pen's points again (where they lie beside line 0) */
    static AlcGraphParts.Path whole(AlcGraphParts.Path p, AlcGraphParts.Path line, AlcGraphParts.Ink k) {
        if (p.kept == null) {
            return p;
        }
        float[] x = new float[k.n], y = new float[k.n];
        for (int j = 0; j < p.n; j++) {
            int a = p.kept[Math.max(0, j - 1)], b = p.kept[j], h = Math.max(0, j - 1);
            float wx = line.xs[j] - line.xs[h], wy = line.ys[j] - line.ys[h], l = wx * wx + wy * wy;
            for (int i = a; i <= b; i++) {
                float t = i == a || l <= 0 ? 0 : i == b ? 1 : Math.max(0, Math.min(1, ((k.xs[i] - line.xs[h]) * wx + (k.ys[i] - line.ys[h]) * wy) / l));
                x[i] = p.xs[h] + (p.xs[j] - p.xs[h]) * t;
                y[i] = p.ys[h] + (p.ys[j] - p.ys[h]) * t;
            }
        }
        return new AlcGraphParts.Path(k.n, x, y, null, new int[k.n], p.id);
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
            same &= near(p[0].xs[i], 50 + 400 * i / 89f, 0.01) && near(p[0].ys[i], 200, 0.01);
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

    // ---------------------------------------------------------------- nib

    static java.awt.geom.Area area(AlcGraphRun r) {
        java.awt.geom.Area a = new java.awt.geom.Area();
        for (int i = 0; i < r.op("x").marks.count(); i++) {
            GeneralPath p = new GeneralPath(GeneralPath.WIND_NON_ZERO);
            r.op("x").marks.draw(i, p);
            a.add(new java.awt.geom.Area(p));
        }
        return a;
    }

    /** once round, on whole pixels */
    static AlcGraphParts.Ink ring(int n, float radius, boolean whole) {
        AlcGraphParts.Ink k = level(n, 400);
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / (n - 1);
            k.xs[i] = 300 + (float) (radius * Math.cos(a));
            k.ys[i] = 200 + (float) (radius * Math.sin(a));
            if (whole) {
                k.xs[i] = Math.round(k.xs[i]);
                k.ys[i] = Math.round(k.ys[i]);
            }
        }
        return k;
    }

    static void nib() {
        String blade = "set x.width = 40\nset x.thickness = 0\n";
        Rectangle2D b = area(marks("nib", blade + "set x.angle = 0\n", "", level(90, 400))).getBounds2D();
        need(b.getHeight() < 1.01 && b.getHeight() > 0.2 && near(b.getWidth(), 440, 1), "a blade lying flat on a level line is a hairline " + b);
        b = area(marks("nib", blade + "set x.angle = 90\n", "", level(90, 400))).getBounds2D();
        need(near(b.getHeight(), 40, 0.5) && near(b.getWidth(), 400, 1.1), "...and upright as tall as Width " + b);
        need(area(marks("nib", blade + "set x.angle = 45\n", "", level(1, 0))).contains(60, 190) && !area(marks("nib", blade + "set x.angle = 45\n", "", level(1, 0))).contains(60, 210), "45 slants like a right hand's pen: up to the right");

        // the band is just what a tip swept along covers: tried against the tip itself at many places
        for (float thick : new float[]{0, 10, 60, 100}) {
            for (boolean whole : new boolean[]{false, true}) {
                AlcGraphParts.Ink k = ring(120, 90, whole);
                AlcGraphRun r = marks("nib", "set x.width = 40\nset x.thickness = " + thick + "\n", "", k);
                java.awt.geom.Area got = area(r);
                int out = 0, miss = 0, in = 0;
                double c = Math.sqrt(0.5), w = 20, h = Math.max(0.25, 20 * thick / 100);
                for (int x = 180; x < 420; x += 3) {
                    for (int y = 80; y < 320; y += 3) {
                        double best = 9;   // how deep in the tip the place is, at its deepest: below 1 is inside
                        for (int i = 0; i < 119; i++) {
                            for (double t = 0; t < 1; t += 0.2) {
                                double dx = x + 0.4 - k.xs[i] - (k.xs[i + 1] - k.xs[i]) * t, dy = y + 0.3 - k.ys[i] - (k.ys[i + 1] - k.ys[i]) * t;
                                best = Math.min(best, Math.hypot((dx * c - dy * c) / w, (dx * c + dy * c) / Math.max(1.5, h)));
                            }
                        }
                        boolean has = got.contains(x + 0.4, y + 0.3);
                        in += has ? 1 : 0;
                        miss += best < 0.85 && !has && thick > 5 ? 1 : 0;
                        out += best > 1.15 && has ? 1 : 0;
                    }
                }
                need(in > 100 && miss <= 1 && out <= in / 100, "Thickness " + thick + (whole ? ", whole pixels" : "") + ": all the tip covers and no more: " + in + " in, " + miss + " missed, " + out + " too many");
            }
        }
        AlcGraphRun r = marks("nib", "set x.width = 40\n", "node t alternate 0 0\nset t.every = 1\nset t.c1 = #ff0000\nset t.c2 = #0000ff\nwire t.o -> l.c\n", ring(120, 90, true));
        java.util.Set<Integer> colours = new java.util.HashSet<Integer>();
        for (AlcGraphRun.Piece q : r.shown()) {
            colours.add(q.colour.getRGB());
        }
        need(r.shown().size() == 2 && colours.size() == 2 && r.op("x").marks.count() >= 2 && r.op("x").marks.count() < 8, "a ring turns the paper over: two sides, two colours: " + r.shown().size() + ", " + r.op("x").marks.count());
        r = marks("nib", "set x.sides = one\n", "", ring(120, 90, true));
        need(r.op("x").marks.count() == 1, "Sides one: one mark a line");
        AlcGraphParts.Ink eight = level(200, 400);
        for (int i = 0; i < 200; i++) {
            double a = 2 * Math.PI * i / 199;
            eight.xs[i] = 300 + (float) (120 * Math.sin(a));
            eight.ys[i] = 200 + (float) (90 * Math.sin(2 * a));
        }
        r = marks("nib", "set x.width = 40\nset x.sides = one\n", "", eight);
        GeneralPath one = new GeneralPath(GeneralPath.WIND_NON_ZERO);
        r.op("x").marks.draw(0, one);
        need(one.contains(300.3, 200.2) && one.contains(303, 198), "no hole where one side crosses the other");
        r = marks("nib", "", "node m ramp 0 0\nset m.from = rainbow\nwire m.o -> l.c\n", level(200, 400));
        need(r.op("x").failed == null && r.op("l").failed == null && r.shown().size() > 3, "colours run along it: " + r.shown().size());
        r = marks("nib", "set x.width = 40\nset x.angle = 90\n", "node v src-pressure 0 0\nwire v.o -> x.width\n", GraphRunCheck.ink(90, 7));
        need(r.op("x").failed == null, "Pressure into Width");
        for (int n = 1; n < 3; n++) {
            b = area(marks("nib", "set x.width = 40\nset x.angle = 0\n", "", level(n, 0))).getBounds2D();
            need(near(b.getWidth(), 40, 0.5) && near(b.getHeight(), 4, 0.5), "a tap is the tip itself (" + n + ") " + b);
        }

        // turned with the pen
        String held = "set x.width = 40\nset x.thickness = 0\nset x.held = with the pen\n";
        AlcGraphParts.Ink k = level(90, 400);
        AlcGraphRun s = marks("nib", held, "", k);
        need(turns(s)[80] == turns(s)[0] && near(turns(s)[0], 45, 0.1), "a mouse doesn't lean: the tip stays at Angle");
        k.lean = new float[90];
        for (int i = 0; i < 90; i++) {
            k.lean[i] = (float) Math.toRadians((300 + i * 2) % 360);   // the pen rolls past north
            k.tilt[i] = 0.6f;
        }
        float[] t = turns(marks("nib", held, "", k));
        double jump = 0;
        for (int i = 1; i < 90; i++) {
            jump = Math.max(jump, Math.abs(t[i] - t[i - 1]));
        }
        need(jump < 6 && near(Math.abs(t[89] - t[0]), 178, 12), "rolled past north it turns along, no spin: " + t[0] + " to " + t[89] + ", steps of " + jump);
        Arrays.fill(k.lean, (float) Math.toRadians(135));
        need(near(turns(marks("nib", held, "", k))[50], 45, 1), "held as a right hand holds it, Angle is Angle: " + turns(marks("nib", held, "", k))[50]);
        Arrays.fill(k.lean, (float) Math.toRadians(180));
        need(near(turns(marks("nib", held, "", k))[50], 0, 1), "rolled an eighth clockwise, so is the tip: " + turns(marks("nib", held, "", k))[50]);
        java.util.Random rnd = new java.util.Random(1);
        for (int i = 0; i < 90; i++) {
            k.lean[i] = i % 7 == 0 ? Float.NaN : (float) (rnd.nextDouble() * 6.28);
            k.tilt[i] = 0.01f;
        }
        t = turns(marks("nib", held, "", k));
        jump = 0;
        for (int i = 1; i < 90; i++) {
            jump = Math.max(jump, Math.abs(t[i] - t[i - 1]));
        }
        need(jump < 6, "a pen standing straight up doesn't make it shake: " + jump);
    }

    /** the tip's angle at each point of the first line, degrees */
    static float[] turns(AlcGraphRun r) {
        return ((AlcGraphPaint.Nib) r.op("x")).angles(r.op("x").pathsIn()[0]);
    }

    // ---------------------------------------------------------------- spray

    static AlcGraphRun spray(String sets, String more, AlcGraphParts.Ink k) {
        return run("node x spray 0 0\nnode d dots 0 0\nset d.size = 2\nnode l layer 0 0\n" + sets + "wire pen.o -> x.a\nwire x.o -> d.a\nwire d.o -> l.a\nwire l.o -> out.1\n" + more, k);
    }

    static double off(AlcGraphParts.Ink k, float x, float y) {
        double d = 1e9;
        for (int i = 1; i < k.n; i++) {
            d = Math.min(d, java.awt.geom.Line2D.ptSegDist(k.xs[i - 1], k.ys[i - 1], k.xs[i], k.ys[i], x, y));
        }
        return d;
    }

    static java.util.Set<String> places(AlcGraphParts.Points p) {
        java.util.Set<String> s = new java.util.HashSet<String>();
        for (int i = 0; i < p.n; i++) {
            s.add(p.xs[i] + "," + p.ys[i]);
        }
        return s;
    }

    static AlcGraphParts.Ink first(AlcGraphParts.Ink k, int n) {
        k.n = n;
        return k;
    }

    static void sprays() {
        String s = "set x.radius = 24\nset x.density = 40\nset x.soft = 0\n";
        AlcGraphParts.Points p = spray(s, "", level(200, 400)).op("x").points;
        double far = 0, near = 0;
        boolean out = true;
        for (int i = 0; i < p.n; i++) {
            double d = off(level(200, 400), p.xs[i], p.ys[i]);
            far = Math.max(far, d);
            near += d < 12 ? 1 : 0;
            out &= p.angle[i] == p.angle[i];
        }
        need(p.n > 120 && p.n < 210 && out, "40 to every 100 px: " + p.n + " on 400");
        need(far <= 24.01 && far > 20, "none further out than Radius: " + far);
        AlcGraphParts.Points q = spray("set x.radius = 24\nset x.density = 40\nset x.soft = 100\n", "", level(200, 400)).op("x").points;
        double soft = 0;
        for (int i = 0; i < q.n; i++) {
            soft += off(level(200, 400), q.xs[i], q.ys[i]) < 12 ? 1 : 0;
        }
        need(q.n == p.n && soft / q.n > 1.2 * near / p.n, "Soft edge draws them to the middle: " + near / p.n + ", " + soft / q.n);

        for (String kind : new String[]{"loose", "sunflower", "rings"}) {
            String t = s + "set x.pattern = " + kind + "\n";
            AlcGraphParts.Points a = spray(t, "", first(GraphRunCheck.ink(200, 7), 100)).op("x").points, all = spray(t, "", GraphRunCheck.ink(200, 7)).op("x").points;
            int kept = 0;
            for (int i = 0; i < a.n; i++) {
                boolean there = false;
                for (int j = 0; j < all.n && !there; j++) {
                    there = a.id[i] == all.id[j] && near(a.xs[i], all.xs[j], 0.01) && near(a.ys[i], all.ys[j], 0.01);
                }
                kept += there ? 1 : 0;
            }
            need(a.n > 30 && kept == a.n && all.n > a.n * 1.5, kind + ": they stay where they are as you draw on: " + kept + " of " + a.n + ", then " + all.n);
            for (int n = 1; n < 3; n++) {
                p = spray(t, "", level(n, 0)).op("x").points;
                need(p.n > 3 && !Float.isNaN(p.xs[0]) && !Float.isNaN(p.angle[0]), kind + ": a tap is a puff (" + n + "): " + p.n);
            }
            // paint builds up where the pen waits
            int[] c = new int[5];
            for (int i = 0; i < 5; i++) {
                AlcGraphParts.Ink k = level(100, 200);
                k.held = k.ts[99] + new int[]{0, 2000, 4200, 9000, 2000}[i];
                c[i] = spray(t + (i == 4 ? "set x.builds = 0\n" : "set x.builds = 50\n"), "", k).op("x").points.n;
            }
            need(c[1] > c[0] + 25 && c[2] > c[1] && c[3] == c[2] && c[4] == c[0], kind + ": builds up while you hold still, for 4 seconds: " + Arrays.toString(c));
        }
        AlcGraphParts.Ink k = level(100, 200);
        k.held = k.ts[99] + 3000;
        p = spray(s, "", k).op("x").points;
        int[] four = new int[4];
        for (int i = 0; i < p.n; i++) {
            if (Math.hypot(p.xs[i] - 250, p.ys[i] - 200) < 24.1 && p.xs[i] > 226) {
                four[(p.xs[i] > 250 ? 1 : 0) + (p.ys[i] > 200 ? 2 : 0)]++;
            }
        }
        need(four[0] > 15 && four[1] > 15 && four[2] > 15 && four[3] > 15, "...all round the pen: " + Arrays.toString(four));

        // while the pen waits, it is worked out again; once lifted, it rests
        k = level(100, 200);
        AlcGraphRun r = GraphRunCheck.run("node x spray 0 0\nnode d dots 0 0\nnode l layer 0 0\nwire pen.o -> x.a\nwire x.o -> d.a\nwire d.o -> l.a\nwire l.o -> out.1\n", k, new AlcGraphPins());
        k.down = true;
        k.born = Math.round(clock) - 1600;
        GraphRunCheck.Fake m = new GraphRunCheck.Fake();
        go(r, m, 16, 16);
        int c0 = r.op("x").points.n;
        boolean grew = false;
        for (int i = 0; i < 60; i++) {
            go(r, m, 16, 16);
            grew |= r.grew();
        }
        need(r.op("x").points.n > c0 + 15 && grew, "it goes on while the pen waits: " + c0 + ", " + r.op("x").points.n);
        k.down = false;
        go(r, m, 16, 16);
        long t = r.op("x").times;
        go(r, m, 500, 16);
        need(r.op("x").times == t && !r.changed() && !r.lives(), "...and rests when it lifts");

        r = spray("set x.density = 400\nset x.radius = 60\n", "", level(4000, 5000 * new AlcGraphRun(AlcGraph.read("nodebrush = 1\nnode out brush 0 0\n"), level(2, 9), new AlcGraphPins()).longest));
        p = r.op("x").points;
        int[] tenth = new int[10];
        for (int i = 0; i < p.n; i++) {
            tenth[Math.min(9, (int) (p.u[i] * 10))]++;
        }
        boolean even = true;
        for (int i : tenth) {
            even &= i > 0.07 * p.n && i < 0.13 * p.n;
        }
        need(p.n <= AlcGraphPaint.MAX_DROPS * r.longest && p.n > 0.85 * AlcGraphPaint.MAX_DROPS * r.longest && even && r.op("x").trimmed > 0, "20,000 wanted: at its limit, evenly thinned: " + p.n + " " + Arrays.toString(tenth));

        // one head at a time
        String flower = "set x.radius = 40\nset x.density = 100\nset x.soft = 0\nset x.builds = 0\n";
        p = spray(flower + "set x.pattern = sunflower\n", "", level(1, 0)).op("x").points;
        double least = 1e9;
        for (int i = 0; i < p.n; i++) {
            for (int j = 0; j < i; j++) {
                least = Math.min(least, Math.hypot(p.xs[i] - p.xs[j], p.ys[i] - p.ys[j]));
            }
        }
        need(p.n == 80 && least > 0.5 * Math.sqrt(Math.PI * 1600 / 80), "a sunflower's seeds keep their distance: " + p.n + ", " + least);
        p = spray(flower + "set x.pattern = rings\n", "", level(1, 0)).op("x").points;
        java.util.Set<Long> rings = new java.util.TreeSet<Long>();
        for (int i = 0; i < p.n; i++) {
            rings.add(Math.round(Math.hypot(p.xs[i] - 50, p.ys[i] - 200) * 10));
        }
        need(p.n > 50 && rings.size() > 2 && rings.size() < 8, "rings are rings: " + p.n + " on " + rings);
        // a beat never moves them about
        for (String kind : new String[]{"loose", "sunflower", "rings"}) {
            java.util.Set<String> lo = places(spray("set x.pattern = " + kind + "\nset x.density = 80\n", "node g number 0 0\nset g.v = 0.4\nwire g.o -> x.density\n", level(200, 400)).op("x").points),
                    hi = places(spray("set x.pattern = " + kind + "\nset x.density = 80\n", "node g number 0 0\nset g.v = 0.9\nwire g.o -> x.density\n", level(200, 400)).op("x").points);
            need(lo.size() > 30 && hi.size() > lo.size() * 1.5 && hi.containsAll(lo), kind + ": more Density adds, and moves none: " + lo.size() + ", " + hi.size());
        }
        k = level(4000, 5000);
        long best = Long.MAX_VALUE;
        for (int i = 0; i < 8; i++) {
            best = Math.min(best, spray("set x.density = 400\n", "", k).op("x").ns);
        }
        need(best < 12e6, "a full stroke in " + best / 1e6 + " ms");
    }

    // ---------------------------------------------------------------- orbit

    static AlcGraphParts.Path orbit(String sets, AlcGraphParts.Ink k) {
        return run("node x orbit 0 0\nnode b ribbon 0 0\nnode l layer 0 0\n" + sets + "wire pen.o -> x.a\nwire x.o -> b.a\nwire b.o -> l.a\nwire l.o -> out.1\n", k).op("x").paths[0];
    }

    static void orbits() {
        AlcGraphParts.Ink k = level(90, 400);
        String s = "set x.radius = 24\nset x.turn = 40\nset x.arm = 50\nset x.gear = 3\n";
        AlcGraphParts.Path p = orbit(s, k);
        double far = 0, bend = 0;
        int over = 0;
        for (int i = 0; i < p.n; i++) {
            far = Math.max(far, off(k, p.xs[i], p.ys[i]));
            if (i > 0) {
                over += Math.abs(p.xs[i] - p.xs[i - 1]) > 0 && (p.ys[i] - 200) * (p.ys[i - 1] - 200) < 0 ? 1 : 0;
            }
        }
        need(far <= 36.01 && far > 30, "never further than Radius and the second arm: " + far);
        need(over >= 20 && over <= 80 && p.n < 1500, "round and round, ten times: crosses the line " + over + " times, " + p.n + " points");
        for (double x = 0; x <= 400; x += 0.25) {   // the true curve, everywhere
            double w = 2 * Math.PI * x / 40, cx = 50 + x + 24 * (Math.cos(w) + 0.5 * Math.cos(3 * w)), cy = 200 + 24 * (Math.sin(w) - 0.5 * Math.sin(3 * w)), d = 1e9;
            for (int i = 1; i < p.n; i++) {
                d = Math.min(d, java.awt.geom.Line2D.ptSegDist(p.xs[i - 1], p.ys[i - 1], p.xs[i], p.ys[i], cx, cy));
            }
            bend = Math.max(bend, d);
        }
        need(bend < 0.6, "smooth: never further than this from the true curve, px: " + bend);
        p = orbit("set x.radius = 24\nset x.arm = 0\nset x.start = 90\n", k);
        need(near(p.xs[0], 50, 0.01) && near(p.ys[0], 224, 0.01), "Start turns the gear: " + p.xs[0] + ", " + p.ys[0]);
        k = GraphRunCheck.ink(90, 7);
        p = orbit("node z number 0 0\nset z.v = 0\nwire z.o -> x.radius\n", k);
        far = 0;
        for (int i = 0; i < p.n; i++) {
            far = Math.max(far, off(k, p.xs[i], p.ys[i]));
        }
        need(far < 1.5, "Radius down to nothing is the line itself: " + far);
        AlcGraphParts.Path a = orbit(s, first(GraphRunCheck.ink(200, 7), 100)), all = orbit(s, GraphRunCheck.ink(200, 7));
        int same = 0;
        for (int i = 0; i < a.n - 2; i++) {
            same += near(a.xs[i], all.xs[i], 0.02) && near(a.ys[i], all.ys[i], 0.02) ? 1 : 0;
        }
        need(same == a.n - 2, "what is drawn stays as you draw on: " + same + " of " + a.n);
        for (int n = 1; n < 3; n++) {
            p = orbit(s, level(n, 0));
            need(p.n > 10 && !Float.isNaN(p.xs[0]) && p.len > 50 && near(p.xs[0], p.xs[p.n - 1], 0.5), "a tap is once round (" + n + "): " + p.n);
        }
        AlcGraphRun r = run("node m mirror 0 0\nset m.copies = 11\nnode x orbit 0 0\nset x.turn = 4\nset x.radius = 200\nset x.gear = 9\nnode b ribbon 0 0\nnode l layer 0 0\nwire pen.o -> m.a\nwire m.o -> x.a\nwire x.o -> b.a\nwire b.o -> l.a\nwire l.o -> out.1\n", level(4000, 9000));
        long n = 0;
        for (AlcGraphParts.Path q : r.op("x").paths) {
            n += q.n;
        }
        need(n <= AlcGraphRun.MAX_POINTS * r.longest && r.op("x").paths.length == 12 && r.op("x").trimmed > 0 && near(r.op("x").paths[0].u[r.op("x").paths[0].n - 1], 1, 0.001), "twelve wild ones stay within the limit, all of them there: " + n);
    }

    // ---------------------------------------------------------------- drips

    static final String DRIP = "node x drips 0 0\nset x.length = 90\nset x.amount = 40\nset x.runs = 1.5\nnode b ribbon 0 0\nnode l layer 0 0\nnode d dots 0 0\nnode l2 layer 0 0\n"
            + "wire pen.o -> x.a\nwire x.o -> b.a\nwire b.o -> l.a\nwire l.o -> out.1\nwire x.t -> d.a\nwire d.o -> l2.a\nwire l2.o -> out.2\n";

    /** level, 1 px a ms, but for the 40 px in the middle: a second and a half */
    static AlcGraphParts.Ink slows(int n, boolean slow) {
        AlcGraphParts.Ink k = level(n, 800);
        float t = 0;
        for (int i = 0; i < n; i++) {
            t += i == 0 ? 0 : (k.xs[i] - k.xs[i - 1]) * (slow && k.xs[i] > 430 && k.xs[i] < 470 ? 37 : 1);
            k.ts[i] = t;
        }
        k.held = t;
        return k;
    }

    /** it was born so many ms ago */
    static AlcGraphRun drip(String sets, AlcGraphParts.Ink k, double age) {
        AlcGraphRun r = GraphRunCheck.run(DRIP + sets, k, new AlcGraphPins());
        k.born = Math.round(clock) - Math.round(age);
        go(r, new GraphRunCheck.Fake(), 16, 16);
        need(r.op("x").failed == null, "drips work " + r.op("x").failed);
        return r;
    }

    static float down(AlcGraphRun r) {
        float d = 0;
        for (AlcGraphParts.Path p : r.op("x").paths) {
            d += p.len;
        }
        return d;
    }

    static void drips() {
        AlcGraphRun r = drip("", slows(200, true), 60000);
        AlcGraphParts.Path[] l = r.op("x").paths;
        int there = 0;
        boolean straight = true, fit = true;
        for (AlcGraphParts.Path p : l) {
            there += p.xs[0] > 415 && p.xs[0] < 485 ? 1 : 0;
            straight &= near(p.ys[0], 200, 0.1);
            straight &= near(p.xs[0], p.xs[p.n - 1], 0.01) && p.ys[p.n - 1] > 205;
            fit &= p.len <= 90.01;
        }
        need(l.length >= 4 && l.length <= 20 && there >= 2 && there > 5 * (l.length - there) * 40 / 760 && straight && fit, "where the pen was slow it drips, straight down, no longer than Length: " + l.length);
        int quick = drip("", slows(200, false), 60000).op("x").paths.length;
        need(quick > 0 && quick <= 9, "a quick line only here and there: " + quick);
        need(drip("set x.amount = 0\n", slows(200, true), 60000).op("x").paths.length == 0, "Amount 0: none");
        need(drip("set x.amount = 100\n", slows(200, true), 60000).op("x").paths.length > l.length, "...and more of it, more");
        AlcGraphParts.Points t = r.op("x").points;
        boolean tips = t.n == l.length;
        for (int i = 0; i < t.n && tips; i++) {
            tips = near(t.xs[i], l[i].xs[l[i].n - 1], 0.01) && near(t.ys[i], l[i].ys[l[i].n - 1], 0.01) && near(t.angle[i], Math.PI / 2, 0.01);
        }
        need(tips, "a tip at the end of each");

        // it runs, then rests
        AlcGraphParts.Ink k = slows(200, true);
        r = drip("", k, 1200);
        float half = down(r);
        GraphRunCheck.Fake m = new GraphRunCheck.Fake();
        go(r, m, 300, 16);
        float more = down(r);
        go(r, m, 3000, 16);
        float full = down(r);
        need(half < more && more < full && half < 0.8f * full && near(full, down(drip("", slows(200, true), 60000)), 0.5), "it runs down for a while: " + half + ", " + more + ", " + full);
        long made = r.op("x").times;
        go(r, m, 1000, 16);
        need(r.op("x").times == made && !r.changed(), "...and then costs nothing");

        // drawing on leaves the old ones be; waiting makes more
        AlcGraphParts.Ink part = first(slows(200, true), 140);
        part.held = part.ts[139];
        AlcGraphParts.Path[] was = drip("", part, 60000).op("x").paths;
        boolean kept = was.length >= 2 && was.length <= l.length;
        for (int i = 0; i < was.length && kept; i++) {
            kept = near(was[i].xs[0], l[i].xs[0], 0.01) && near(was[i].len, l[i].len, 0.01) && was[i].id == l[i].id;
        }
        need(kept, "they stay as you draw on: " + was.length);
        k = slows(200, false);
        k.held = k.ts[199] + 3000;
        need(drip("set x.amount = 100\n", k, 60000).op("x").paths.length > 1, "holding the pen still drips too");
        for (int n = 1; n < 3; n++) {
            k = level(n, 0);
            k.held = 3000;
            l = drip("set x.amount = 100\n", k, 60000).op("x").paths;
            need(l.length > 0 && !Float.isNaN(l[0].xs[0]), "a long press runs (" + n + "): " + l.length);
        }
        k = level(4000, 40000);
        for (int i = 0; i < 4000; i++) {
            k.ts[i] = i * 400;
        }
        k.held = k.ts[3999];
        r = drip("set x.amount = 100\n", k, 9e6);
        l = r.op("x").paths;
        int late = 0;
        for (AlcGraphParts.Path p : l) {
            late += p.xs[0] > 20050 ? 1 : 0;
        }
        need(l.length <= AlcGraphPaint.MAX_DRIPS * r.longest && l.length > 0.6 * AlcGraphPaint.MAX_DRIPS * r.longest && near(late, l.length / 2.0, l.length * 0.12) && r.op("x").trimmed > 0, "a wall of drips stops at the limit, evenly: " + l.length + ", " + late);
    }

    // ---------------------------------------------------------------- more with less

    static double inked(AlcGraphRun r) {
        double sum = 0;
        java.awt.geom.Area a = new java.awt.geom.Area();
        for (int i = 0; i < r.op("m").marks.count(); i++) {
            GeneralPath p = new GeneralPath(GeneralPath.WIND_NON_ZERO);
            r.op("m").marks.draw(i, p);
            Rectangle2D b = p.getBounds2D();
            java.awt.geom.PathIterator it = p.getPathIterator(null, 0.05);
            double x = 0, y = 0, sx = 0, sy = 0, s = 0;
            for (double[] c = new double[6]; !it.isDone(); it.next()) {
                if (it.currentSegment(c) == java.awt.geom.PathIterator.SEG_MOVETO) {
                    sx = c[0];
                    sy = c[1];
                } else {
                    c = it.currentSegment(c) == java.awt.geom.PathIterator.SEG_CLOSE ? new double[]{sx, sy, 0, 0, 0, 0} : c;
                    s += x * c[1] - y * c[0];
                }
                x = c[0];
                y = c[1];
            }
            sum += Math.abs(s) / 2;
        }
        return sum;
    }

    static void detail() {
        String[][] all = {{"rays", "node m rays 0 0\nset m.spacing = 6\nwire pen.o -> m.a\n"},
            {"weave", "node o overshoot 0 0\nset o.copies = 1\nset o.throw = 200\nset o.sideways = 60\nnode m weave 0 0\nset m.spacing = 6\nwire pen.o -> o.a\nwire o.o -> m.a\n"},
            {"weave, near", "node m weave 0 0\nset m.join = near\nset m.spacing = 6\nwire pen.o -> m.a\n"},
            {"overshoot", "node x overshoot 0 0\nset x.copies = 16\nset x.throw = 200\nnode m ribbon 0 0\nset m.width = 2\nwire pen.o -> x.a\nwire x.o -> m.a\n"},
            {"spray", "node x spray 0 0\nset x.density = 200\nnode m dots 0 0\nset m.size = 5\nwire pen.o -> x.a\nwire x.o -> m.a\n"},
            {"sunflower", "node x spray 0 0\nset x.density = 200\nset x.pattern = sunflower\nnode m dots 0 0\nset m.size = 5\nwire pen.o -> x.a\nwire x.o -> m.a\n"}};
        for (String[] c : all) {
            String at = c[1].contains("node x") ? "x" : "m", rest = c[1] + "node l layer 0 0\nwire m.o -> l.a\nwire l.o -> out.1\n";
            AlcGraphRun[] r = new AlcGraphRun[3];
            for (int i = 0; i < 3; i++) {
                r[i] = GraphRunCheck.run(rest + (i == 0 ? "" : "set " + at + ".detail = " + (i == 1 ? 100 : 50) + "\n"), GraphRunCheck.ink(200, 7), new AlcGraphPins());
                GraphRunCheck.frame(r[i], new GraphRunCheck.Fake(), 100);
                need(r[i].op(at).failed == null && r[i].op("m").failed == null, c[0] + " works " + r[i].op(at).failed);
            }
            int full = r[1].op("m").marks.count(), half = r[2].op("m").marks.count();
            need(r[0].op("m").marks.count() == full && near(inked(r[0]), inked(r[1]), 0.01), c[0] + ": Detail 100 is all of it: " + full);
            need(near(half, full / 2.0, Math.max(1.6, full * 0.06)), c[0] + ": Detail 50 is half as many: " + half + " of " + full);
            need(near(inked(r[2]) / inked(r[1]), 1, 0.15), c[0] + ": ...with as much ink: " + inked(r[2]) / inked(r[1]));
        }
        // turning it never moves one
        AlcGraphRun few = marks("rays", "set x.detail = 30\nset x.spacing = 8\n", "", level(90, 400));
        int n = few.op("x").marks.count();
        boolean even = n > 10;
        for (int i = 0; i < n; i++) {
            double x = box(few, i).getCenterX(), step = (x - 50) / 8;
            even &= near(step, Math.round(step), 0.01) && (i == 0 || x - box(few, i - 1).getCenterX() < 8 * 5);
        }
        need(even, "what is left of the rays stands where it stood, evenly: " + n);
    }

    /** copies need fewer points than a pen gives, and look the same */
    static void fewer() {
        AlcGraphParts.Ink k = GraphRunCheck.ink(400, 7);
        AlcGraphRun r = run("node x overshoot 0 0\nset x.throw = 200\nset x.copies = 8\nnode b ribbon 0 0\nnode l layer 0 0\nwire pen.o -> x.a\nwire x.o -> b.a\nwire b.o -> l.a\nwire l.o -> out.1\n", k);
        AlcGraphParts.Path[] p = r.op("x").paths;
        need(p.length == 9 && p[8].n < 160 && p[0].n == p[8].n, "a third of the points or fewer: " + p[8].n + " of 400");
        double most = 0;
        for (int i = 0; i < 400; i++) {
            double d = 1e9;
            for (int j = 1; j < p[0].n; j++) {
                d = Math.min(d, java.awt.geom.Line2D.ptSegDist(p[0].xs[j - 1], p[0].ys[j - 1], p[0].xs[j], p[0].ys[j], k.xs[i], k.ys[i]));
            }
            most = Math.max(most, d);
        }
        need(most < 0.5, "...and never half a pixel off: " + most);
        AlcGraphRun bent = run("node x overshoot 0 0\nset x.throw = 200\nset x.copies = 2\nnode w wave 0 0\nset w.wavelength = 10\nnode b ribbon 0 0\nnode l layer 0 0\nwire pen.o -> x.a\nwire x.o -> w.a\nwire w.o -> b.a\nwire b.o -> l.a\nwire l.o -> out.1\n", k);
        need(bent.op("w").paths.length == 3 && bent.op("w").paths[2].n == 400, "a node that bends the copies gets every point to bend: " + bent.op("w").paths[2].n);
        // sewn to the line it came from, still place to place
        r = run("node o overshoot 0 0\nset o.throw = 200\nset o.copies = 1\nnode x weave 0 0\nset x.spacing = 10\nnode l layer 0 0\nwire pen.o -> o.a\nwire pen.o -> x.a\nwire o.o -> x.b\nwire x.o -> l.a\nwire l.o -> out.1\n", k);
        AlcGraphRun s = run("node o overshoot 0 0\nset o.throw = 200\nset o.copies = 1\nnode x weave 0 0\nset x.spacing = 10\nnode l layer 0 0\nwire pen.o -> o.a\nwire o.o -> x.a\nwire x.o -> l.a\nwire l.o -> out.1\n", k);
        double off = 0;
        int n = Math.min(r.op("x").marks.count(), s.op("x").marks.count());
        for (int i = 0; i < n; i++) {
            Rectangle2D b1 = box(r, i), b2 = box(s, i);
            off = Math.max(off, Math.abs(b1.getCenterX() - b2.getCenterX()) + Math.abs(b1.getCenterY() - b2.getCenterY()));
        }
        need(n > 40 && Math.abs(r.op("x").marks.count() - s.op("x").marks.count()) < 2 && off < 3, "sewn from the line or from its copies, the same threads: " + n + ", " + off);
    }

    // ---------------------------------------------------------------- whatever comes in

    static AlcGraphParts.Ink odd(String what) {
        AlcGraphParts.Ink k = level("tap".equals(what) ? 1 : "still".equals(what) ? 40 : "long".equals(what) ? 8000 : 200, 400);
        for (int i = 0; i < k.n; i++) {
            double a = 2 * Math.PI * i / Math.max(1, k.n - 1);
            if ("tap".equals(what) || "still".equals(what)) {
                k.xs[i] = 200;
                k.ys[i] = 200;
            } else if ("long".equals(what)) {
                k.xs[i] = 400 + 300 * (float) Math.sin(i * 0.013);
                k.ys[i] = 300 + 250 * (float) Math.cos(i * 0.017);
            } else {
                k.xs[i] = 300 + 100 * (float) Math.cos(a);
                k.ys[i] = 200 + 100 * (float) Math.sin(a);
            }
            if ("mouse".equals(what)) {
                k.ps[i] = -1;
                k.tilt[i] = 0;
            }
        }
        if ("mouse".equals(what)) {
            k.lean = null;
        }
        if ("closed".equals(what)) {
            k.region = AlcAreaFill.loop(k.xs, k.ys, k.n, 5);
        } else if ("holes".equals(what)) {
            k.region = ring();
            k.tapped = true;
        }
        return k;
    }

    static java.awt.geom.Area ring() {
        java.awt.geom.Area a = new java.awt.geom.Area(new java.awt.geom.Ellipse2D.Float(200, 100, 200, 200));
        a.subtract(new java.awt.geom.Area(new java.awt.geom.Ellipse2D.Float(250, 150, 100, 100)));
        return a;
    }

    static void anything() {
        String fill = "set pen.fill = " + AlcNodes.TAP + "\n", out = "node l layer 0 0\nwire l.o -> out.1\n", rib = "node r ribbon 0 0\nwire x.o -> r.a\nwire r.o -> l.a\n", dot = "node r dots 0 0\nwire x.o -> r.a\nwire r.o -> l.a\n";
        String[][] all = {{"nib", "wire x.o -> l.a\n"}, {"rays", "wire x.o -> l.a\n"}, {"weave", "wire x.o -> l.a\n"}, {"weave", "wire x.o -> l.a\nset x.join = near\n"}, {"weave", "wire x.o -> l.a\nset x.join = times\n"},
            {"spray", dot}, {"spray", dot + "set x.pattern = sunflower\n"}, {"spray", dot + "set x.pattern = rings\n"}, {"overshoot", rib}, {"orbit", rib}, {"drips", rib}};
        String[][] in = {{"", "wire pen.o -> x.a\n"}, {", after Rows", "node w rows 0 0\nset w.copies = 5\nwire pen.o -> w.a\nwire w.o -> x.a\n"},
            {", after Overshoot", "node w overshoot 0 0\nwire pen.o -> w.a\nwire w.o -> x.a\n"}, {", after Orbit", "node w orbit 0 0\nwire pen.o -> w.a\nwire w.o -> x.a\n"}, {", after Drips", "node w drips 0 0\nwire pen.o -> w.a\nwire w.o -> x.a\n"}};
        for (String ink : new String[]{"tap", "still", "mouse", "long", "closed", "holes"}) {
            String bad = "";
            double slow = 0;
            for (String[] c : all) {
                for (String[] w : in) {
                    AlcGraphParts.Ink k = odd(ink);
                    AlcGraphRun r = GraphRunCheck.run("node x " + c[0] + " 0 0\n" + w[1] + out + c[1] + ("closed".equals(ink) || "holes".equals(ink) ? fill : ""), k, new AlcGraphPins());
                    String name = c[0] + (c[1].contains("set x") ? " " + c[1].substring(c[1].indexOf("= ") + 2).trim() : "") + w[0];
                    long pts = 0, t0 = System.nanoTime();
                    double wide = 0;
                    for (int f = 0; f < 3; f++) {
                        GraphRunCheck.frame(r, new GraphRunCheck.Fake(), 16);
                    }
                    slow = Math.max(slow, (System.nanoTime() - t0) / 3e6);
                    for (String id : new String[]{"x", "w", "r"}) {
                        bad += r.op(id) != null && r.op(id).failed != null ? name + ": " + r.op(id).failed + "; " : "";
                    }
                    for (AlcGraphRun.Piece p : r.shown()) {
                        Rectangle2D b = p.path.getBounds2D();
                        wide = Math.max(wide, Math.abs(b.getX()) + Math.abs(b.getY()) + b.getWidth() + b.getHeight());
                        for (java.awt.geom.PathIterator it = p.path.getPathIterator(null); !it.isDone(); it.next()) {
                            pts++;
                        }
                    }
                    bad += Double.isNaN(wide) || wide > 20000 ? name + " reaches " + wide + "; " : "";
                    bad += pts > 1200000 ? name + " has " + pts + " points; " : "";
                    bad += pts == 0 && w[0].isEmpty() && !"tap".equals(ink) && !"still".equals(ink) && !"drips".equals(c[0]) ? name + " draws nothing; " : "";
                }
            }
            need(bad.isEmpty(), ink + ": every new node, first and after another, copes (slowest " + (int) slow + " ms) " + bad);
        }
        AlcGraphRun r = GraphRunCheck.run("node x overshoot 0 0\nset x.copies = 1\nnode r shape 0 0\nwire pen.o -> x.a\nwire x.o -> r.a\nwire r.o -> l.a\n" + out + fill, odd("holes"), new AlcGraphPins());
        GraphRunCheck.frame(r, new GraphRunCheck.Fake(), 16);
        need(r.op("x").paths[0].area != null, "Overshoot leaves the holes in a filled area");
        // two lines, each with its own points left out
        String s = "node a overshoot 0 0\nset a.copies = 1\nset a.throw = 60\nset a.sideways = -90\nnode b overshoot 0 0\nset b.copies = 1\nset b.throw = 200\nset b.sideways = 60\nnode x weave 0 0\nset x.spacing = 10\nwire pen.o -> a.a\nwire pen.o -> b.a\nwire a.o -> x.a\nwire b.o -> x.b\nwire x.o -> l.a\n" + out;
        AlcGraphParts.Ink k = level(300, 400);
        for (int i = 0; i < 300; i++) {
            k.sp[i] = i < 150 ? 0.1f : 0.9f;
            k.xs[i] = 50 + (i < 150 ? i * 0.5f : 75 + (i - 150) * 3);
            k.ys[i] = 200 + 30 * (float) Math.sin(i * 0.05);
        }
        r = run(s, k);
        AlcGraphParts.Path[] a = r.op("a").paths, b = r.op("b").paths;
        AlcGraphPlay.Threads t = (AlcGraphPlay.Threads) r.op("x").marks;
        double worst = 0;
        AlcGraphParts.Path b0 = whole(b[0], b[0], k), b1 = whole(b[1], b[0], k);
        for (int i = 0; i < t.count(); i++) {
            float[] e = t.ends(i);
            // the pen's point it starts at, if it starts on the line itself, and where that point is on the other
            int at = -1;
            for (int j = 0; j < 300; j++) {
                at = Math.hypot(k.xs[j] - e[0], k.ys[j] - e[1]) < 0.6 ? j : at;
            }
            if (at >= 0) {
                worst = Math.max(worst, Math.min(Math.hypot(b0.xs[at] - e[2], b0.ys[at] - e[3]), Math.hypot(b1.xs[at] - e[2], b1.ys[at] - e[3])));
            }
        }
        need(r.op("pen").paths[0].n == 300, "the pen's own line keeps all its points for the other nodes: " + r.op("pen").paths[0].n);
        need(t.count() > 20 && worst < 8, "two thinned lines are still sewn place to place: " + worst + " px off (" + a[0].n + " and " + b[0].n + " points)");
    }

    public static void main(String[] args) {
        anything();
        detail();
        fewer();
        orbits();
        drips();
        nib();
        sprays();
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
