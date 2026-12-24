package org.alchemy.core;

import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;

/** Strands and copies (Brush Lab): Copies (mirror, kaleido, spin, row), Crawl (an inchworm window) and Fray (silk strands). */
public class CopiesCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static GeneralPath box(float x, float y, float w, float h) {
        GeneralPath g = new GeneralPath();
        g.append(new Rectangle2D.Float(x, y, w, h), false);
        return g;
    }

    /** the closed pieces of a path, as their bounds */
    static java.util.List<Rectangle2D> pieces(GeneralPath g) {
        java.util.List<Rectangle2D> out = new java.util.ArrayList<Rectangle2D>();
        java.awt.geom.PathIterator it = g.getPathIterator(null);
        float[] c = new float[6];
        Rectangle2D r = null;
        while (!it.isDone()) {
            int t = it.currentSegment(c);
            if (t == java.awt.geom.PathIterator.SEG_MOVETO) {
                r = new Rectangle2D.Double(c[0], c[1], 0, 0);
                out.add(r);
            } else if (t != java.awt.geom.PathIterator.SEG_CLOSE && r != null) {
                r.add(c[0], c[1]);
            }
            it.next();
        }
        return out;
    }

    static boolean near(Rectangle2D r, double x, double y) {
        return Math.abs(r.getCenterX() - x) < 0.5 && Math.abs(r.getCenterY() - y) < 0.5;
    }

    static boolean any(java.util.List<Rectangle2D> ps, double x, double y) {
        for (Rectangle2D r : ps) {
            if (near(r, x, y)) {
                return true;
            }
        }
        return false;
    }

    static String plainCrawl() {
        return AlcRecipe.parse("name = T\nlayer = ribbon\n").crawlMode;
    }

    public static void main(String[] args) {
        // a 10 px box centred at (110, 60) on a 400 x 200 canvas (centre 200, 100)
        GeneralPath g = box(105, 55, 10, 10);
        AlcCopies.Set off = new AlcCopies.Set("off", 3, 200, 100, 110, 60, 0, 40, 0, 0);
        need(AlcCopies.apply(g, off) == g, "Copy kind off: the stroke alone");
        java.util.List<Rectangle2D> m1 = pieces(AlcCopies.apply(g, new AlcCopies.Set("mirror", 1, 200, 100, 110, 60, 0, 40, 0, 0)));
        need(m1.size() == 2 && any(m1, 110, 60) && any(m1, 290, 60), "Mirror 1: and its mirror across the canvas middle");
        java.util.List<Rectangle2D> m3 = pieces(AlcCopies.apply(g, new AlcCopies.Set("mirror", 3, 200, 100, 110, 60, 0, 40, 0, 0)));
        need(m3.size() == 4 && any(m3, 290, 60) && any(m3, 110, 140) && any(m3, 290, 140), "Mirror 3: four ways (left-right, up-down, both)");
        need(pieces(AlcCopies.apply(g, new AlcCopies.Set("mirror", 9, 200, 100, 110, 60, 0, 40, 0, 0))).size() == 4, "Mirror never more than four ways");
        java.util.List<Rectangle2D> k = pieces(AlcCopies.apply(g, new AlcCopies.Set("kaleido", 3, 200, 100, 110, 60, 0, 40, 0, 0)));
        // 90 px left and 40 up of the centre, turned a quarter each time
        need(k.size() == 4 && any(k, 110, 60) && any(k, 240, 10) && any(k, 290, 140) && any(k, 160, 190), "Kaleido 3: four turns about the canvas centre");
        java.util.List<Rectangle2D> sp = pieces(AlcCopies.apply(box(125, 55, 10, 10), new AlcCopies.Set("spin", 1, 200, 100, 110, 60, 0, 40, 0, 0)));
        need(sp.size() == 2 && any(sp, 130, 60) && any(sp, 90, 60), "Spin 1: two copies round the stroke's own centre");
        java.util.List<Rectangle2D> sp90 = pieces(AlcCopies.apply(box(125, 55, 10, 10), new AlcCopies.Set("spin", 1, 200, 100, 110, 60, 90, 40, 0, 0)));
        need(any(sp90, 110, 80) && any(sp90, 110, 40), "and turned 90 degrees, both go round");
        java.util.List<Rectangle2D> row = pieces(AlcCopies.apply(g, new AlcCopies.Set("row", 2, 200, 100, 110, 60, 0, 40, 90, 0)));
        need(row.size() == 3 && any(row, 110, 100) && any(row, 110, 140), "Row 2: copies 40 px on, at 90 degrees (down)");
        java.util.List<Rectangle2D> big = pieces(AlcCopies.apply(g, new AlcCopies.Set("row", 1, 200, 100, 110, 60, 0, 40, 0, 50)));
        boolean grew = false;
        for (Rectangle2D r : big) {
            grew |= near(r, 150, 60) && Math.abs(r.getWidth() - 15) < 0.5;
        }
        need(big.size() == 2 && grew, "Row scale 50: each copy half as big again");

        // Crawl: n points spread over a window of the path
        int n = 51;
        float[] x = new float[n], y = new float[n];
        for (int i = 0; i < n; i++) {
            x[i] = i * 10;
        }
        float[][] w = AlcCopies.window(x, y, n, 0.2f, 0.5f);
        need(w[0].length == n && Math.abs(w[0][0] - 100) < 0.01 && Math.abs(w[0][n - 1] - 250) < 0.01 && Math.abs(w[0][25] - 175) < 0.01,
                "Crawl window 0.2..0.5: the stroke's points spread from 100 to 250 px");
        float[][] w0 = AlcCopies.window(x, y, n, -0.3f, -0.1f);
        need(w0[0][0] == 0 && w0[0][n - 1] == 0, "a window before the start sits at the start");
        AlcCopies.Worm worm = new AlcCopies.Worm();
        worm.reset(0.3f);
        float h0 = worm.head, t0 = worm.tail;
        need(Math.abs(h0 - t0 - 0.3f) < 1e-4, "a new worm is its Crawl long (" + (h0 - t0) + ")");
        worm.step(0.1f, false, 0.3f, 0.2f);
        need(worm.head == h0 && worm.tail == t0, "with no kick it waits");
        worm.step(0.01f, true, 0.3f, 0.2f);
        for (int i = 0; i < 6; i++) {
            worm.step(0.05f, false, 0.3f, 0.2f);
        }
        float stretched = worm.head - worm.tail;
        need(worm.head > h0 + 0.1f && stretched > 0.3f, "a kick: the head goes on first, the worm stretches (" + stretched + ")");
        for (int i = 0; i < 80; i++) {
            worm.step(0.05f, false, 0.3f, 0.2f);
        }
        need(Math.abs(worm.head - (h0 + 0.2f)) < 0.01 && Math.abs(worm.head - worm.tail - 0.3f) < 0.01, "then the tail catches up: one Inch on");
        for (int i = 0; i < 12; i++) {
            worm.step(0.01f, true, 0.3f, 0.2f);
            for (int j = 0; j < 60; j++) {
                worm.step(0.05f, false, 0.3f, 0.2f);
            }
        }
        need(worm.tail < 1 && worm.head <= 1.3f + 0.01f, "off the end it starts again from the start (tail " + worm.tail + ")");

        // Crawl as glide: on steadily, Inch a beat, round again off the end
        AlcCopies.Worm gw = new AlcCopies.Worm();
        gw.reset(0.3f);
        for (int i = 0; i < 10; i++) {
            gw.glide(0.05f, 0.3f, 0.4f);
        }
        need(Math.abs(gw.head - 0.5f) < 1e-3 && Math.abs(gw.head - gw.tail - 0.3f) < 1e-4, "Glide: 0.4 of the stroke a second, its length kept (" + gw.head + ")");
        for (int i = 0; i < 60; i++) {
            gw.glide(0.05f, 0.3f, 0.4f);
        }
        need(gw.tail < 1 && gw.head > -0.31f && gw.head < 1.31f, "and off the end it comes round from the start (" + gw.tail + ")");
        // bounce: to the end and back, never off it
        AlcCopies.Worm bw = new AlcCopies.Worm();
        bw.reset(0.3f);
        float maxHead = 0, minTail = 1;
        boolean back = false;
        for (int i = 0; i < 200; i++) {
            float was = bw.tail;
            bw.bounce(0.05f, 0.3f, 0.4f);
            maxHead = Math.max(maxHead, bw.head);
            minTail = Math.min(minTail, bw.tail);
            back |= bw.tail < was;
        }
        need(back && maxHead <= 1.0001f && minTail >= -0.0001f && Math.abs(bw.head - bw.tail - 0.3f) < 1e-4, "Bounce: to the end and back, never off the stroke");
        need(AlcCopies.comet(1) == 1 && AlcCopies.comet(0) < 0.2f && AlcCopies.comet(0.5f) > AlcCopies.comet(0.2f), "Comet: thin at the tail, full at the head");
        need(AlcCopies.travel(20, 120) > 0.39f && AlcCopies.travel(20, 120) < 0.41f && AlcCopies.travel(20, 0) > 0.39f,
                "Inch 20 at 120 BPM: 0.4 of the stroke a second (120 when there is no tempo)");
        AlcRecipe cm = AlcRecipe.parse("name = T\npath.crawl = 30\npath.crawlmode = comet\n");
        need("comet".equals(cm.crawlMode) && AlcRecipe.parse(cm.write()).write().equals(cm.write()) && cm.write().contains("path.crawlmode = comet"),
                "the recipe reads and writes Crawl as");
        need("inch".equals(AlcRecipe.parse("name = T\npath.crawlmode = wiggle\n").crawlMode) && "inch".equals(plainCrawl()), "an unknown or missing one is inch");
        for (String[] e : new String[][]{{"Glide Line", "glide"}, {"Bounce Line", "bounce"}, {"Comet Trail", "comet"}}) {
            AlcRecipe xr = AlcRecipes.get(e[0]);
            need(xr != null && e[1].equals(xr.crawlMode) && xr.get("path.crawl") > 0, "the " + e[0] + " example (" + e[1] + ")");
        }

        // Fray: strands
        float[] fx = new float[n], fy = new float[n];
        for (int i = 0; i < n; i++) {
            fx[i] = i * 10;
            fy[i] = 100;
        }
        float[][] mid = AlcCopies.strand(fx, fy, n, 0, 30, 0, 7, 2, 0.5f);
        float[][] edge = AlcCopies.strand(fx, fy, n, 12, 30, 1, 7, 2, 0.5f);
        float[][] edgeLater = AlcCopies.strand(fx, fy, n, 12, 30, 1, 7, 2, 1.5f);
        float dm = 0, de = 0, dt = 0;
        for (int i = 0; i < n; i++) {
            dm = Math.max(dm, Math.abs(mid[1][i] - 100));
            de = Math.max(de, Math.abs(edge[1][i] - 112));
            dt = Math.max(dt, Math.abs(edge[1][i] - edgeLater[1][i]));
        }
        need(dm < 0.01 && de > 5 && de <= 30.01, "Fray 30: the middle strand stays, the outer one wanders up to 30 px (" + de + ")");
        need(dt > 1 && edge[1][0] == 112, "and sways over time; the strands start together at the start");
        float[][] noFray = AlcCopies.strand(fx, fy, n, 12, 0, 1, 7, 2, 0.5f);
        need(Math.abs(noFray[1][20] - 112) < 0.01, "Fray 0: plain lines");

        // the recipe: written only when set, read back the same
        AlcRecipe plain = AlcRecipe.parse("name = T\nlayer = lines\n");
        need(!plain.write().contains("copykind") && !plain.write().contains("crawl") && !plain.write().contains("fray"), "a brush without copies writes as before");
        AlcRecipe r = AlcRecipe.parse("name = T\npath.copykind = spin\npath.copies = 5\npath.turn = 45\npath.crawl = 30\nlayer = lines\nL1.fray = 20\n");
        need("spin".equals(r.copyKind) && r.get("path.copies") == 5 && r.get("path.turn") == 45 && r.get("path.crawl") == 30 && r.get("L1.fray") == 20,
                "the recipe reads copies, crawl and fray");
        need(AlcRecipe.parse(r.write()).write().equals(r.write()), "and writes them back the same");
        need("off".equals(AlcRecipe.parse("name = T\npath.copykind = lots\n").copyKind), "an unknown copy kind reads as off");
        need(AlcRecipe.copies(r) == 5 && AlcRecipe.copies(plain) == 0 && AlcRecipe.copies(AlcRecipe.parse("name = T\npath.copies = 4\n")) == 0,
                "copies counts only with a copy kind");
        String[][] ex = {{"Mirror Ink", "mirror"}, {"Kaleidoscope", "kaleido"}, {"Spin Petals", "spin"}, {"Echo Row", "row"}, {"Inchworm Line", "off"},
            {"Silk Strands", "off"}, {"Pulse Beads", "off"}};
        for (String[] e : ex) {
            AlcRecipe b = AlcRecipes.get(e[0]);
            need(b != null && e[1].equals(b.copyKind) && AlcRecipe.parse(b.write()).write().equals(b.write()), "the " + e[0] + " example (" + e[1] + ")");
        }
        need(AlcRecipes.get("Inchworm Line").get("path.crawl") > 0 && AlcRecipes.get("Silk Strands").get("L1.fray") > 0, "the crawl and fray examples use them");
        need(!AlcCostProbe.copiesCauses(AlcRecipes.get("Kaleidoscope")).isEmpty(), "Brush Cost lists the copies");
        need(AlcCostProbe.copiesCauses(AlcRecipes.get("Silk Strands")).isEmpty() == false, "and fray strands that sway");
        need(AlcCostProbe.copiesCauses(plain).isEmpty(), "and nothing for a plain brush");
        System.out.println(fails == 0 ? "COPIES OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
