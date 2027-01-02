package org.alchemy.core;

import java.awt.Color;
import java.awt.geom.PathIterator;
import java.util.Arrays;
import java.util.List;

/** Node brushes: every node does its job, whatever it is plugged into and however short the stroke */
public class GraphNodesCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static GraphRunCheck.Fake music() {
        GraphRunCheck.Fake m = new GraphRunCheck.Fake();
        for (String s : AlcLab.sources()) {
            m.set(s, 0.6f);
            m.hits.put(s, 3L);
        }
        return m;
    }

    /** a brush that shows node x of a type, wired the shortest way from the pen to the Brush */
    static String shows(AlcNodes.Type t) {
        String b = "node x " + t.id + " 0 0\n" + (AlcNodes.SVG.equals(t.id) ? "svg x #ff0000 255 M0 0H9V9Z\nsvg x layer 200 M2 2H5V5Z\n" : "");
        for (AlcNodes.Socket s : t.in) {
            if (s.kind == AlcNodes.Kind.PATH) {
                b += "wire pen.o -> x." + s.id + "\n";
            } else if (s.kind == AlcNodes.Kind.POINTS) {
                b += "node ap along 0 0\nwire pen.o -> ap.a\nwire ap.o -> x." + s.id + "\n";
            } else if (s.kind == AlcNodes.Kind.MARKS) {
                b += "node ar ribbon 0 0\nwire pen.o -> ar.a\nwire ar.o -> x." + s.id + "\n";
            } else if (s.kind == AlcNodes.Kind.SIGNAL) {
                b += "node as" + s.id + " src-along 0 0\nwire as" + s.id + ".o -> x." + s.id + "\n";
            } else if (s.kind == AlcNodes.Kind.COLOUR) {
                b += "node ac spectrum 0 0\nwire ac.o -> x." + s.id + "\n";
            }
        }
        switch (t.out.isEmpty() ? AlcNodes.Kind.LAYER : t.out.get(0).kind) {
            case SIGNAL:
                return b + "node r ribbon 0 0\nset r.width = 30\nwire pen.o -> r.a\nwire x.o -> r.width\nnode l layer 0 0\nwire r.o -> l.a\nwire l.o -> out.1\n";
            case PATH:
                return b + "node r ribbon 0 0\nwire x.o -> r.a\nnode l layer 0 0\nwire r.o -> l.a\nwire l.o -> out.1\n";
            case POINTS:
                return b + "node r dots 0 0\nwire x.o -> r.a\nnode l layer 0 0\nwire r.o -> l.a\nwire l.o -> out.1\n";
            case MARKS:
                return b + "node l layer 0 0\nwire x.o -> l.a\nwire l.o -> out.1\n";
            case COLOUR:
                return b + "node r ribbon 0 0\nwire pen.o -> r.a\nnode l layer 0 0\nwire r.o -> l.a\nwire x.o -> l.c\nwire l.o -> out.1\n";
            default:
                return b + "wire x.o -> out.1\n";
        }
    }

    static final String PLAIN = "node r ribbon 0 0\nset r.width = 30\nwire pen.o -> r.a\nnode l layer 0 0\nwire r.o -> l.a\nwire l.o -> out.1\n";

    static AlcGraphParts.Ink inked(int n) {
        AlcGraphParts.Ink k = GraphRunCheck.ink(n, 7);
        for (String s : AlcLab.sources()) {
            float[] f = new float[Math.max(1, n)];
            Arrays.fill(f, 0.4f);
            k.drawn.put(s, f);
        }
        return k;
    }

    /** two frames of a brush; "" if every node worked and every number is a number, else what went wrong */
    static String wrong(String nodes, AlcGraphParts.Ink k) {
        AlcGraphRun r = GraphRunCheck.run(nodes, k, new AlcGraphPins());
        GraphRunCheck.Fake m = music();
        String p = GraphRunCheck.print(GraphRunCheck.frame(r, m, 100));
        m.hits.put("Kick random", 4L);
        p += GraphRunCheck.print(GraphRunCheck.frame(r, m.set("Kick", 1), 100));
        String bad = p.contains("NaN") || p.contains("Infinity") ? "bad numbers" : "";
        for (String id : r.work().keySet()) {
            bad += r.failed(id) != null ? id + ": " + r.failed(id) + " " : "";
        }
        return bad;
    }

    static List<AlcGraphRun.Piece> draw(String nodes) {
        return GraphRunCheck.frame(GraphRunCheck.run(nodes, inked(90), new AlcGraphPins()), music(), 100);
    }

    /** what a path node makes of the sample stroke */
    static AlcGraphParts.Path[] paths(AlcGraphRun[] keep, String type, String sets) {
        AlcGraphRun r = GraphRunCheck.run(sets + shows(AlcNodes.get(type)).replaceFirst("\n", "\n" + sets), inked(90), new AlcGraphPins());
        GraphRunCheck.frame(r, music(), 100);
        keep[0] = r;
        return r.op("x").paths;
    }

    static boolean same(AlcGraphParts.Path a, float[][] b) {
        for (int i = 0; i < a.n; i++) {
            if (Math.abs(a.xs[i] - b[0][i]) > 1e-3 || Math.abs(a.ys[i] - b[1][i]) > 1e-3) {
                return false;
            }
        }
        return a.n == 90;
    }

    static float[][] line() {
        AlcGraphParts.Ink k = inked(90);
        return new float[][]{k.xs, k.ys};
    }

    static float[] fill(float v) {
        float[] f = new float[90];
        Arrays.fill(f, v);
        return f;
    }

    static Color colourOf(String nodes) {
        return draw("node r ribbon 0 0\nwire pen.o -> r.a\nnode l layer 0 0\nwire r.o -> l.a\nwire x.o -> l.c\nwire l.o -> out.1\n" + nodes).get(0).colour;
    }

    public static void main(String[] args) {
        String plain = GraphRunCheck.print(draw(PLAIN));
        for (AlcNodes.Type t : AlcNodes.all()) {
            if (t.id.equals("brush")) {
                continue;
            }
            need(AlcGraphNodes.MAKERS.containsKey(t.id), t.id + " is made");
            if (t.id.equals("pen")) {
                continue;
            }
            AlcGraphRun made = GraphRunCheck.run(shows(t), inked(90), new AlcGraphPins());
            List<AlcGraphRun.Piece> l = GraphRunCheck.frame(made, music(), 100);
            for (int k = 0; k < 10 && (t.id.equals("particles") || t.id.equals("vine") || t.id.equals("roots")); k++) {   // nothing has been thrown, or has grown, yet
                l = GraphRunCheck.frame(made, music(), 100);
            }
            String w = wrong(shows(t), inked(90));
            boolean something = false;
            for (AlcGraphRun.Piece p : l) {
                something |= !p.path.getBounds2D().isEmpty();
            }
            need(something && w.length() == 0, t.id + " draws " + w);
            AlcNodes.Kind k = t.out.get(0).kind;
            if (k == AlcNodes.Kind.SIGNAL && !t.id.equals("number") && !t.id.equals("toggle") && !t.id.equals("src-drop")) {
                need(!GraphRunCheck.print(l).equals(plain), t.id + " changes what it is plugged into");
            } else if (k == AlcNodes.Kind.PATH) {
                String without = GraphRunCheck.print(draw("node r ribbon 0 0\nwire pen.o -> r.a\nnode l layer 0 0\nwire r.o -> l.a\nwire l.o -> out.1\n"));
                need(!GraphRunCheck.print(l).equals(without), t.id + " does something the moment it is added");
            }
        }

        // every signal into every setting, every colour into every colour setting
        String bad = "";
        int tried = 0;
        for (AlcNodes.Type from : AlcNodes.all()) {
            AlcNodes.Kind k = from.out.isEmpty() ? null : from.out.get(0).kind;
            for (AlcNodes.Type t : AlcNodes.all()) {
                for (AlcNodes.Setting s : t.settings) {
                    if (k == s.takes() && (k == AlcNodes.Kind.SIGNAL || k == AlcNodes.Kind.COLOUR)) {
                        String w = wrong(shows(t) + "node y " + from.id + " 0 0\nwire y.o -> x." + s.key + "\n", inked(40));
                        bad += w.length() > 0 ? "\n     " + from.id + " > " + t.id + "." + s.key + ": " + w : "";
                        tried++;
                    }
                }
            }
        }
        need(bad.length() == 0, "every signal works in every setting, every colour in every swatch (" + tried + ")" + bad);

        // short strokes, and a stroke that stays in one place
        bad = "";
        for (AlcNodes.Type t : AlcNodes.all()) {
            if (t.id.equals("brush") || t.id.equals("pen")) {
                continue;
            }
            for (int n : new int[]{0, 1, 2, 3, 50}) {
                AlcGraphParts.Ink k = inked(n);
                if (n == 50) {
                    Arrays.fill(k.xs, 200);
                    Arrays.fill(k.ys, 200);
                }
                try {
                    String w = wrong(shows(t), k);
                    bad += w.length() > 0 ? "\n     " + t.id + " at " + n + ": " + w : "";
                } catch (RuntimeException ex) {
                    bad += "\n     " + t.id + " at " + n + ": " + ex;
                }
            }
        }
        need(bad.length() == 0, "a tap, a dot and a stroke that stays in one place are no trouble" + bad);

        // the same bends as a list brush's
        AlcGraphRun[] r = new AlcGraphRun[1];
        float[][] p = line();
        AlcGraphParts.Path[] got = paths(r, "smooth", "set x.smooth = 60\n");
        need(same(got[0], AlcLab.modifyPath(p[0], p[1], 90, 60, fill(0), fill(0), 80, 1)), "Smooth is the list's Smooth");
        got = paths(r, "jitter", "set x.jitter = 12\n");
        need(same(got[0], AlcLab.modifyPath(p[0], p[1], 90, 0, fill(12), fill(0), 80, r[0].op("x").seed(0))), "Jitter is the list's Jitter");
        got = paths(r, "wave", "set x.wave = 20\nset x.wavelength = 60\n");
        need(same(got[0], AlcLab.modifyPath(p[0], p[1], 90, 0, fill(0), fill(20), 60, 1)), "Wave is the list's Wave");
        for (String route : AlcPathShape.ROUTES) {
            got = paths(r, "grid", "set x.grid = 30\nset x.route = " + route + "\n");
            p = line();
            AlcPathShape.snap(p[0], p[1], 90, 30);
            need(same(got[0], AlcPathShape.route(p[0], p[1], 90, route, 30)), "Snap to grid is the list's Grid, " + route);
        }
        got = paths(r, "scrawl", "set x.scrawl = 15\n");
        p = line();
        AlcPathShape.scrawl(p[0], p[1], 90, 15, r[0].op("x").seed(0));
        need(same(got[0], p), "Scrawl is the list's Scrawl");
        got = paths(r, "glitch", "set x.glitch = 40\nset x.slice = 25\n");
        p = line();
        AlcPathShape.across(p[0], p[1], 90, AlcPathShape.glitch(p[0], p[1], 90, 40, 25, r[0].op("x").seed(0), 3));
        need(same(got[0], p), "Glitch is the list's Glitch");

        // copies
        need(paths(r, "mirror", "set x.kind = mirror\nset x.copies = 9\n").length == 4, "Mirror makes three copies at most");
        got = paths(r, "mirror", "set x.copies = 5\n");
        need(got.length == 6 && got[0].xs[7] == line()[0][7], "Kaleido: five more, the first is the line itself");
        got = paths(r, "mirror", "set x.kind = mirror\nset x.copies = 1\n");
        need(Math.abs(got[1].xs[10] - (640 - got[0].xs[10])) < 1e-3 && got[1].ink[10] == 10, "a mirrored point knows which point of the pen it is");
        got = paths(r, "rows", "set x.copies = 2\nset x.rowstep = 50\nset x.rowscale = 50\n");
        need(got.length == 3 && Math.abs(got[2].len / got[0].len - 2.25) < 0.01 && Math.abs(got[2].thin[3] - 2.25) < 0.01, "Rows: each half as big again, and as thick");
        got = paths(r, "turn", "set x.copies = 0\nset x.turn = 180\n");
        need(Math.abs(got[0].xs[0] - 544) < 0.5, "Turn turns a line round its own middle");
        AlcGraphRun many = GraphRunCheck.run("node a mirror 0 0\nset a.copies = 12\nnode b turn 0 0\nset b.copies = 12\nnode c rows 0 0\nset c.copies = 12\nnode d mirror 0 0\nset d.copies = 12\n"
                + "node r ribbon 0 0\nnode l layer 0 0\nwire pen.o -> a.a\nwire a.o -> b.a\nwire b.o -> c.a\nwire c.o -> d.a\nwire d.o -> r.a\nwire r.o -> l.a\nwire l.o -> out.1\n", inked(90), new AlcGraphPins());
        GraphRunCheck.frame(many, music(), 100);
        need(!many.trimmed().isEmpty() && many.op("d").paths.length <= AlcGraphRun.MAX_PATHS, "copies of copies of copies stop at the limit, and it says where: " + many.trimmed());

        // slices
        got = paths(r, "slice", "set x.slice = 50\nset x.gap = 20\n");
        boolean gaps = got.length == (int) Math.ceil(line2() / 70);
        for (int i = 0; i + 1 < got.length; i++) {
            gaps &= Math.abs(got[i].len - 50) < 1.5 && Math.hypot(got[i + 1].xs[0] - got[i].xs[got[i].n - 1], got[i + 1].ys[0] - got[i].ys[got[i].n - 1]) > 15;
        }
        need(gaps, "Slice: pieces 50 long, 20 apart (" + got.length + ")");
        got = paths(r, "taper", "set x.taper = 100\n");
        need(got[0].thin[0] == 0 && got[0].thin[45] > 0.95, "Taper thins the ends");

        // areas
        AlcGraphRun flat = GraphRunCheck.run(shows(AlcNodes.get("area")), inked(90), new AlcGraphPins());
        Arrays.fill(flat.ink.ys, 100);
        need(GraphRunCheck.frame(flat, music(), 100).isEmpty() && flat.failed("x") == null, "a line that goes round nothing has no points in it, and that is no error");
        int dots = GraphRunCheck.closes(draw(shows(AlcNodes.get("area"))).get(0).path);
        need(dots > 50, "an area fills with points (" + dots + ")");
        need(GraphRunCheck.closes(draw(shows(AlcNodes.get("lines"))).get(0).path) == 3, "three lines side by side");
        need(GraphRunCheck.closes(draw(shows(AlcNodes.get("shape")).replaceFirst("\n", "\nset x.style = both\n")).get(0).path) == 2, "a shape filled and outlined");

        // colours
        need(colourOf("node x mine 0 0\n").equals(new Color(0x3090C0)) && colourOf("node x mine 0 0\nset x.which = Secondary\n").equals(new Color(0xF0A040)), "My colour is your Primary or Secondary");
        String pin = "node y colour 0 0\nset y.c = #000000\nnode x cpin 0 0\nwire y.o -> x.a\nset x.c = #ff8000\n";
        need(colourOf(pin).equals(Color.BLACK) && colourOf(pin + "set x.v = 1\n").equals(new Color(0xff8000)) && colourOf(pin + "set x.v = 0.5\n").equals(new Color(0x804000)),
                "a colour pin: straight through, half, taken over");
        need(colourOf("node x cpin 0 0\nset x.c = #ff8000\n").equals(new Color(0xff8000)), "with nothing plugged in, its swatch is the colour");
        AlcGraphPins pins = new AlcGraphPins();
        AlcGraphRun live = GraphRunCheck.run(shows(AlcNodes.get("cpin")), inked(90), pins);
        GraphRunCheck.frame(live, music(), 100);
        pins.set("x", 1);
        pins.setColour("x", Color.RED);
        List<AlcGraphRun.Piece> l = GraphRunCheck.frame(live, music(), 100);
        need(l.size() == 1 && l.get(0).colour.equals(Color.RED), "picking a swatch in Properties recolours the strokes on the canvas");
        need(colourOf("node y colour 0 0\nset y.c = #336699\nnode x adjust 0 0\nwire y.o -> x.a\n").equals(new Color(0x336699)), "Adjust in the middle changes nothing");
        Color t = colourOf("node y colour 0 0\nset y.c = #ff0000\nnode x adjust 0 0\nset x.hue = 120\nwire y.o -> x.a\n");
        need(t.getGreen() > 250 && t.getRed() < 5, "Hue shift 120 turns red green");
        need(colourOf("node x mix 0 0\nset x.c1 = #000000\nset x.c2 = #ffffff\nset x.m = 100\n").equals(Color.WHITE), "Mix at 100 is all B");
        float worst = 0;
        for (int i = 1; i < 8; i++) {
            float at = i / 8f;
            AlcGraphRun q = GraphRunCheck.run("node n number 0 0\nset n.v = " + at + "\nnode s spectrum 0 0\nset s.spread = 360\nwire n.o -> s.a\nnode x readcolour 0 0\nset x.read = hue\nwire s.o -> x.a\n"
                    + "node r ribbon 0 0\nset r.width = 80\nwire x.o -> r.width\nwire pen.o -> r.a\nnode l layer 0 0\nwire r.o -> l.a\nwire l.o -> out.1\n", inkedSteps(9), new AlcGraphPins());
            GraphRunCheck.frame(q, music(), 100);
            worst = Math.max(worst, Math.abs(((AlcGraphNodes.Sig) q.op("x")).at(q.mid) - at));
        }
        need(worst < 0.01, "Read colour finds a colour's place in the rainbow (off by " + worst + ")");
        l = draw("node a along 0 0\nset a.spacing = 10\nwire pen.o -> a.a\nnode d dots 0 0\nset d.size = 4\nwire a.o -> d.a\nnode l layer 0 0\nwire d.o -> l.a\nnode x alternate 0 0\nset x.every = 3\nwire x.o -> l.c\nwire l.o -> out.1\n");
        int a = GraphRunCheck.closes(l.get(0).path), b = GraphRunCheck.closes(l.get(1).path);
        need(l.size() == 2 && Math.abs(a - b) <= 3, "Alternate takes turns (" + a + " and " + b + ")");
        swaps();
        need(draw("node a along 0 0\nset a.spacing = 5\nwire pen.o -> a.a\nnode d dots 0 0\nwire a.o -> d.a\nnode l layer 0 0\nwire d.o -> l.a\nnode x palette 0 0\nset x.from = strip\nwire x.o -> l.c\nwire l.o -> out.1\n").size() == 3,
                "Palette from the strip: its three colours, by chance");

        // a kick that only moves a colour doesn't draw the shapes again
        AlcGraphRun c = GraphRunCheck.run("node g grow 0 0\nwire pen.o -> g.a\nnode r ribbon 0 0\nwire g.o -> r.a\nnode l layer 0 0\nwire r.o -> l.a\nnode k src-kick 0 0\nwire k.o -> l.c\nwire l.o -> out.1\n", inked(90), new AlcGraphPins());
        AlcGraphRun.Piece one = GraphRunCheck.frame(c, music().set("Kick", 0), 100).get(0), two = GraphRunCheck.frame(c, music().set("Kick", 1), 100).get(0);
        need(one.path == two.path && !one.colour.equals(two.colour), "a kick into Colour recolours the shapes it has");

        // fall
        AlcGraphRun f = GraphRunCheck.run("node k src-kick 0 0\nnode x fall 0 0\nset x.ms = 100\nwire k.o -> x.a\nnode r ribbon 0 0\nset r.width = 20\nwire x.o -> r.width\nwire pen.o -> r.a\nnode l layer 0 0\nwire r.o -> l.a\nwire l.o -> out.1\n", inked(90), new AlcGraphPins());
        GraphRunCheck.frame(f, music().set("Kick", 1), 100);
        float top = ((AlcGraphNodes.Sig) f.op("x")).at(f.mid);
        for (int i = 0; i < 6; i++) {
            GraphRunCheck.frame(f, music().set("Kick", 0), 100);
        }
        float later = ((AlcGraphNodes.Sig) f.op("x")).at(f.mid);
        need(top == 1 && Math.abs(later - Math.exp(-0.96)) < 0.01, "Fall jumps up and falls away: " + later);
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }

    /** Alternate's two colours change places on a hit */
    static void swaps() {
        String[][] on = {{"beat", "Beat random"}, {"bar", "Bar random"}, {"kick", "Kick random"}, {"snare", "Snare random"}};
        String text = "node a along 0 0\nset a.spacing = 10\nwire pen.o -> a.a\nnode d dots 0 0\nset d.size = 4\nwire a.o -> d.a\nnode l layer 0 0\nwire d.o -> l.a\nnode x alternate 0 0\n"
                + "set x.c1 = #ff0000\nset x.c2 = #0000ff\nset x.every = 4\nwire x.o -> l.c\nwire l.o -> out.1\n";
        for (String[] k : on) {
            AlcGraphRun r = GraphRunCheck.run(text + "set x.swap = " + k[0] + "\n", inked(90), new AlcGraphPins());
            GraphRunCheck.Fake m = music();
            m.hits.put(k[1], 6L);
            String first = reds(GraphRunCheck.frame(r, m, 100)), same = reds(GraphRunCheck.frame(r, m, 100));
            m.hits.put(k[1], 7L);
            String next = reds(GraphRunCheck.frame(r, m, 100));
            m.hits.put(k[1], 8L);
            String back = reds(GraphRunCheck.frame(r, m, 100));
            need(r.lives() && first.equals(same) && !first.equals(next) && first.equals(back), "Alternate swaps its colours on each " + k[0] + ", and back on the next");
        }
        AlcGraphRun r = GraphRunCheck.run(text, inked(90), new AlcGraphPins());
        GraphRunCheck.Fake m = music();
        String first = reds(GraphRunCheck.frame(r, m, 100));
        m.hits.put("Beat random", 1L);
        need(!r.lives() && first.equals(reds(GraphRunCheck.frame(r, m, 100))), "with Swap on off it stays, and the stroke may rest");
        // Every 0: the whole line changes colour
        r = GraphRunCheck.run("node r ribbon 0 0\nwire pen.o -> r.a\nnode l layer 0 0\nwire r.o -> l.a\nnode x alternate 0 0\nset x.c1 = #ff0000\nset x.c2 = #0000ff\nset x.swap = beat\nset x.every = 0\nwire x.o -> l.c\nwire l.o -> out.1\n",
                inked(90), new AlcGraphPins());
        m = music();
        m.hits.put("Beat random", 0L);
        AlcGraphRun.Piece one = GraphRunCheck.frame(r, m, 100).get(0);
        m.hits.put("Beat random", 1L);
        AlcGraphRun.Piece two = GraphRunCheck.frame(r, m, 100).get(0);
        need(one.path == two.path && one.colour.equals(Color.RED) && two.colour.equals(Color.BLUE), "with Every 0 a ribbon goes from one to the other whole");
    }

    /** where the red marks are */
    static String reds(List<AlcGraphRun.Piece> l) {
        for (AlcGraphRun.Piece p : l) {
            if (p.colour.equals(Color.RED)) {
                return p.path.getBounds2D() + " " + GraphRunCheck.closes(p.path);
            }
        }
        return "none";
    }

    static AlcGraphParts.Ink inkedSteps(int steps) {
        AlcGraphParts.Ink k = inked(90);
        k.steps = steps;
        return k;
    }

    static double line2() {
        float[][] p = line();
        return AlcLab.arc(p[0], p[1], 90)[89];
    }
}
