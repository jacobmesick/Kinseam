package org.alchemy.core;

import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.PathIterator;
import java.util.ArrayList;
import java.util.List;

/** Contours (Brush Lab's contours layer): lines traced from a field over a band or a loop. */
public class ContoursCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static float[] xs = new float[41], ys = new float[41];

    static {
        for (int i = 0; i < 41; i++) {
            xs[i] = 100 + i * 10;   // a 400 px stroke along y = 300
            ys[i] = 300;
        }
    }

    static AlcContours.Params params(String field) {
        AlcContours.Params p = new AlcContours.Params();
        p.field = field;
        p.spacing = 8;
        p.seed = 3;
        return p;
    }

    /** the pieces' middles, x y x y ... */
    static List<float[]> pieces(GeneralPath p) {
        List<float[]> out = new ArrayList<float[]>();
        PathIterator it = p.getPathIterator(null);
        float[] c = new float[6];
        float mx = 0, my = 0;
        while (!it.isDone()) {
            int t = it.currentSegment(c);
            if (t == PathIterator.SEG_MOVETO) {
                mx = c[0];
                my = c[1];
            } else if (t == PathIterator.SEG_LINETO) {
                out.add(new float[]{(mx + c[0]) / 2, (my + c[1]) / 2, mx, my, c[0], c[1]});
                mx = c[0];
                my = c[1];
            }
            it.next();
        }
        return out;
    }

    static GeneralPath[] paths(int n) {
        GeneralPath[] p = new GeneralPath[n];
        for (int i = 0; i < n; i++) {
            p[i] = new GeneralPath();
        }
        return p;
    }

    public static void main(String[] args) {
        AlcContours.Motion still = new AlcContours.Motion();
        // lines: straight lines across the band, Spacing apart, inside it
        AlcContours.Grid g = AlcContours.plan(null, xs, ys, 41, 80, params("lines"));
        GeneralPath[] p = paths(1);
        int n = AlcContours.trace(g, still, 1, AlcContours.BY_LEVEL, 0, 1, p, null);
        List<float[]> ps = pieces(p[0]);
        float miny = 1e9f, maxy = -1e9f;
        java.util.Set<Integer> columns = new java.util.HashSet<Integer>();
        for (float[] q : ps) {
            miny = Math.min(miny, q[1]);
            maxy = Math.max(maxy, q[1]);
            columns.add(Math.round(q[0] / 4));
        }
        need(n > 100 && miny > 255 && maxy < 345 && maxy - miny > 60, "lines fill the 80 px band (" + n + " pieces, y " + miny + " .. " + maxy + ")");
        // angle 0: x / spacing, so the lines stand upright about 8 px apart: about 400 / 8 = 50 of them
        int upright = 0;
        for (float[] q : ps) {
            upright += Math.abs(q[2] - q[4]) < 0.01f ? 1 : 0;
        }
        need(upright > ps.size() * 0.9, "Angle 0: the lines stand upright (" + upright + " of " + ps.size() + ")");
        java.util.Set<Integer> xsAt = new java.util.TreeSet<Integer>();
        for (float[] q : ps) {
            xsAt.add(Math.round(q[0]));
        }
        need(xsAt.size() >= 45 && xsAt.size() <= 60, "about 50 lines 8 px apart along 400 px (" + xsAt.size() + ")");
        AlcContours.Params turned = params("lines");
        turned.angle = 90;
        g = AlcContours.plan(null, xs, ys, 41, 80, turned);
        p = paths(1);
        AlcContours.trace(g, still, 1, AlcContours.BY_LEVEL, 0, 1, p, null);
        int flat = 0, all = 0;
        for (float[] q : pieces(p[0])) {
            flat += Math.abs(q[3] - q[5]) < 0.01f ? 1 : 0;
            all++;
        }
        need(all > 0 && flat > all * 0.9, "Angle 90: the lines lie along the stroke (" + flat + " of " + all + ")");

        // follow: lines at (k + 0.5) spacing from the stroke
        g = AlcContours.plan(null, xs, ys, 41, 80, params("follow"));
        p = paths(1);
        AlcContours.trace(g, still, 1, AlcContours.BY_LEVEL, 0, 1, p, null);
        int on = 0;
        ps = pieces(p[0]);
        for (float[] q : ps) {
            float d = Math.abs(q[1] - 300);
            if (q[0] > 110 && q[0] < 490) {
                float off = (d / 8f) % 1;
                on += Math.abs(off - 0.5f) < 0.1f ? 1 : 0;
            }
        }
        need(on > ps.size() * 0.7, "follow: lines 4, 12, 20 ... px from the stroke (" + on + " of " + ps.size() + ")");
        // a phase of 0.5 moves them half a line: onto 0, 8, 16 ...
        AlcContours.Motion half = new AlcContours.Motion();
        half.phase = 0.5f;
        p = paths(1);
        AlcContours.trace(g, half, 1, AlcContours.BY_LEVEL, 0, 1, p, null);
        int moved = 0;
        ps = pieces(p[0]);
        for (float[] q : ps) {
            float off = (Math.abs(q[1] - 300) / 8f) % 1;
            moved += off < 0.1f || off > 0.9f ? 1 : 0;
        }
        need(moved > ps.size() * 0.6, "a phase of half a line moves them half a step (" + moved + " of " + ps.size() + ")");

        // ridge with Index 5: heavy lines, fewer than the rest
        AlcContours.Params ridge = params("ridge");
        ridge.spacing = 3;
        g = AlcContours.plan(null, xs, ys, 41, 160, ridge);
        p = paths(1);
        GeneralPath heavy = new GeneralPath();
        AlcContours.trace(g, still, 1, AlcContours.BY_LEVEL, 5, 1, p, heavy);
        int light = pieces(p[0]).size(), hv = pieces(heavy).size();
        need(hv > 0 && hv < light / 2, "ridge, Index 5: every fifth line heavy (" + hv + " heavy, " + light + " others)");

        // the top set: about twice the lines, turned
        g = AlcContours.plan(null, xs, ys, 41, 80, params("lines"));
        p = paths(1);
        int one = AlcContours.trace(g, still, 1, AlcContours.BY_LEVEL, 0, 1, p, null);
        AlcContours.Motion moire = new AlcContours.Motion();
        moire.top = true;
        moire.turn = 0.05f;
        moire.scale = 1.02f;
        p = paths(1);
        int two = AlcContours.trace(g, moire, 1, AlcContours.BY_LEVEL, 0, 1, p, null);
        need(two > one * 1.6 && two < one * 2.3, "Moire: a second, turned set on top (" + one + " then " + two + " pieces)");

        // the pieces are joined into lines: far fewer moves than pieces
        g = AlcContours.plan(null, xs, ys, 41, 80, params("follow"));
        p = paths(1);
        int segs = AlcContours.trace(g, still, 1, AlcContours.BY_LEVEL, 0, 1, p, null);
        int moves = 0;
        for (PathIterator it = p[0].getPathIterator(null); !it.isDone(); it.next()) {
            moves += it.currentSegment(new float[6]) == PathIterator.SEG_MOVETO ? 1 : 0;
        }
        need(moves > 0 && moves * 20 < segs, "pieces joined into lines (" + segs + " pieces, " + moves + " lines)");
        // as the lines roll out, the ones being born by the stroke or leaving at the edge don't break into dashes
        float[] cx = new float[81], cy = new float[81];
        for (int i = 0; i < 81; i++) {
            cx[i] = 100 + i * 5;
            cy[i] = 300 + 40 * (float) Math.sin(i / 10.0);
        }
        AlcContours.Grid wave = AlcContours.plan(null, cx, cy, 81, 120, params("follow"));
        int worst = 0;
        for (int i = 0; i < 20; i++) {
            AlcContours.Motion roll = new AlcContours.Motion();
            roll.phase = i * 0.05f;
            GeneralPath[] rp = paths(1);
            AlcContours.trace(wave, roll, 1, AlcContours.BY_LEVEL, 0, 1, rp, null);
            int lines = 0;
            for (PathIterator it = rp[0].getPathIterator(null); !it.isDone(); it.next()) {
                lines += it.currentSegment(new float[6]) == PathIterator.SEG_MOVETO ? 1 : 0;
            }
            worst = Math.max(worst, lines);
        }
        need(worst <= 9, "rolling follow lines stay whole lines (at most " + worst + " lines for 7 levels)");
        AlcContours.Params rr = params("ridge");
        rr.rough = 100;
        GeneralPath[] rp = paths(1);
        AlcContours.trace(AlcContours.plan(null, cx, cy, 81, 160, rr), new AlcContours.Motion(), 1, AlcContours.BY_LEVEL, 0, 1, rp, null);
        int specks = 0;
        for (float[] q : pieces(rp[0])) {
            float best = 1e9f;
            for (int i = 0; i < 81; i++) {
                best = Math.min(best, (float) Math.hypot(q[0] - cx[i], q[1] - cy[i]));
            }
            specks += best > 72 ? 1 : 0;
        }
        need(specks == 0, "a rough ridge leaves no specks at the band's edge (" + specks + ")");
        // a loop: rings stay inside it
        Area loop = new Area(new Ellipse2D.Float(200, 200, 200, 200));
        float[] lx = new float[65], ly = new float[65];
        for (int i = 0; i < 65; i++) {
            lx[i] = 300 + 100 * (float) Math.cos(2 * Math.PI * i / 64);
            ly[i] = 300 + 100 * (float) Math.sin(2 * Math.PI * i / 64);
        }
        g = AlcContours.plan(loop, lx, ly, 65, 80, params("rings"));
        p = paths(1);
        AlcContours.trace(g, still, 1, AlcContours.BY_LEVEL, 0, 1, p, null);
        ps = pieces(p[0]);
        boolean inside = !ps.isEmpty();
        for (float[] q : ps) {
            inside &= Math.hypot(q[0] - 300, q[1] - 300) < 102;
        }
        need(inside, "a loop's rings stay inside it (" + ps.size() + " pieces)");
        // the ridge in a loop is highest in its middle: rings round it
        g = AlcContours.plan(loop, lx, ly, 65, 80, params("ridge"));
        p = paths(1);
        AlcContours.trace(g, still, 1, AlcContours.BY_LEVEL, 0, 1, p, null);
        need(pieces(p[0]).size() > 50, "a loop's ridge: a hill inside it");

        // slots: along the stroke, the first slot at its start, the last at its end
        g = AlcContours.plan(null, xs, ys, 41, 80, params("lines"));
        p = paths(3);
        AlcContours.trace(g, still, 3, AlcContours.BY_ALONG, 0, 1, p, null);
        List<float[]> s0 = pieces(p[0]), s2 = pieces(p[2]);
        float a0 = 0, a2 = 0;
        for (float[] q : s0) {
            a0 += q[0] / s0.size();
        }
        for (float[] q : s2) {
            a2 += q[0] / s2.size();
        }
        need(!s0.isEmpty() && !s2.isEmpty() && a0 < 220 && a2 > 380, "colours along the stroke (slot 0 at x " + a0 + ", slot 2 at x " + a2 + ")");

        // the caps
        AlcContours.Params fine = params("lines");
        fine.spacing = 1.5f;
        fine.rough = 100;
        float[] wx = {0, 1600}, wy = {500, 500};
        g = AlcContours.plan(null, wx, wy, 2, 500, fine);
        need(g.base.length <= AlcContours.MAX_NODES * 1.05, "a big band keeps to the grid cap (" + g.base.length + " points)");
        AlcContours.Motion mm = new AlcContours.Motion();
        mm.top = true;
        p = paths(1);
        n = AlcContours.trace(g, mm, 1, AlcContours.BY_LEVEL, 0, 1, p, null);
        need(n <= AlcContours.MAX_PIECES + 2, "and to the piece cap (" + n + ")");
        // the same seed, the same lines
        GeneralPath[] r1 = paths(1), r2 = paths(1);
        AlcContours.Params rough = params("follow");
        rough.rough = 60;
        AlcContours.trace(AlcContours.plan(null, xs, ys, 41, 80, rough), still, 1, 0, 0, 1, r1, null);
        AlcContours.trace(AlcContours.plan(null, xs, ys, 41, 80, rough), still, 1, 0, 0, 1, r2, null);
        need(r1[0].getBounds2D().equals(r2[0].getBounds2D()) && pieces(r1[0]).size() == pieces(r2[0]).size(), "Rough: the same seed, the same lines");

        // the recipe keys
        AlcRecipe r = AlcRecipe.parse("name = T\nlayer = contours\nL1.field = ridge\nL1.spacing = 5\nL1.moire = 40\nL1.index = 5\nL1.push = 50\n");
        AlcRecipe.Layer l = r.layers[0];
        need("contours".equals(l.type) && "ridge".equals(l.field) && r.get("L1.moire") == 40 && r.get("L1.index") == 5 && r.get("L1.push") == 50,
                "the recipe reads a contours layer");
        need(AlcRecipe.parse(r.write()).write().equals(r.write()), "and writes it back the same");
        need("lines".equals(AlcRecipe.parse("name = T\nlayer = contours\nL1.field = wobbly\n").layers[0].field), "an unknown field reads as lines");
        need(AlcRecipe.contoured(r), "contoured() sees it");
        String[][] ex = {{"Interference", "lines"}, {"Ripple Rings", "rings"}, {"Survey Map", "ridge"}, {"Echo Lines", "follow"}};
        for (String[] e : ex) {
            AlcRecipe b = AlcRecipes.get(e[0]);
            boolean has = false;
            if (b != null) {
                for (AlcRecipe.Layer x : b.layers) {
                    has |= "contours".equals(x.type) && e[1].equals(x.field);
                }
            }
            need(has && AlcRecipe.parse(b.write()).write().equals(b.write()), "the " + e[0] + " example is " + e[1] + " contours");
        }
        // Brush Cost: a moving contours layer is listed, a still one with wide lines is not
        need(!AlcCostProbe.contoursCauses(AlcRecipes.get("Interference")).isEmpty(), "Brush Cost lists a contours layer the music moves");
        need(AlcCostProbe.contoursCauses(AlcRecipe.parse("name = T\nlayer = contours\nL1.spacing = 20\nL1.band = 80\n")).isEmpty(),
                "and not a still one with few lines");
        System.out.println(fails == 0 ? "CONTOURS OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
