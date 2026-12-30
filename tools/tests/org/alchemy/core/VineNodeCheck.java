package org.alchemy.core;

import java.awt.Color;
import java.awt.geom.Rectangle2D;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

/** The Vine node: the Vine brush's shapes, its life with the music, and its parts one by one */
public final class VineNodeCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        fails += ok ? 0 : 1;
    }

    static String maths(String file, String name) throws Exception {
        String s = new String(Files.readAllBytes(Paths.get(file)), StandardCharsets.ISO_8859_1);
        return s.substring(s.indexOf("class " + name)).replace(name, "X").trim();
    }

    static final String PARTS = "node v vine 0 0\nset v.grow = 100\nset v.flowers = 60\nwire pen.o -> v.a\nnode l1 layer 0 0\nwire v.o -> l1.a\nwire l1.o -> out.1\n"
            + "node l2 layer 0 0\nset l2.c1 = #20c020\nwire v.leaves -> l2.a\nwire l2.o -> out.2\nnode l3 layer 0 0\nset l3.c1 = #ff2080\nwire v.flowers -> l3.a\nwire l3.o -> out.3\n"
            + "node l4 layer 0 0\nwire v.hearts -> l4.a\nwire l4.o -> out.4\nnode l5 layer 0 0\nwire v.tendrils -> l5.a\nwire l5.o -> out.5\n";

    static List<AlcGraphRun.Piece> play(AlcGraphRun r, GraphRunCheck.Fake m, int ms) {
        List<AlcGraphRun.Piece> l = null;
        for (int t = 0; t < ms; t += 16) {
            l = GraphRunCheck.frame(r, m, 100);
        }
        return l;
    }

    static AlcGraphRun.Piece of(List<AlcGraphRun.Piece> l, int layer) {
        for (AlcGraphRun.Piece p : l) {
            if (p.layer == layer) {
                return p;
            }
        }
        return null;
    }

    static double high(AlcGraphRun.Piece p) {
        return p == null ? 0 : p.path.getBounds2D().getHeight();
    }

    static double area(AlcGraphRun.Piece p) {
        double a = 0;
        java.awt.geom.Area s = new java.awt.geom.Area(p.path);
        double[] q = new double[6];
        double x = 0, y = 0, x0 = 0, y0 = 0;
        for (java.awt.geom.PathIterator i = s.getPathIterator(null, 0.2); !i.isDone(); i.next()) {
            int k = i.currentSegment(q);
            if (k == java.awt.geom.PathIterator.SEG_MOVETO) {
                x0 = q[0];
                y0 = q[1];
            } else {
                double nx = k == java.awt.geom.PathIterator.SEG_CLOSE ? x0 : q[0], ny = k == java.awt.geom.PathIterator.SEG_CLOSE ? y0 : q[1];
                a += x * ny - nx * y;
                q[0] = nx;
                q[1] = ny;
            }
            x = q[0];
            y = q[1];
        }
        return Math.abs(a / 2);
    }

    public static void main(String[] args) throws Exception {
        need(maths("src/org/alchemy/core/AlcVine.java", "AlcVine").equals(maths("modules-2.0/vine/src/org/alchemy/create/VineMath.java", "VineMath")), "the node's shapes and timings are the Vine brush's, line for line");

        GraphRunCheck.Fake loud = new GraphRunCheck.Fake().set("Level", 0.8f);
        AlcGraphRun r = GraphRunCheck.run(PARTS);
        List<AlcGraphRun.Piece> l = play(r, loud, 3000);
        need(of(l, 0) != null && of(l, 1) != null && of(l, 2) != null && of(l, 3) != null && of(l, 4) != null && l.size() == 5, "five parts, a layer each (" + l.size() + " pieces)");
        need(of(l, 4) != null && !Float.isNaN(of(l, 4).width) && Float.isNaN(of(l, 0).width), "tendrils are lines, the rest is filled");
        Rectangle2D b = of(l, 0).path.getBounds2D();
        need(b.getWidth() > 440 && b.getHeight() > 230, "the stem runs along the whole stroke " + b);
        AlcGraphParts.Points at = r.op("v").points;
        need(at.n > 3 && at.n == r.op("v").marks("hearts").count(), "a place for each flower (" + at.n + ")");
        need(!of(l, 1).colour.equals(AlcVine.BROWN) && of(l, 1).colour.getGreen() > 180, "green with music (" + AlcGraph.hex(of(l, 1).colour) + ")");

        // ---- it grows
        r = GraphRunCheck.run(PARTS.replace("v.grow = 100", "v.grow = 40"));
        play(r, loud, 400);
        double early = r.op("v").marks("o").count() == 0 ? 0 : of(r.shown(), 0).path.getBounds2D().getWidth();
        play(r, loud, 6000);
        double late = of(r.shown(), 0).path.getBounds2D().getWidth();
        need(early < 200 && late > 440, "it grows along the stroke (" + early + " > " + late + " px)");

        // ---- the song
        double full = area(of(play(r, loud, 2000), 2));
        double shut = area(of(play(r, loud.set("Breakdown", 1), 5000), 2));
        need(shut < full * 0.7, "a breakdown closes the flowers (" + Math.round(full) + " > " + Math.round(shut) + ")");
        loud.set("Breakdown", 0);
        play(r, loud, 5000);
        int whole = r.op("v").marks("flowers").count();
        double tall = high(of(r.shown(), 2));
        play(r, loud.set("Drop", 1), 900);
        need(r.op("v").marks("flowers").count() > whole + 5, "a drop shakes petals off (" + whole + " > " + r.op("v").marks("flowers").count() + " marks)");
        play(r, loud, 12000);
        need(r.op("v").marks("flowers").count() == whole, "they are gone, and have grown back");
        AlcGraphRun calm = GraphRunCheck.run(PARTS + "set v.shed = 0\n");
        play(calm, new GraphRunCheck.Fake().set("Level", 0.8f), 2000);
        whole = calm.op("v").marks("flowers").count();
        play(calm, new GraphRunCheck.Fake().set("Level", 0.8f).set("Drop", 1), 500);
        need(calm.op("v").marks("flowers").count() == whole, "Shed 0: nothing falls");

        // ---- silence
        Color green = of(r.shown(), 1).colour;
        play(r, loud.set("Level", 0).set("Drop", 0), 12000);
        Color brown = of(r.shown(), 1).colour;
        need(brown.getGreen() < green.getGreen() - 40 && brown.getRed() > green.getRed(), "silence wilts it (" + AlcGraph.hex(green) + " > " + AlcGraph.hex(brown) + ")");
        play(r, loud.set("Level", 0.8f), 5000);
        need(of(r.shown(), 1).colour.equals(green), "music brings it back");

        // ---- as part of a graph
        r = GraphRunCheck.run(PARTS + "node s stamps 0 0\nwire v.places -> s.a\nnode l6 layer 0 0\nwire s.o -> l6.a\nwire l6.o -> out.6\n");
        l = play(r, loud, 3000);
        need(of(l, 5) != null && r.op("s").marks.count() == r.op("v").points.n, "something else sits on the flowers");
        r = GraphRunCheck.run(PARTS.replace("wire pen.o -> v.a", "node c mirror 0 0\nset c.copies = 3\nwire pen.o -> c.a\nwire c.o -> v.a"));
        l = play(r, loud, 3000);
        need(r.op("v").marks("o").count() == r.op("c").paths.length && r.op("c").paths.length > 1, "a vine on each copy of the path (" + r.op("v").marks("o").count() + ")");
        String one = GraphRunCheck.print(play(GraphRunCheck.run(PARTS), loud, 1600));
        need(one.equals(GraphRunCheck.print(play(GraphRunCheck.run(PARTS), loud, 1600))), "the same stroke makes the same vine");
        need(!one.equals(GraphRunCheck.print(play(GraphRunCheck.run(PARTS, GraphRunCheck.ink(90, 8), new AlcGraphPins()), loud, 1600))), "another stroke, another vine");

        // ---- the brush that comes with Kinseam
        AlcGraph g = AlcGraph.read(AlcGraphBrushes.BUILT_IN.get("Vine nodes"));
        need(g.kept.isEmpty() && g.problems().isEmpty(), "Vine nodes reads without a word " + g.kept + g.problems());
        r = new AlcGraphRun(g, GraphRunCheck.ink(90, 7), new AlcGraphPins());
        l = play(r, loud, 9000);
        need(l.size() == 5 && r.trimmed().isEmpty(), "Vine nodes draws its five layers (" + l.size() + ")");
        System.exit(fails == 0 ? 0 : 1);
    }
}
