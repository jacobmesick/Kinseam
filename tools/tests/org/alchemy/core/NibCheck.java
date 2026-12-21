package org.alchemy.core;

import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;
import java.io.File;
import java.util.List;

/** Dot nibs: the shapes a Dots layer draws instead of round dots (text form, polygons, randomizer, SVG, the brush file) */
public class NibCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] args) throws Exception {
        // polygons
        AlcNib.Shape tri = AlcNib.polygon(3, 0);
        need(tri.pts.size() == 3, "a 3-sided polygon has 3 corners (" + tri.pts.size() + ")");
        AlcNib.Shape star = AlcNib.polygon(5, 0.5f);
        need(star.pts.size() == 10, "a 5-point star has 10 corners (" + star.pts.size() + ")");
        Rectangle2D b = AlcNib.path(star).getBounds2D();
        need(b.getMinX() >= -0.51 && b.getMaxX() <= 0.51 && b.getMinY() >= -0.51 && b.getMaxY() <= 0.51, "it fits the nib's box: " + b);
        AlcNib.Shape circle = AlcNib.circle();
        need(circle.pts.size() == 4 && circle.pts.get(0).smooth(), "the circle: 4 smooth points");

        // text form: round trip, corners as L and curves as C
        String t = AlcNib.write(java.util.Arrays.asList(tri, circle));
        need(t.indexOf('|') > 0 && t.contains("L") && t.contains("C"), "two shapes, a corner shape and a curved one: " + t);
        List<AlcNib.Shape> back = AlcNib.parse(t);
        need(back.size() == 2 && back.get(0).pts.size() == 3 && back.get(1).pts.size() == 4, "read back: 2 shapes of 3 and 4 points");
        need(AlcNib.write(back).equals(t), "and written again the same");
        need(AlcNib.parse("M 0 0 L hello").isEmpty() && AlcNib.parse("").isEmpty(), "nonsense reads as no nib");
        need(!AlcNib.valid("M 0 0 L 1 1 Z; rm -rf") && AlcNib.valid(t), "only path text is a nib");
        String six = t + "|" + t + "|" + t;
        need(AlcNib.parse(six).size() == AlcNib.MAX_SLOTS, "at most 5 shapes are kept");

        // units for drawing, one per shape, cached
        List<GeneralPath> u = AlcNib.units(t);
        need(u.size() == 2 && u == AlcNib.units(t), "one drawing shape per slot, kept between marks");

        // randomizer
        AlcNib.Shape r = AlcNib.randomized(star, 0.6f, 7);
        need(r.pts.size() == star.pts.size(), "a randomized shape keeps its points");
        boolean moved = false;
        for (int i = 0; i < r.pts.size(); i++) {
            moved |= Math.abs(r.pts.get(i).x - star.pts.get(i).x) > 0.005f;
        }
        need(moved, "and moves them");
        need(AlcNib.write(java.util.Arrays.asList(AlcNib.randomized(star, 0.6f, 7))).equals(AlcNib.write(java.util.Arrays.asList(r))),
                "the same seed gives the same variation");
        need(AlcNib.write(java.util.Arrays.asList(AlcNib.randomized(star, 0, 7))).equals(AlcNib.write(java.util.Arrays.asList(star))),
                "amount 0 changes nothing");

        // SVG out and in
        File f = File.createTempFile("nib", ".svg");
        AlcNib.exportSvg(back, f);
        String svg = new String(java.nio.file.Files.readAllBytes(f.toPath()), "UTF-8");
        int paths = svg.split("<path").length - 1;
        need(svg.startsWith("<?xml") && svg.contains("<svg") && paths == 2, "Export SVG: an SVG with one path per shape (" + paths + ")");
        List<AlcNib.Shape> in = AlcNib.importSvg(f);
        need(in.size() == 2, "Import SVG reads its shapes back (" + in.size() + ")");
        Rectangle2D ib = AlcNib.path(in.get(1)).getBounds2D();
        need(Math.abs(ib.getWidth() - 1) < 0.05, "fitted to the nib's box (width " + ib.getWidth() + ")");

        // the brush file
        AlcRecipe rc = AlcRecipe.parse("name = Nibby\nlayer = dots\nL1.nib = " + t + "\nL1.pick = random\nlayer = ribbon\nL2.nib = " + t + "\n");
        need(rc.layers[0].nib.equals(t) && "random".equals(rc.layers[0].pick), "a Dots layer reads its nib and Pick");
        String w = rc.write();
        need(w.contains("L1.nib = " + t) && w.contains("L1.pick = random"), "and writes them");
        need(!w.contains("L2.nib"), "a ribbon layer doesn't keep a nib");
        AlcRecipe plain = AlcRecipe.parse("name = Plain\nlayer = dots\n");
        need(plain.layers[0].nib.isEmpty() && "order".equals(plain.layers[0].pick) && !plain.write().contains(".nib")
                && !plain.write().contains(".pick"), "a round-dot layer writes neither");
        need(AlcRecipe.parse("name = Bad\nlayer = dots\nL1.nib = <script>\n").layers[0].nib.isEmpty(), "a bad nib is left out");
        need(rc.copy().layers[0].nib.equals(t), "a copy keeps the nib");
        rc.setType(0, "stamps");
        rc.setType(0, "dots");
        need(rc.layers[0].nib.equals(t), "changing the layer's type and back keeps it");
        AlcRecipe v = AlcRecipe.parse("name = V\nlayer = dots\nL1.nib = " + t + "\nvariation = Round\n[Round] L1.nib = \n[Round] L1.pick = random\n");
        need(v.resolve("Round").layers[0].nib.isEmpty() && "random".equals(v.resolve("Round").layers[0].pick)
                && v.resolve("").layers[0].nib.equals(t), "a variation can change the nib and Pick");
        AlcRecipe edited = v.copy();
        edited.layers[0].nib = AlcNib.write(java.util.Arrays.asList(star));
        need(AlcRecipe.diff(v, edited).containsKey("L1.nib"), "a changed nib shows in a variation's difference");

        System.out.println(fails == 0 ? "NibCheck OK" : "NibCheck FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
