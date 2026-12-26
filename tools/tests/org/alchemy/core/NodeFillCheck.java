// needs module: brushLab
package org.alchemy.core;

import java.awt.Color;
import java.awt.event.MouseEvent;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Fill for node brushes: a pen that closes its loop or taps, Fill lines, rows and edges, colours in steps, and brushes with their own Fill converted */
public class NodeFillCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static AlcModule lab;

    /** pen > one node > layer > brush. pen: its settings; more: other lines */
    static String brush(String pen, String type, String set, String more) {
        StringBuilder b = new StringBuilder("nodebrush = 1\nnode pen pen 0 0\n");
        for (String s : pen.split("; *")) {
            b.append(s.length() == 0 ? "" : "set pen." + s + "\n");
        }
        boolean points = "area".equals(type);
        b.append("node x ").append(type).append(" 0 0\nwire pen.o -> x.a\n");
        for (String s : set.split("; *")) {
            b.append(s.length() == 0 ? "" : "set x." + s + "\n");
        }
        b.append(points ? "node d dots 0 0\nset d.size = 10\nwire x.o -> d.a\n" : "");
        return b.append("node l layer 0 0\nwire ").append(points ? "d" : "x").append(".o -> l.a\nnode out brush 0 0\nwire l.o -> out.1\n").append(more).toString();
    }

    static final float[][] BOX = new float[81][];

    static {
        for (int k = 0; k <= 80; k++) {   // most of a square 200 a side, from (200, 100); the pen lifts 40 short of where it started
            float d = k * 9.5f;
            BOX[k] = d < 200 ? new float[]{200 + d, 100} : d < 400 ? new float[]{400, d - 100} : d < 600 ? new float[]{800 - d, 300} : new float[]{200, 900 - d};
        }
    }

    static GraphStrokeCheck.Bench bench(String text) throws Exception {
        GraphStrokeCheck.Bench b = new GraphStrokeCheck.Bench(lab, "x", text);
        b.box.canvas.clear();
        return b;
    }

    static void point(GraphStrokeCheck.Bench b, int kind, float x, float y) {
        AlcTime.setVirtual(GraphStrokeCheck.Bench.now += 16);
        b.box.pen(kind, x, y, 1);
    }

    static void box(GraphStrokeCheck.Bench b, boolean lift) {
        for (int k = 0; k < BOX.length; k++) {
            point(b, k == 0 ? MouseEvent.MOUSE_PRESSED : MouseEvent.MOUSE_DRAGGED, BOX[k][0], BOX[k][1]);
        }
        if (lift) {
            point(b, MouseEvent.MOUSE_RELEASED, BOX[80][0], BOX[80][1]);
        }
    }

    static List<AlcShape> all(GraphStrokeCheck.Bench b) {
        List<AlcShape> l = new ArrayList<AlcShape>();
        for (AlcShape s : b.shapes()) {
            if (s.getPath().getCurrentPoint() != null) {
                l.add(s);
            }
        }
        for (AlcShape s : b.box.canvas.createShapes) {
            if (s.getPath().getCurrentPoint() != null) {
                l.add(s);
            }
        }
        return l;
    }

    static Area area(List<AlcShape> l) {
        Area a = new Area();
        for (AlcShape s : l) {
            a.add(new Area(s.getPath()));
        }
        return a;
    }

    /** the box drawn with a brush: its shapes after the lift */
    static List<AlcShape> drawn(String text) throws Exception {
        GraphStrokeCheck.Bench b = bench(text);
        box(b, true);
        List<AlcShape> l = all(b);
        b.close();
        return l;
    }

    static List<AlcShape> drawn(AlcRecipe r) throws Exception {
        GraphStrokeCheck.Bench b = bench(GraphStrokeCheck.STILL);
        AlcRecipes.sandboxRecipe = r;
        box(b, true);
        List<AlcShape> l = all(b);
        b.close();
        return l;
    }

    static int bits(GeneralPath p) {
        int n = 0;
        for (java.awt.geom.PathIterator it = p.getPathIterator(null); !it.isDone(); it.next()) {
            n += it.currentSegment(new double[6]) == java.awt.geom.PathIterator.SEG_MOVETO ? 1 : 0;
        }
        return n;
    }

    static String show(Rectangle2D r) {
        return Math.round(r.getX()) + "," + Math.round(r.getY()) + " " + Math.round(r.getWidth()) + "x" + Math.round(r.getHeight());
    }

    static void pens() throws Exception {
        String ring = brush("fill = close the loop", "ribbon", "width = 6", "");
        GraphStrokeCheck.Bench b = bench(ring);
        box(b, false);
        need(!area(all(b)).contains(200, 125), "Close the loop: open while the pen is down");
        point(b, MouseEvent.MOUSE_RELEASED, BOX[80][0], BOX[80][1]);
        Area a = area(all(b));
        need(a.contains(200, 125) && !a.contains(300, 200), "closed once it lifts, and still a line");
        b.close();
        need(!area(drawn(brush("", "ribbon", "width = 6", ""))).contains(200, 125), "Draw: a line stays open");
        // a tap
        b = bench(brush("fill = tap to fill", "shape", "", ""));
        AlcShape wall = new AlcShape(new GeneralPath(new Ellipse2D.Float(200, 100, 200, 200)), Color.WHITE, 255, AlcConstants.STYLE_STROKE, 4);
        b.box.canvas.shapes.add(wall);
        point(b, MouseEvent.MOUSE_PRESSED, 300, 200);
        point(b, MouseEvent.MOUSE_DRAGGED, 340, 230);
        point(b, MouseEvent.MOUSE_RELEASED, 340, 230);
        List<AlcShape> l = all(b);
        l.remove(wall);
        Rectangle2D r = l.isEmpty() ? new Rectangle2D.Double() : l.get(0).getPath().getBounds2D();
        need(l.size() == 1 && Math.abs(r.getWidth() - 197) < 6 && l.get(0).getPath().contains(230, 200), "Tap to fill: the circle it was tapped in, filled (" + l.size() + ": " + show(r) + ")");
        int was = b.shapes().size();
        point(b, MouseEvent.MOUSE_PRESSED, 20, 20);
        point(b, MouseEvent.MOUSE_RELEASED, 20, 20);
        need(b.shapes().size() == was, "a tap outside it draws nothing");
        b.close();
        // a ring with a hole: the hole stays open
        b = bench(brush("fill = tap to fill", "shape", "", ""));
        b.box.canvas.shapes.add(wall);
        AlcShape in = new AlcShape(new GeneralPath(new Ellipse2D.Float(270, 170, 60, 60)), Color.WHITE, 255, AlcConstants.STYLE_STROKE, 4);
        b.box.canvas.shapes.add(in);
        point(b, MouseEvent.MOUSE_PRESSED, 230, 200);
        point(b, MouseEvent.MOUSE_RELEASED, 230, 200);
        l = all(b);
        l.remove(wall);
        l.remove(in);
        need(l.size() == 1 && l.get(0).getPath().contains(240, 200) && !l.get(0).getPath().contains(300, 200), "a hole in what was tapped stays empty");
        b.close();
        // one pen closes, the other doesn't
        l = drawn("nodebrush = 1\nnode pen pen 0 0\nset pen.fill = close the loop\nnode p2 pen 0 0\nnode s shape 0 0\nwire pen.o -> s.a\nnode r ribbon 0 0\nwire p2.o -> r.a\nnode l layer 0 0\nnode l2 layer 0 0\n"
                + "wire s.o -> l.a\nwire r.o -> l2.a\nnode out brush 0 0\nwire l.o -> out.1\nwire l2.o -> out.2\n");
        need(l.size() == 2, "two pens in one brush: a fill and its line (" + l.size() + ")");
    }

    static void lines() throws Exception {
        Area box = new Area(new Rectangle2D.Double(199.5, 99.5, 201, 201));
        GeneralPath p = drawn(brush("fill = close the loop", "hatch", "rows = 20; width = 4", "")).get(0).getPath();
        need(bits(p) == 10, "Fill lines: a line every 20 px across 200 (" + bits(p) + ")");
        Area out = new Area(p);
        out.subtract(box);
        need(out.isEmpty() && Math.abs(p.getBounds2D().getWidth() - 200) < 1.5, "from edge to edge, and none outside (" + show(p.getBounds2D()) + ")");
        need(bits(drawn(brush("fill = close the loop", "hatch", "rows = 40; width = 4", "")).get(0).getPath()) <= 6, "twice as far apart, half as many");
        need(bits(drawn(brush("fill = close the loop", "hatch", "rows = 20; width = 2; count = 3; gap = 5", "")).get(0).getPath()) == 30, "three lines a row");
        p = drawn(brush("fill = close the loop", "hatch", "rows = 20; width = 4; angle = 90", "")).get(0).getPath();
        need(p.contains(250, 200) != p.contains(260, 200) && p.contains(250, 150) == p.contains(250, 220), "at 90 degrees they stand up");
        p = drawn(brush("fill = close the loop", "hatch", "rows = 20; width = 4; wave = 6; wavelength = 60", "")).get(0).getPath();
        Set<Boolean> along = new HashSet<Boolean>();
        for (int x = 210; x < 390; x += 3) {
            along.add(p.contains(x, 210));
        }
        out = new Area(p);
        out.subtract(box);
        Rectangle2D over = out.getBounds2D();
        need(along.size() == 2 && over.getWidth() * over.getHeight() < 2, "Wave bends them, still inside (" + show(over) + ")");
        // the bass bends the hatching
        GraphStrokeCheck.Bench b = bench(brush("fill = close the loop", "hatch", "rows = 20; width = 4; wave = 12; wavelength = 60", "node k src-kick 0 0\nwire k.o -> x.wave\n"));
        box(b, true);
        b.frame();
        double still = all(b).get(0).getPath().getBounds2D().getHeight();
        String before = String.valueOf(points(all(b).get(0).getPath()));
        b.music.set("Kick", 1);
        b.frames(3);
        need(!before.equals(String.valueOf(points(all(b).get(0).getPath()))), "a wire into Wave moves them with the music (" + still + ")");
        b.close();
        // rows take turns with a colour node
        List<AlcShape> l = drawn(brush("fill = close the loop", "hatch", "rows = 20; width = 4", "node c ramp 0 0\nset c.by = in turn\nwire c.o -> l.c\n"));
        need(l.size() == 3, "each row can have its own colour (" + l.size() + ")");
        for (String odd : new String[]{"NaN", "-1e9", "1e30", "0"}) {
            for (String k : new String[]{"rows", "angle", "width", "count", "gap", "wave", "wavelength"}) {
                for (AlcShape s : drawn(brush("fill = close the loop", "hatch", "wave = 5; " + k + " = " + odd, ""))) {
                    for (float f : points(s.getPath())) {
                        if (Float.isNaN(f) || Float.isInfinite(f)) {
                            need(false, k + " = " + odd);
                            return;
                        }
                    }
                }
            }
        }
        need(true, "odd numbers draw nothing odd");
    }

    static List<Float> points(GeneralPath p) {
        List<Float> l = new ArrayList<Float>();
        float[] c = new float[6];
        for (java.awt.geom.PathIterator it = p.getPathIterator(null); !it.isDone(); it.next()) {
            int k = it.currentSegment(c);
            for (int i = 0; i < (k == 4 ? 0 : k == 3 ? 6 : k == 2 ? 4 : 2); i++) {
                l.add(c[i]);
            }
        }
        return l;
    }

    static void areas() throws Exception {
        int same = bits(drawn(brush("fill = close the loop", "area", "spacing = 20", "")).get(0).getPath());
        int wide = bits(drawn(brush("fill = close the loop", "area", "spacing = 20; rows = 40", "")).get(0).getPath());
        need(same >= 95 && same <= 105 && wide >= 45 && wide <= 55, "Points in an area: Rows sets how far apart the rows are (" + same + ", " + wide + ")");
        Area box = new Area(new Rectangle2D.Double(199.5, 99.5, 201, 201)), out = new Area(drawn(brush("fill = close the loop", "area", "spacing = 13", "")).get(0).getPath());
        out.subtract(box);
        need(!out.isEmpty(), "marks reach over the edge");
        out = new Area(drawn(brush("fill = close the loop", "area", "spacing = 13; trim = trimmed", "")).get(0).getPath());
        out.subtract(box);
        need(out.isEmpty(), "or are trimmed at it (" + show(out.getBounds2D()) + ")");
    }

    static void shapes() throws Exception {
        String ramp = "node c ramp 0 0\nset c.colours = 3\nwire c.o -> l.c\n";
        need(drawn(brush("fill = close the loop", "shape", "", ramp)).size() == 1, "a Shape has one colour, as it had");
        List<AlcShape> l = drawn(brush("fill = close the loop", "shape", "blend = across it", ramp));
        need(l.size() == 8, "Blend lays a Ramp across it in the toolbar's Steps (" + l.size() + ")");
        l = drawn(brush("fill = close the loop", "shape", "blend = across it; steps = 5", ramp));
        need(l.size() == 5 && Math.abs(l.get(0).getPath().getBounds2D().getWidth() - 40) < 4 && l.get(0).getColor().getRGB() == 0xff2f5fa8 && l.get(4).getColor().getRGB() == 0xffffd257,
                "or in its own, from the first colour to the last (" + l.size() + ")");
        l = drawn(brush("fill = close the loop", "shape", "blend = across it; steps = 5; angle = 90", ramp));
        need(l.size() == 5 && Math.abs(l.get(0).getPath().getBounds2D().getHeight() - 40) < 4, "at its Angle");
        l = drawn(brush("fill = close the loop", "shape", "blend = across it", ramp.replace("colours = 3", "colours = 2")));
        need(l.size() == 1 && l.get(0).getGradientPaint() != null, "two colours blend smoothly");
        l = drawn(brush("fill = close the loop", "shape", "blend = across it; steps = 6", "node c ramp 0 0\nset c.from = rainbow\nwire c.o -> l.c\n"));
        need(l.size() == 6, "a rainbow too (" + l.size() + ")");
        GraphStrokeCheck.Bench b = bench(brush("fill = close the loop", "shape", "under = a line; width = 6", ""));
        box(b, false);
        boolean open = !area(all(b)).contains(300, 200) && area(all(b)).contains(300, 100);
        point(b, MouseEvent.MOUSE_RELEASED, BOX[80][0], BOX[80][1]);
        need(open && area(all(b)).contains(300, 200), "While drawing, a line: it fills when the pen lifts");
        b.close();
    }

    /** a brush with its own Fill and its nodes: "" the same from the lift on. under: under the pen too */
    static void converts() throws Exception {
        String[][] all = {{"ribbon", ""}, {"ribbon", "colour = along"}, {"ribbon", "colour = across"}, {"ribbon", "colour = inward"}, {"ribbon", "colour = tint"}, {"ribbon", "colour = along; gradient = Sunset"},
            {"shape", ""}, {"shape", "colour = along"}, {"lines", ""}, {"lines", "colour = along"}, {"lines", "colour = across; count = 4"}, {"lines", "colour = random"}, {"lines", "colour = palette"},
            {"dots", "size = 9"}, {"dots", "size = 9; colour = along"}, {"dots", "size = 9; colour = random"}, {"dots", "size = 9; colour = tint"}, {"dots", "size = 9; colour = across"},
            {"dots", "size = 9; scatter = 8; stretch = 2"}, {"dots", "size = 9; colour = palette"}, {"stamps", "size = 20; spin = 90"}, {"stamps", "size = 20; colour = along; rough = 30"},
            {"cells", ""}, {"cells", "colour = along"}, {"contours", ""}, {"contours", "colour = inward"}, {"grow", ""}, {"emit", ""}};
        for (String[] k : all) {
            for (String tool : new String[]{"", "toolbar.angle = 30\ntoolbar.rows = 20\ntoolbar.steps = 11\n"}) {
                StringBuilder t = new StringBuilder("name = F\nfill = loop\npath.smooth = 40\npath.taper = 50\n" + tool + "layer = " + k[0] + "\n");
                for (String s : k[1].split("; *")) {
                    t.append(s.length() == 0 ? "" : "L1." + s + "\n");
                }
                AlcRecipe r = AlcRecipe.parse(t.toString());
                String why = AlcGraphConvert.why(r), what = k[0] + " " + k[1] + (tool.length() > 0 ? ", with its own Fill settings" : "");
                if (why.length() > 0) {
                    need(false, what + " converts: " + why);
                    continue;
                }
                AlcRecipe n = AlcRecipe.parse(AlcGraphConvert.convert(r, "F nodes").recipe.write());
                for (int size : new int[]{100, 150}) {
                    NodeGrowthCheck.size = size;
                    String d = NodeConvertCheck.differ(lab, r, n);
                    if (size == 100 || d.length() > 0) {
                        need(d.length() == 0, what + " draws the same as nodes. " + d);
                    }
                }
            }
        }
        NodeGrowthCheck.size = 100;
        need(AlcGraphConvert.why(AlcRecipe.parse("name = F\nfill = loop\ntoolbar.outline = 1\nlayer = ribbon\n")).contains("Outline"), "one that keeps its line on top (Outline) is refused, and says so");
        // tapped in a circle on the canvas
        for (String type : new String[]{"ribbon\nL1.colour = along", "lines", "dots\nL1.colour = along", "cells", "contours", "grow"}) {
            AlcRecipe r = AlcRecipe.parse("name = F\nfill = tap\npath.smooth = 40\nlayer = " + type + "\n");
            List<List<NodeGrowthCheck.Shape>> two = new ArrayList<List<NodeGrowthCheck.Shape>>();
            for (AlcRecipe q : new AlcRecipe[]{r, AlcRecipe.parse(AlcGraphConvert.convert(r, "F nodes").recipe.write())}) {
                GraphStrokeCheck.Bench.now = 9000000;
                GraphStrokeCheck.Bench b = bench(GraphStrokeCheck.STILL);
                AlcRecipes.sandboxRecipe = q;
                b.box.canvas.shapes.add(new AlcShape(new GeneralPath(new Ellipse2D.Float(200, 100, 200, 200)), Color.WHITE, 255, AlcConstants.STYLE_STROKE, 4));
                point(b, MouseEvent.MOUSE_PRESSED, 300, 200);
                point(b, MouseEvent.MOUSE_RELEASED, 300, 200);
                b.frames(3);
                two.add(NodeGrowthCheck.shapes(b.box.canvas));
                b.close();
            }
            String d = NodeGrowthCheck.differ(two.get(0), two.get(1));
            need(d.length() == 0 && two.get(0).size() > 1, "tapped, " + type.replace('\n', ' ') + " is the same as nodes (" + two.get(0).size() + ") " + d);
        }
        AlcRecipe some = AlcRecipe.parse("name = V\nfill = loop\nlayer = dots\nL1.size = 9\nlayer = ribbon\nvariation = Line\n[Line] fill = off\n");
        AlcGraphConvert.Result both = AlcGraphConvert.convert(some, "V nodes");
        need(both.left.isEmpty(), "a variation that doesn't fill comes along: " + both.left);
        AlcRecipe nodes = AlcRecipe.parse(both.recipe.write());
        String differ = both.left.isEmpty() ? NodeConvertCheck.differ(lab, some.resolve("Line"), nodes.resolve("Line")) : "";
        need(differ.length() == 0, "and draws its line. " + differ);
        AlcRecipe tap = AlcGraphConvert.convert(AlcRecipe.parse("name = F\nfill = tap\ntoolbar.gap = 9\nlayer = cells\n"), "F nodes").recipe;
        need(tap.write().contains("fill = tap to fill") && tap.write().contains("gap = 9"), "a tap stays a tap, with its Gap");
    }

    /** the gradient there and back, on sliders and nodes */
    static void pong() throws Exception {
        need(AlcLab.pingPong(java.util.Arrays.asList(Color.RED, Color.GREEN, Color.BLUE), 2).size() == 9, "three colours twice there and back");
        AlcRecipe r = AlcRecipe.parse("name = P\nlayer = lines\nL1.colour = along\nL1.pingpong = twice\n");
        need(r.write().contains("L1.pingpong = twice") && AlcRecipe.parse(r.write()).layers[0].pingpong.equals("twice") && !AlcRecipe.parse("name = P\nlayer = lines\n").write().contains("pingpong"),
                "it is saved with the brush, and only when it is on");
        String two = "\nL1.gradient = two:#ff0000,#0000ff\n";
        for (String type : new String[]{"ribbon", "lines", "shape", "dots", "cells", "contours", "grow"}) {
            for (String fill : new String[]{"", "fill = loop\n"}) {
                for (String c : new String[]{"along", "across", "inward"}) {
                    r = AlcRecipe.parse("name = P\n" + fill + "toolbar.steps = 9\nlayer = " + type + "\nL1.colour = " + c + two + "L1.pingpong = once\n");
                    AlcRecipe n = AlcRecipe.parse(AlcGraphConvert.convert(r, "P nodes").recipe.write());
                    String d = NodeConvertCheck.differ(lab, r, n), what = type + " " + c + (fill.length() > 0 ? ", filled" : "");
                    List<AlcShape> l = drawn(r);
                    boolean line = one(type, "ribbon lines shape");
                    if ("along".equals(c) && line || "inward".equals(c) && one(type, "ribbon shape")) {
                        Color first = l.get(0).getColor(), mid = l.get(l.size() / 2).getColor(), last = l.get(l.size() - 1).getColor();
                        need((l.size() == 9 || "inward".equals(c) && l.size() > 2) && first.equals(last) && first.equals(Color.RED) && mid.equals(Color.BLUE), what + ": red, blue, red (" + l.size() + ": " + first + ", " + mid + ", " + last + ")");
                    }
                    need(d.length() == 0, "ping pong: " + what + " is the same as nodes. " + d);
                }
            }
        }
        List<AlcShape> l = drawn(brush("fill = close the loop", "shape", "blend = across it; steps = 9", "node c ramp 0 0\nset c.from = rainbow\nset c.pingpong = once\nwire c.o -> l.c\n"));
        need(l.size() == 9 && l.get(0).getColor().equals(l.get(8).getColor()) && !l.get(0).getColor().equals(l.get(4).getColor()), "a rainbow goes back too (" + l.size() + ")");
        AlcRecipes.save(AlcRecipe.parse("name = Pong\nlayer = ribbon\nL1.colour = along\n"));
        AlcBrushLabWindow w = AlcBrushLabWindow.forTest();
        w.load("Pong");
        w.selectItem("Layer 1");
        w.choose("Ping pong", "once");
        need(w.working().layers[0].pingpong.equals("once"), "the Lab has it under Gradient");
        w.dispose();
        AlcRecipes.delete("Pong");
    }

    static boolean one(String s, String of) {
        return (" " + of + " ").contains(" " + s + " ");
    }

    static void check() throws Exception {
        pens();
        lines();
        areas();
        shapes();
        converts();
        pong();
    }

    public static void main(String[] args) throws Exception {
        System.setProperty("kinseam.brushesDir", java.nio.file.Files.createTempDirectory("brushes").toFile().getPath());
        lab = ListShapesCheck.lab();
        javax.swing.SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                AlcRecipes.sandboxSeed = 42L;
                try {
                    check();
                } catch (Exception ex) {
                    ex.printStackTrace(System.out);
                    fails++;
                }
            }
        });
        System.out.println(fails == 0 ? "OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
