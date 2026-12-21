package org.alchemy.core;

import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;

/** Follow shape gradient: true insets of a region, cut into rings from the edge to the middle. */
public class FollowShapeCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static double size(Area a) {
        return a == null ? 0 : AlcAreaFill.size(a);
    }

    static double size(GeneralPath g) {
        return g == null ? 0 : AlcAreaFill.size(new Area(g));
    }

    public static void main(String[] args) {
        Area circle = new Area(new Ellipse2D.Float(0, 0, 200, 200));
        float d = AlcAreaFill.depth(circle);
        need(Math.abs(d - 100) < 2, "a circle of radius 100 is 100 deep: " + d);
        Rectangle2D b = AlcAreaFill.inset(circle, 40).getBounds2D();
        need(Math.abs(b.getWidth() - 120) < 2 && Math.abs(b.getCenterX() - 100) < 1, "inset 40 leaves a circle 120 across: " + b.getWidth());
        need(AlcAreaFill.inset(circle, 120).isEmpty(), "inset past the middle is empty");
        need(AlcAreaFill.inset(circle, 0) != circle && size(AlcAreaFill.inset(circle, 0)) == size(circle), "inset 0 is a copy");

        GeneralPath[] r = AlcAreaFill.rings(circle, 4, 0);
        need(r.length == 4, "4 rings");
        double ring0 = Math.PI * (100 * 100 - 75 * 75), core = Math.PI * 25 * 25;
        need(Math.abs(size(r[0]) - ring0) / ring0 < 0.03, "the outer ring is the band 100..75: " + size(r[0]) + " vs " + ring0);
        need(Math.abs(size(r[3]) - core) / core < 0.06, "the last ring is the middle 25: " + size(r[3]) + " vs " + core);
        double sum = 0;
        for (GeneralPath a : r) {
            sum += size(a);
        }
        need(Math.abs(sum - size(circle)) / size(circle) < 0.01, "the rings cover the shape with no gaps or doubles");

        // a C shape: the rings follow it round and never poke out
        Area c = new Area(new Ellipse2D.Float(0, 0, 300, 300));
        c.subtract(new Area(new Ellipse2D.Float(60, 60, 180, 180)));
        c.subtract(new Area(new Rectangle2D.Float(150, 120, 200, 60)));
        GeneralPath[] cr = AlcAreaFill.rings(c, 8, 0.5f);
        boolean inside = true;
        int got = 0;
        for (GeneralPath a : cr) {
            if (a != null) {
                got++;
                Area out = new Area(a);
                out.subtract(c);
                inside &= size(out) < 1;
            }
        }
        need(inside, "every ring of a C shape stays inside it");
        need(got == 8, "and all 8 rings are there: " + got);
        float cd = AlcAreaFill.depth(c);
        need(Math.abs(cd - 30) < 2, "a C 60 thick is 30 deep (not the size of its box): " + cd);

        // an hourglass: two blocks joined by a thin neck split in two as they shrink
        Area h = new Area(new Rectangle2D.Float(0, 0, 200, 200));
        h.add(new Area(new Rectangle2D.Float(300, 0, 200, 200)));
        h.add(new Area(new Rectangle2D.Float(190, 90, 120, 20)));
        Area mid = AlcAreaFill.inset(h, 30);
        need(!mid.isEmpty() && !mid.isSingular(), "an hourglass splits into two middles");

        // thin, tiny, empty, odd counts
        Area thin = new Area(new Rectangle2D.Float(0, 0, 400, 6));
        GeneralPath[] tr = AlcAreaFill.rings(thin, 32, 0.5f);
        need(tr.length >= 1 && tr.length < 32 && tr[0] != null, "a thin strip gets fewer rings, but its outer one: " + tr.length);
        GeneralPath[] none = AlcAreaFill.rings(new Area(), 8, 0.5f);
        boolean allNull = true;
        for (GeneralPath a : none) {
            allNull &= a == null;
        }
        need(allNull && AlcAreaFill.depth(new Area()) == 0, "an empty region has no rings");
        need(AlcAreaFill.rings(circle, 1, 0).length == 1 && Math.abs(size(AlcAreaFill.rings(circle, 1, 0)[0]) - size(circle)) < 1, "one ring is the whole shape");
        need(AlcAreaFill.rings(circle, 0, 0).length == 1, "0 steps is treated as one");

        // a drawn loop of a few hundred points, 32 rings, in good time
        GeneralPath g = new GeneralPath();
        int n = 400;
        for (int i = 0; i < n; i++) {
            double t = i * 2 * Math.PI / n, rr = 250 + 40 * Math.sin(5 * t) + 15 * Math.sin(13 * t);
            float x = (float) (300 + rr * Math.cos(t)), y = (float) (300 + rr * Math.sin(t));
            if (i == 0) {
                g.moveTo(x, y);
            } else {
                g.lineTo(x, y);
            }
        }
        g.closePath();
        Area wob = new Area(g);
        AlcAreaFill.rings(wob, 32, 0.5f);   // warm up
        long t0 = System.nanoTime();
        GeneralPath[] wr = AlcAreaFill.rings(wob, 32, 0.5f);
        long ms = (System.nanoTime() - t0) / 1000000;
        int wg = 0;
        for (GeneralPath a : wr) {
            wg += a == null ? 0 : 1;
        }
        need(wg == 32, "a wobbly drawn loop gets 32 rings: " + wg);
        need(ms < 120, "in good time: " + ms + " ms");

        System.out.println(fails == 0 ? "FOLLOW SHAPE OK" : "FOLLOW SHAPE FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
