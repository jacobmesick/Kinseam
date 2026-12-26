package org.alchemy.core;

import java.awt.Color;
import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Random;

/** An artist's drawing: fitted, gathered into parts, right where shapes overlap, and saved in the brush */
public class DrawingCheck {

    static int fails;

    /** this thread's own time at work, ns: other programs running don't count */
    static long cpu() {
        return java.lang.management.ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime();
    }

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        fails += ok ? 0 : 1;
    }

    static AlcDrawing draw(String body) throws Exception {
        return AlcDrawing.from(SvgCheck.in(body), "a.svg");
    }

    static String rect(int x, int y, int w, int h, String fill) {
        return "<rect x='" + x + "' y='" + y + "' width='" + w + "' height='" + h + "' fill='" + fill + "'/>";
    }

    static AlcGraph brush(AlcDrawing d) {
        AlcGraph g = AlcGraph.read(AlcGraphBrushes.START + "node s1 mysvg 0 0\n");
        g.node("s1").drawing = d;
        return g;
    }

    static boolean same(GeneralPath a, GeneralPath b, float by) {
        java.awt.geom.PathIterator x = a.getPathIterator(null), y = b.getPathIterator(null);
        float[] p = new float[6], q = new float[6];
        for (; !x.isDone() && !y.isDone(); x.next(), y.next()) {
            if (x.currentSegment(p) != y.currentSegment(q)) {
                return false;
            }
            for (int i = 0; i < 6; i++) {
                if (Math.abs(p[i] - q[i]) > by) {
                    return false;
                }
            }
        }
        return x.isDone() && y.isDone();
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

    static final String RED = "#ff0000", BLUE = "#0000ff";

    static void run() throws Exception {
        AlcDrawing d = draw(rect(50, 20, 200, 100, RED));
        Rectangle2D r = d.whole.getBounds2D();
        need(Math.abs(r.getWidth() - 1) < 1e-4 && Math.abs(r.getHeight() - 0.5) < 1e-4 && Math.abs(r.getCenterX()) < 1e-4 && Math.abs(r.getCenterY()) < 1e-4,
                "centred, the longer side 1: " + r);
        d = draw(rect(0, 0, 9, 9, RED) + rect(20, 0, 9, 9, RED) + rect(40, 0, 9, 9, BLUE) + rect(60, 0, 9, 9, RED));
        need(d.parts.size() == 3 && d.shapes == 4 && d.note.isEmpty() && Color.BLUE.equals(d.parts.get(1).colour), "neighbours of one colour are one part");

        // overlaps and holes
        String ring = "M0 0H100V100H0ZM25 25H75V75H25Z";
        d = draw("<path fill-rule='evenodd' d='" + ring + "'/>");
        GeneralPath p = d.parts.get(0).path;
        need(p.getWindingRule() == GeneralPath.WIND_NON_ZERO && !p.contains(0, 0) && p.contains(-0.4, 0), "an even-odd hole stays a hole");
        GeneralPath two = new GeneralPath(p);
        two.append(p.createTransformedShape(java.awt.geom.AffineTransform.getTranslateInstance(0.1, 0)), false);
        need(two.contains(-0.35, 0) && !two.contains(0.05, 0), "where two marks overlap it is filled, not punched out");
        StringBuilder many = new StringBuilder("M0 0");
        for (int i = 1; i <= 200; i++) {
            many.append("L").append(i / 2f).append(" 0");
        }
        many.append("V100H0ZM25 25H75V75H25ZM40 40H60V60H40Z");
        for (int i = 0; i < 40; i++) {
            many.append("M").append(1 + i % 20).append(' ').append(30 + i / 20).append("h.4v.4h-.4z");
        }
        d = draw("<path fill-rule='evenodd' d='" + many + "'/>");
        p = d.parts.get(0).path;
        need(d.points > 300 && !p.contains(-0.2, -0.2) && p.contains(0, 0) && p.contains(-0.4, 0.4), "and in a long shape, with an island in the hole: " + d.points);
        d = draw("<path fill='" + RED + "' d='M0 0H60V60H0Z'/><path fill='" + RED + "' d='M40 0V60H100V0Z'/>");
        need(d.parts.size() == 1 && d.parts.get(0).path.contains(0, 0), "two shapes of one colour drawn opposite ways don't cut a hole");
        d = draw("<path fill='" + RED + "' d='M0 0C0 50 100 50 100 0Q50 -20 0 0ZM30 5C40 9 60 9 70 5Z'/>");
        GeneralPath raw = AlcSvg.parsePath("M0 0C0 50 100 50 100 0Q50 -20 0 0ZM30 5C40 9 60 9 70 5Z");
        Rectangle2D rb = raw.getBounds2D();
        int wrong = 0;
        for (int i = 0; i < 2000; i++) {
            double x = (i % 50 + 0.37) * 2, y = -20 + (i / 50 + 0.41) * 1.6;
            wrong += raw.contains(x, y) == d.whole.contains((x - rb.getCenterX()) / 100, (y - rb.getCenterY()) / 100) ? 0 : 1;
        }
        need(wrong < 8, "turning a curved shape round keeps its form: " + wrong + " of 2000 differ");

        // the slow ones
        Random rnd = new Random(1);
        StringBuilder tangle = new StringBuilder("M0 0");
        for (int i = 0; i < 19000; i++) {
            tangle.append('L').append(rnd.nextInt(1000)).append(' ').append(rnd.nextInt(1000));
        }
        long[] t = {cpu(), 0, 0, 0};
        need(draw("<path fill-rule='evenodd' d='" + tangle + "Z'/>") != null, "a tangle of 19,000 lines is read");
        t[1] = cpu();
        StringBuilder bits = new StringBuilder();
        for (int i = 0; i < 4900; i++) {
            bits.append("M").append(i % 70).append(' ').append(i / 70).append("h.5v.5z");
        }
        draw("<path fill-rule='evenodd' d='" + bits + "'/>");
        t[2] = cpu();
        StringBuilder sixty = new StringBuilder();
        for (int k = 0; k < 66; k++) {
            sixty.append("<path fill-rule='evenodd' d='M0 0");
            for (int i = 0; i < 290; i++) {
                sixty.append('L').append(rnd.nextInt(1000)).append(' ').append(rnd.nextInt(1000));
            }
            sixty.append("Z'/>");
        }
        draw(sixty.toString());
        t[3] = cpu();
        for (int i = 0; i < 3; i++) {
            long ms = (t[i + 1] - t[i]) / 1000000;
            need(ms < 2000, new String[]{"the tangle", "4,900 bits", "66 small tangles"}[i] + " within 2 s of work: " + ms + " ms");
        }

        // too many colours
        StringBuilder l = new StringBuilder();
        for (int i = 0; i < 70; i++) {
            l.append(rect(i * 10, 0, 9, 9, String.format("#%02x%02x%02x", i * 3, 255 - i * 3, i % 2 * 200)));
        }
        d = draw(l.toString());
        need(d.parts.size() == 64 && d.shapes == 70 && d.note.equals("Parts 65 to 70 were joined to the nearest colour."), "70 colours: " + d.parts.size() + ". " + d.note);
        need(draw(rect(0, 0, 9, 9, RED) + "<text>a</text><image/>").note.equals("Left out: text and pictures."), "what was left out is said");

        // saved
        String all = "<g opacity='.5'>" + rect(0, 0, 80, 30, RED) + "</g>" + "<path d='" + ring + "' fill-rule='evenodd' stroke='#123456' stroke-width='7'/>"
                + "<circle cx='50' cy='50' r='33.3'/><path fill='" + BLUE + "' d='M1.234 5.678C3 9 80 70 90 10Q50 -20 1.234 5.678Z'/>" + l;
        d = draw(all);
        AlcGraph g = brush(d);
        String text = g.write("X");
        AlcGraph h = AlcGraph.read(text);
        need(h.write("X").equals(text) && h.kept.isEmpty() && h.problems().isEmpty(), "a drawing is saved in the brush and reads back the same");
        AlcDrawing e = h.node("s1").drawing;
        boolean ok = e.parts.size() == d.parts.size() && e.shapes == d.shapes && e.points == d.points && e.name.equals("a.svg");
        for (int i = 0; ok && i < d.parts.size(); i++) {
            ok = d.parts.get(i).looks(e.parts.get(i).colour, e.parts.get(i).alpha) && same(d.parts.get(i).path, e.parts.get(i).path, 0);
        }
        need(ok, "and draws exactly the same");
        need(g.copy().node("s1").drawing == d && g.copy().write("X").equals(text), "a copy of the brush shares it");
        need(AlcDrawing.from(SvgCheck.in(rect(0, 0, 9, 9, RED)), "a\nb = c" + SvgCheck.many("x", 200)).lines("s1").get(0).matches("svg s1 name = a b = cx{33}"), "a long or odd file name is tidied");

        // by hand, or by Claude: any path data, any size
        h = AlcGraph.read(AlcGraphBrushes.START + "svg s1 #FF0000 255 m10,10 h200 v100 a5 5 0 0110 0 z\nnode s1 mysvg 0 0\nsvg s1 layer 90 M0 0L10 0L10 10Z\n");
        e = h.node("s1").drawing;
        need(e != null && e.parts.size() == 2 && e.parts.get(1).colour == null && e.parts.get(1).alpha == 90 && Math.abs(e.whole.getBounds2D().getWidth() - 1) < 1e-3
                && AlcGraph.read(h.write("X")).write("X").equals(h.write("X")), "plain path data at any size, before or after its node");

        // damaged
        StringBuilder b = new StringBuilder(AlcGraphBrushes.START + "node s1 mysvg 0 0\nnode r9 ribbon 0 0\nsvg s1 #ff0000 255 M0 0H9V9Z\n");
        String[] no = {"svg s1 #ff00 255 M0 0H9V9Z", "svg s1 #ff0000 x M0 0H9V9Z", "svg s1 #ff0000 255 M0 0L1e39 5L4 4Z", "svg s1 #ff0000 255", "svg s1 #ff0000 255 M0 0 L 5 L 5", "svg s1 #ff0000 255 L5 5",
            "svg zz #ff0000 255 M0 0H9V9Z", "svg r9 #ff0000 255 M0 0H9V9Z", "svg s1", "svg"};
        for (String n : no) {
            b.append(n).append('\n');
        }
        h = AlcGraph.read(b.toString());
        need(h.node("s1").drawing != null && h.node("s1").drawing.shapes == 1 && h.kept.size() == no.length && h.problems().size() == no.length,
                "damaged lines are kept and named, the rest draws: " + h.kept.size() + " of " + no.length);
        need(AlcGraph.read(h.write("X")).write("X").equals(h.write("X")), "and saving them again changes nothing");
        b = new StringBuilder(AlcGraphBrushes.START + "node s1 mysvg 0 0\n");
        for (int i = 0; i < 601; i++) {
            b.append("svg s1 #ff0000 255 M0 0H9V9Z\n");
        }
        h = AlcGraph.read(b.toString());
        need(h.node("s1").drawing.shapes == 600 && h.kept.size() == 1, "600 shapes and no more");
        need(AlcGraph.read(AlcGraphBrushes.START + "node s1 mysvg 0 0\nsvg s1 #ff0000 255 nothing\n").node("s1").drawing == null, "nothing usable: no drawing");
        need(AlcDrawing.read(new ArrayList<String>(), new ArrayList<String>()) == null, "no lines: no drawing");

        // a Kinseam that doesn't know the node
        String newer = text.replace(" mysvg ", " mysvg9 ");
        String kept = AlcGraph.read(newer).write("X");
        String back = AlcGraph.read(kept.replace(" mysvg9 ", " mysvg ")).write("X");
        need(AlcGraph.read(newer).node("s1").unknown && back.equals(text), "an older Kinseam that saves the brush loses nothing of the drawing");
    }
}
