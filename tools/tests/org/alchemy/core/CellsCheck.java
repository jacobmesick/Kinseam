package org.alchemy.core;

import java.awt.geom.Area;
import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;
import java.util.List;

/** Cells (Brush Lab's cells layer): a region cut into cells that move with the music. */
public class CellsCheck {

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

    static AlcCells.Params params(String pattern) {
        AlcCells.Params p = new AlcCells.Params();
        p.pattern = pattern;
        p.size = 30;
        p.gap = 2;
        p.seed = 9;
        return p;
    }

    static List<AlcCells.Cell> plan(AlcCells.Params p, float band) {
        return AlcCells.plan(AlcCells.band(xs, ys, 41, band), xs, ys, 41, p);
    }

    static double area(float[] poly) {
        double a = 0;
        int k = poly.length / 2;
        for (int q = 0; q < k; q++) {
            a += poly[q * 2] * poly[((q + 1) % k) * 2 + 1] - poly[((q + 1) % k) * 2] * poly[q * 2 + 1];
        }
        return Math.abs(a / 2);
    }

    static String sig(List<AlcCells.Cell> cs) {
        StringBuilder b = new StringBuilder();
        for (AlcCells.Cell c : cs) {
            b.append(Math.round(c.cx)).append(',').append(Math.round(c.cy)).append(';');
        }
        return b.toString();
    }

