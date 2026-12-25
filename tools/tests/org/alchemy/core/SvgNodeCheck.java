package org.alchemy.core;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.List;

/** The My SVG node: an artist's drawing on every point, in its own colours or the Layer's */
public class SvgNodeCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        fails += ok ? 0 : 1;
    }

    /** 100 wide: a black head, a red body, black spots */
    static final String BUG = "svg s name = bug.svg\nsvg s #000000 255 M-30 0H30V-50H-30Z\nsvg s #d03020 255 M-50 -30H50V50H-50Z\nsvg s #000000 255 M-30 0H-10V20H-30ZM10 0H30V20H10Z\n";

    static String text(String svg, String more) {
        return "node pen pen 0 0\nnode al along 0 0\nset al.spacing = 30\nnode s mysvg 0 0\nnode l layer 0 0\nnode out brush 0 0\n" + svg
                + "wire pen.o -> al.a\nwire al.o -> s.a\nwire s.o -> l.a\nwire l.o -> out.1\n" + more;
    }

    static AlcGraphRun run(String t, AlcGraphParts.Ink ink) {
        return new AlcGraphRun(AlcGraph.read(t), ink, new AlcGraphPins());
    }

    /** a straight line, points 5 apart */
    static AlcGraphParts.Ink line(int n) {
        AlcGraphParts.Ink k = GraphRunCheck.ink(n, 7);
        for (int i = 0; i < n; i++) {
            k.xs[i] = 40 + i * 5;
            k.ys[i] = 200;
        }
        return k;
    }

    static List<AlcGraphRun.Piece> frame(AlcGraphRun r) {
        return GraphRunCheck.frame(r, new GraphRunCheck.Fake(), 100);
    }

    static String colours(List<AlcGraphRun.Piece> l) {
        StringBuilder b = new StringBuilder();
        for (AlcGraphRun.Piece p : l) {
            b.append(AlcGraph.hex(p.colour)).append(p.alpha == 255 ? "" : ":" + p.alpha).append(' ');
        }
        return b.toString().trim();
    }

    /** how one stroke draws over a few frames of music */
    static int hash(AlcGraph g) {
        AlcGraphParts.Ink k = GraphRunCheck.ink(90, 7);
        for (String s : AlcGraphRun.drawnSources(g)) {
            k.drawn.put(s, new float[90]);
        }
        AlcGraphRun r = new AlcGraphRun(g, k, new AlcGraphPins());
        GraphRunCheck.Fake m = new GraphRunCheck.Fake();
        int h = 0;
        for (int i = 0; i < 5; i++) {
            m.set("Kick", i % 3 / 2f);
            m.set("Bass", i / 5f);
            h = h * 31 + GraphRunCheck.print(GraphRunCheck.frame(r, m, 100)).hashCode();
        }
        return h;
    }

    public static void main(String[] args) {
        try {
            run();
        } catch (Throwable ex) {
            ex.printStackTrace(System.out);
            fails++;
        }
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }

    static void run() throws Exception {
        String three = "#000000 #d03020 #000000";
        List<AlcGraphRun.Piece> l = frame(run(text(BUG, ""), line(60)));
        need(colours(l).equals(three + " " + three + " " + three), "three sets of three colours, each whole: " + colours(l));

        // the ladybug on top hides the one below
        BufferedImage im = new BufferedImage(400, 400, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2 = im.createGraphics();
        g2.setColor(Color.WHITE);
        g2.fillRect(0, 0, 400, 400);
        for (AlcGraphRun.Piece p : frame(run(text(BUG, "set s.size = 100\nset al.spacing = 70\n"), line(20)))) {
            g2.setColor(p.colour);
            g2.fill(p.path);
        }
        // marks at 40 and 110: the left one's right spot is at 50-70, 200-220, under the right one's body (60-160)
        need(im.getRGB(56, 210) == 0xff000000 && im.getRGB(65, 210) == 0xffd03020 && im.getRGB(85, 210) == 0xff000000, "a drawing properly covers its neighbour, spots and all");

        // sets don't change as a stroke grows, copies included
        String mirror = text(BUG, "node m mirror 0 0\nset m.copies = 5\nwire pen.o -> m.a\nwire m.o -> al.a\n");
        AlcGraphNodes.Op a = opened(mirror, line(40), "s"), b = opened(mirror, line(60), "s");
        int na = a.marks.count(), nb = b.marks.count(), pa = na / 6, pb = nb / 6;
        boolean same = pa > 2 && pb > pa && na % 6 == 0 && nb % 6 == 0;
        for (int c = 0; same && c < 6; c++) {
            for (int i = 0; i < pa; i++) {
                same &= a.marks.set(c * pa + i) == i % 3 && b.marks.set(c * pb + i) == i % 3;
            }
        }
        need(same, "a mark stays in its set while the stroke grows, in every copy: " + pa + " then " + pb);

        // points that aren't in rows along a line
        for (String[] w : new String[][]{{"tips", "node g grow 0 0\nset g.seeds = 12\nset g.branches = 2\nwire pen.o -> g.a\nwire g.t -> s.a\n"},
            {"an area", "node ar area 0 0\nset ar.spacing = 14\nset ar.scatter = 0\nwire pen.o -> ar.a\nwire ar.o -> s.a\n"}}) {
            String t = text(BUG, w[1]).replace("wire al.o -> s.a\n", "");
            java.util.Map<String, Integer> first = new java.util.HashMap<String, Integer>();
            int[] of = new int[3];
            int kept = 0, moved = 0;
            for (int len : new int[]{60, 80}) {
                AlcGraphParts.Ink k = line(len);
                for (int i = 0; i < len; i++) {
                    k.ys[i] = 200 + (float) Math.sin(Math.PI * i / (len - 1)) * 120;
                    if (w[0].equals("tips")) {
                        k.ys[i] = 200;
                    }
                }
                AlcGraphNodes.Op o = opened(t, k, "s");
                AlcGraphParts.At p = new AlcGraphParts.At();
                for (int i = 0; i < o.marks.count(); i++) {
                    o.marks.at(i, p);
                    of[o.marks.set(i)]++;
                    Integer had = first.put(String.valueOf(p.id), o.marks.set(i));
                    kept += had == null ? 0 : 1;
                    moved += had != null && had != o.marks.set(i) ? 1 : 0;
                }
            }
            need(of[0] > 0 && of[1] > 0 && of[2] > 0 && kept > 5 && moved == 0, "on " + w[0] + " the marks are spread over the sets and stay in them: " + Arrays.toString(of) + " " + kept + " " + moved);
        }

        StringBuilder many = new StringBuilder();
        for (int i = 0; i < 25; i++) {
            many.append(String.format("svg s #%02x4080 255 M%d 0H%dV50H%dZ\n", i * 10, i * 40 - 500, i * 40 - 470, i * 40 - 500));
        }
        need(frame(run(text(many.toString(), ""), line(60))).size() == 25, "25 colours have room for one set only");

        // whose colour
        String part = "svg s layer 255 M-50 -50H50V50H-50Z\nsvg s #00ff00 128 M-10 -10H10V10H-10Z\n";
        l = frame(run(text(part, "set l.c1 = #123456\nset l.opacity = 128\n"), line(3)));
        need(colours(l).equals("#123456:128 #00ff00:64"), "a shape without a colour takes the Layer's; opacities multiply: " + colours(l));
        l = frame(run(text(part, "node gr gradient 0 0\nset gr.c1 = #ff0000\nset gr.c2 = #ff0000\nset gr.c3 = #ff0000\nwire gr.o -> l.c\n"), line(3)));
        need(colours(l).equals("#ff0000 #00ff00:128"), "and a colour node's: " + colours(l));
        AlcGraphPins pins = new AlcGraphPins();
        AlcGraphRun r = new AlcGraphRun(AlcGraph.read(text(part, "node cp cpin 0 0\nset cp.v = 1\nset cp.c = #0000ff\nwire cp.o -> l.c\n")), line(60), pins);
        l = frame(r);
        java.awt.geom.GeneralPath was = l.get(0).path;
        pins.setColour("cp", Color.YELLOW);
        l = frame(r);
        need(l.get(0).colour.equals(Color.YELLOW) && l.get(0).path == was && l.size() == 6, "a colour pin recolours it without drawing it again");
        l = frame(run(text(BUG, "set s.colours = layer\n"), line(60)));
        need(l.size() == 1 && !l.get(0).path.getBounds2D().isEmpty(), "Colours: Layer is one shape");
        l = frame(run(text(BUG, "set s.colours = layer\nnode pa palette 0 0\nwire pa.o -> l.c\n"), line(60)));
        need(l.size() > 2 && l.size() <= 5, "and a Palette gives each drawing its own: " + l.size());

        // where, how big, which way
        String one = "set al.spacing = 2000\nset s.size = 60\n";
        String box = "svg s #ff0000 255 M-50 -25H50V25H-50Z\n";
        AlcGraphParts.Ink down = line(60);
        for (int i = 0; i < 60; i++) {
            down.xs[i] = 200;
            down.ys[i] = 40 + i * 5;
        }
        Rectangle2D q = frame(run(text(box, one), down)).get(0).path.getBounds2D();
        need(Math.abs(q.getWidth() - 30) < 0.1 && Math.abs(q.getHeight() - 60) < 0.1, "it follows the line");
        q = frame(run(text(box, one + "set s.angle = upright\n"), down)).get(0).path.getBounds2D();
        need(Math.abs(q.getWidth() - 60) < 0.1 && Math.abs(q.getHeight() - 30) < 0.1, "or stands upright");
        q = frame(run(text(box, one + "set s.angle = upright\nset s.turn = 90\n"), down)).get(0).path.getBounds2D();
        need(Math.abs(q.getWidth() - 30) < 0.1, "Turn turns it");
        r = run(text(box, one + "node ki src-kick 0 0\nwire ki.o -> s.size\nnode ra src-random 0 0\nwire ra.o -> s.turn\nset s.turn = 300\n"), line(60));
        GraphRunCheck.Fake m = new GraphRunCheck.Fake();
        m.set("Kick", 1f);
        double big = area(GraphRunCheck.frame(r, m, 100));
        m.set("Kick", 0.5f);
        double half = area(GraphRunCheck.frame(r, m, 100));
        need(Math.abs(big / half - 4) < 0.05 && r.lives(), "the kick drives its size: " + big + " " + half);
        AlcGraphParts.Ink two = line(60);
        two.scale = 2;
        need(Math.abs(frame(run(text(box, one), two)).get(0).path.getBounds2D().getWidth() - 120) < 0.1, "the toolbar's Size scales it");

        // nothing, a tap, one place
        r = run(text("", ""), line(60));
        need(frame(r).isEmpty() && r.failed("s") == null && r.failed("l") == null, "no drawing yet: nothing draws, nothing breaks");
        l = frame(run(text(BUG, ""), line(1)));
        need(l.size() == 3 && sound(l), "a tap puts one down");
        AlcGraphParts.Ink still = line(30);
        Arrays.fill(still.xs, 100);
        need(sound(frame(run(text(BUG, ""), still))), "a stroke that never moved has no bad numbers");

        // limits
        StringBuilder lots = new StringBuilder();
        for (int i = 0; i < 600; i++) {
            lots.append("svg s #ff0000 255 M").append(i % 30 * 30 - 450).append(' ').append(i / 30 * 30 - 300).append("h20v20h-20z\n");
        }
        long longest = Math.max(1, AlcPerfGuard.get().getLongestStroke());
        r = run(text(lots.toString(), "set al.spacing = 5\n"), line(200));
        frame(r);
        need(r.trimmed().get("s") != null && r.trimmed().get("s") == 5 * longest && r.op("s").marks.count() == Math.min(5 * longest, r.op("al").points.n),
                "600 shapes a mark: " + 5 * longest + " marks, and it says so " + r.trimmed());

        // the drawing is changed while strokes are on the canvas
        AlcGraph g = AlcGraph.read(text(BUG, ""));
        r = new AlcGraphRun(g, line(60), new AlcGraphPins());
        String before = GraphRunCheck.print(frame(r));
        g.node("s").drawing = null;
        r.ink.n = 59;
        frame(r);
        r.ink.n = 60;
        need(GraphRunCheck.print(frame(r)).equals(before), "a stroke keeps the drawing it was made with");

        // Ladybugs
        AlcGraph lady = AlcGraph.read(AlcGraphBrushes.BUILT_IN.get("Ladybugs"));
        AlcDrawing bug = lady.node("s").drawing;
        need(lady.problems().isEmpty() && lady.kept.isEmpty() && bug.parts.size() == 4 && bug.shapes == 5, "Ladybugs reads: " + bug.size());
        need(bug.parts.get(1).path.contains(-0.1, 0) && bug.parts.get(2).path.contains(0.09, 0.15) && !bug.parts.get(2).path.contains(0.2, 0.05), "its body and its spots are where they belong");
        r = new AlcGraphRun(lady, line(100), new AlcGraphPins());
        need(frame(r).size() == 13 && r.lives(), "and draws: a stem, and three sets of four colours");

        // the brushes there were
        String[] names = {"Night Vine", "Kick Mirror", "Colour Play", "Pressure Drives Everything"};
        int[] drew = {-1250900051, -488139701, -1383199355, 1010683570};
        for (int i = 0; i < names.length; i++) {
            need(hash(AlcGraph.read(AlcGraphBrushes.BUILT_IN.get(names[i]))) == drew[i], names[i] + " draws as it did");
        }
    }

    static AlcGraphNodes.Op opened(String t, AlcGraphParts.Ink k, String id) {
        AlcGraphRun r = run(t, k);
        frame(r);
        return r.op(id);
    }

    static double area(List<AlcGraphRun.Piece> l) {
        double[] c = new double[6];
        double s = 0, px = 0, py = 0, sx = 0, sy = 0;
        for (java.awt.geom.PathIterator it = l.get(0).path.getPathIterator(null); !it.isDone(); it.next()) {
            int k = it.currentSegment(c);
            if (k == 0) {
                sx = px = c[0];
                sy = py = c[1];
                continue;
            }
            double x = k == 4 ? sx : c[0], y = k == 4 ? sy : c[1];
            s += px * y - x * py;
            px = x;
            py = y;
        }
        return Math.abs(s / 2);
    }

    static boolean sound(List<AlcGraphRun.Piece> l) {
        for (AlcGraphRun.Piece p : l) {
            Rectangle2D b = p.path.getBounds2D();
            if (!(Math.abs(b.getX() + b.getY() + b.getWidth() + b.getHeight()) < 1e6)) {
                return false;
            }
        }
        return true;
    }
}