    public static void main(String[] args) {
        Area band = AlcCells.band(xs, ys, 41, 80);
        double bandArea = AlcCells.size(band);
        need(Math.abs(bandArea - (400 * 80 + Math.PI * 40 * 40)) < 400, "a band 80 px wide along a 400 px stroke (" + Math.round(bandArea) + " px2)");
        for (String pat : AlcCells.PATTERNS) {
            List<AlcCells.Cell> cs = plan(params(pat), 80);
            double sum = 0, mean;
            boolean in = !cs.isEmpty();
            Rectangle2D grown = band.getBounds2D();
            grown.setRect(grown.getX() - 31, grown.getY() - 31, grown.getWidth() + 62, grown.getHeight() + 62);
            for (AlcCells.Cell c : cs) {
                sum += area(c.poly);
                in &= band.contains(c.cx, c.cy) || "voronoi".equals(pat) && grown.contains(c.cx, c.cy);
            }
            mean = cs.isEmpty() ? 0 : sum / cs.size();
            // whole tiles with their middles in the band, so the cells cover about the band
            need(in && sum > bandArea * 0.55 && sum < bandArea * 1.35, pat + ": " + cs.size() + " cells cover the band (" + Math.round(sum * 100 / bandArea) + "%)");
            need(sig(cs).equals(sig(plan(params(pat), 80))), pat + ": the same cells every time for a seed");
            if (!"voronoi".equals(pat)) {
                AlcCells.Params big = params(pat);
                big.size = 60;
                List<AlcCells.Cell> bc = plan(big, 80);
                double bs = 0;
                for (AlcCells.Cell c : bc) {
                    bs += area(c.poly);
                }
                need(!bc.isEmpty() && bs / bc.size() > mean * 2.5, pat + ": Size 60 makes cells about 4 times as big (" + Math.round(bs / Math.max(1, bc.size()) / Math.max(1, mean) * 10) / 10.0 + "x)");
            }
        }
        // gap: smaller cells
        AlcCells.Params g0 = params("hexagons"), g8 = params("hexagons");
        g0.gap = 0;
        g8.gap = 8;
        double a0 = 0, a8 = 0;
        List<AlcCells.Cell> c0 = plan(g0, 80), c8 = plan(g8, 80);
        for (AlcCells.Cell c : c0) {
            a0 += area(c.poly);
        }
        for (AlcCells.Cell c : c8) {
            a8 += area(c.poly);
        }
        need(c0.size() == c8.size() && a8 < a0 * 0.8, "Gap 8 leaves space between the cells (" + Math.round(a8 * 100 / a0) + "% of Gap 0)");
        // voronoi focus: smaller in the middle
        AlcCells.Params f = params("voronoi");
        f.focus = 100;
        double mid = 0, edge = 0;
        int nm = 0, ne = 0;
        for (AlcCells.Cell c : plan(f, 80)) {
            if (Math.abs(c.cx - 300) < 60) {
                mid += area(c.poly);
                nm++;
            } else if (Math.abs(c.cx - 300) > 150) {
                edge += area(c.poly);
                ne++;
            }
        }
        need(nm > 0 && ne > 0 && mid / nm < edge / ne * 0.85, "Focus 100: cells in the middle are smaller than at the ends");
        // places along the stroke
        List<AlcCells.Cell> sq = plan(params("squares"), 80);
        boolean alongOk = true;
        for (AlcCells.Cell c : sq) {
            float want = Math.max(0, Math.min(1, (c.cx - 100) / 400f));
            alongOk &= Math.abs(c.along - want) < 0.05f;
        }
        need(alongOk, "each cell knows its place along the stroke");
        // motion
        AlcCells.Cell c = sq.get(0);
        for (AlcCells.Cell x : sq) {
            if (Math.abs(x.cx - 100) < Math.abs(c.cx - 100)) {
                c = x;   // one at the left end: it bursts out to the left
            }
        }
        AlcCells.Motion m = new AlcCells.Motion();
        GeneralPath still = new GeneralPath(), burst = new GeneralPath();
        AlcCells.add(c, m, false, still);
        m.burst = 1;
        AlcCells.add(c, m, false, burst);
        Rectangle2D sb = still.getBounds2D(), bb = burst.getBounds2D();
        need(bb.getCenterX() < sb.getCenterX() - 20, "a burst throws a cell out from the middle (" + Math.round(bb.getCenterX() - sb.getCenterX()) + " px)");
        m.burst = 0;
        GeneralPath back = new GeneralPath();
        AlcCells.add(c, m, false, back);
        need(back.getBounds2D().equals(sb), "and with the burst over it is back where it was");
        m.flipHead = c.along + AlcCells.FLIP_SPAN / 2;
        GeneralPath flipped = new GeneralPath();
        AlcCells.add(c, m, true, flipped);
        need(flipped.getBounds2D().getWidth() < sb.getWidth() * 0.2, "half way through a flip the cell is edge on");
        m.flipHead = c.along + AlcCells.FLIP_SPAN * 2;
        GeneralPath over = new GeneralPath();
        AlcCells.add(c, m, true, over);
        need(Math.abs(over.getBounds2D().getWidth() - sb.getWidth()) < 0.01, "and once the wave has passed it lies flat again");
        m.flipHead = Float.NaN;
        m.swell = 1;
        m.gap = 2;
        GeneralPath sw = new GeneralPath();
        AlcCells.add(c, m, false, sw);
        need(sw.getBounds2D().getWidth() > sb.getWidth() + 1, "the bass swells it into the gap");
        GeneralPath str = new GeneralPath();
        AlcCells.strings(c, 1, 6, 3, 0.4f, null, str);
        need(!str.getBounds2D().isEmpty(), "strings: its edges as vibrating strings");
        // a shared edge is one string
        java.util.Set<Long> seen = new java.util.HashSet<Long>();
        int strings = 0, edges = 0;
        AlcCells.Params touching = params("squares");
        touching.gap = 0;   // with a gap the cells don't touch, so each keeps its own strings
        for (AlcCells.Cell x : plan(touching, 80)) {
            GeneralPath one = new GeneralPath();
            AlcCells.strings(x, 1, 0, 1, 0, seen, one);
            java.awt.geom.PathIterator it = one.getPathIterator(null);
            float[] co = new float[6];
            while (!it.isDone()) {
                strings += it.currentSegment(co) == java.awt.geom.PathIterator.SEG_MOVETO ? 1 : 0;
                it.next();
            }
            edges += x.poly.length / 2;
        }
        need(strings < edges * 0.8, "neighbours share their strings: " + strings + " strings for " + edges + " cell edges");
        // the cap
        AlcCells.Params tiny = params("triangles");
        tiny.size = 3;
        need(plan(tiny, 400).size() <= AlcCells.CAP, "a huge band is capped at " + AlcCells.CAP + " cells");
        // the recipe
        AlcRecipe r = AlcRecipe.parse("name = Mosaic\nlayer = cells\nL1.pattern = cairo\nL1.cellstyle = mesh\nL1.size = 24\nL1.band = 90\n"
                + "L1.burst = 40\nL1.flip = 30\n");
        AlcRecipe.Layer l1 = r.layers[0];
        need("cells".equals(l1.type) && "cairo".equals(l1.pattern) && "mesh".equals(l1.cellStyle) && r.get("L1.size") == 24
                && r.get("L1.band") == 90 && r.get("L1.burst") == 40 && r.get("L1.flip") == 30, "a cells layer reads its Pattern, Style and settings");
        need(AlcRecipe.parse(r.write()).write().equals(r.write()) && r.copy().write().equals(r.write()), "a cells brush round-trips and copies whole");
        AlcRecipe bad = AlcRecipe.parse("layer = cells\nL1.pattern = penrose\nL1.cellstyle = lace\n");
        need("voronoi".equals(bad.layers[0].pattern) && "fill".equals(bad.layers[0].cellStyle), "an unknown Pattern or Style reads as voronoi, fill");
        String[][] ex = {{"Shatter Pane", "voronoi"}, {"Cell Weave", "voronoi"}, {"Mosaic Ribbon", "hexagons"}, {"Tile Run", "cairo"},
            {"String Lattice", "triangles"}};
        for (String[] e : ex) {
            AlcRecipe b = AlcRecipes.get(e[0]);
            boolean has = false;
            if (b != null) {
                for (AlcRecipe.Layer l : b.layers) {
                    has |= "cells".equals(l.type) && e[1].equals(l.pattern);
                }
            }
            need(has && AlcRecipe.parse(b.write()).write().equals(b.write()), "the " + e[0] + " example is " + e[1] + " cells");
        }
        System.out.println(fails == 0 ? "CELLS OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
