package org.alchemy.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Node brushes: what may connect to what, and the words for why not */
public class GraphRulesCheck {

    static int fails, tried;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    /** a node with an output of each kind */
    static final String[][] OUT = {{"number", "o"}, {"smooth", "o"}, {"scatter", "o"}, {"dots", "o"}, {"colour", "o"}, {"layer", "o"}};
    /** a node with an input of each kind */
    static final String[][] IN = {{"curve", "a"}, {"wave", "a"}, {"stamps", "a"}, {"layer", "a"}, {"adjust", "a"}, {"brush", "1"}};
    static final String PATH = "A signal is a number, and that socket needs a path. Plug it into any setting instead.";
    /** row: what comes out; column: what goes in. "": connects; "+a b": with those between; else the reason */
    static final String[][] TABLE = {
        {"", PATH, PATH.replace("a path", "points"), PATH.replace("a path", "marks"), "+gradient", PATH.replace("a path", "a layer")},
        {"That socket takes a signal, and this is a path.", "", "+along", "+ribbon", "That socket takes a colour, and this is a path.", "+ribbon layer"},
        {"That socket takes a signal, and this is points.", "That socket takes a path, and this is points.", "", "+stamps", "That socket takes a colour, and this is points.", "+stamps layer"},
        {"That socket takes a signal, and this is marks.", "That socket takes a path, and this is marks.", "That socket takes points, and this is marks.", "",
            "That socket takes a colour, and this is marks.", "+layer"},
        {"+readcolour", "That socket takes a path, and this is a colour.", "That socket takes points, and this is a colour.", "That socket takes marks, and this is a colour.", "",
            "That socket takes a layer, and this is a colour."},
        {"A layer plugs only into the Brush.", "A layer plugs only into the Brush.", "A layer plugs only into the Brush.", "A layer plugs only into the Brush.", "A layer plugs only into the Brush.", ""}};

    static AlcGraph two(String a, String b) {
        return AlcGraph.read("nodebrush = 1\nnode x " + a + " 0 0\nnode " + (b.equals("brush") ? "y brush" : "y " + b) + " 9 0\n");
    }

    static String say(AlcGraphRules.Answer a) {
        StringBuilder b = new StringBuilder(a.ok ? "" : a.why);
        for (String t : a.between) {
            b.append(b.length() == 0 ? "+" : " ").append(t);
        }
        return b.toString();
    }

    public static void main(String[] args) {
        for (int i = 0; i < OUT.length; i++) {
            for (int j = 0; j < IN.length; j++) {
                String got = say(AlcGraphRules.connect(two(OUT[i][0], IN[j][0]), "x", OUT[i][1], "y", IN[j][1]));
                need(got.equals(TABLE[i][j]), OUT[i][0] + " into " + IN[j][0] + ": " + (got.length() == 0 ? "connects" : got));
            }
        }
        String bad = "";
        for (AlcNodes.Type from : AlcNodes.all()) {
            for (AlcNodes.Socket o : from.out) {
                for (AlcNodes.Type t : AlcNodes.all()) {
                    for (AlcNodes.Setting s : t.settings) {
                        if (s.fixed) {
                            bad += AlcGraphRules.connect(two(from.id, t.id), "x", o.id, "y", s.key).ok ? " " + from.id + ">" + t.id + "." + s.key : "";
                            continue;
                        }
                        AlcGraphRules.Answer a = AlcGraphRules.connect(two(from.id, t.id), "x", o.id, "y", s.key);
                        boolean fits = o.kind == AlcNodes.Kind.SIGNAL || o.kind == AlcNodes.Kind.COLOUR;
                        tried++;
                        if (a.ok != fits || (a.between.isEmpty() != (o.kind == s.takes() || !fits))) {
                            bad += " " + from.id + ">" + t.id + "." + s.key;
                        }
                    }
                }
            }
        }
        need(bad.length() == 0, "every signal and colour goes into every setting, nothing else does (" + tried + ")" + bad);
        need(say(AlcGraphRules.connect(two("smooth", "grow"), "x", "o", "y", "length")).equals("A setting needs a number, and this is a path."), "a path into a number says what it needs");
        need(say(AlcGraphRules.connect(two("dots", "layer"), "x", "o", "y", "c1")).equals("A setting needs a colour, and this is marks."), "marks into a swatch say what it needs");
        need(say(AlcGraphRules.connect(two("number", "layer"), "x", "o", "y", "c")).equals(""), "a signal goes straight into a Layer's Colour: it blends the two swatches");

        // loops of 1, 2 and 5
        for (int n : new int[]{1, 2, 5}) {
            StringBuilder b = new StringBuilder("nodebrush = 1\n");
            for (int k = 0; k < n; k++) {
                b.append("node s" + k + " smooth 0 0\n");
            }
            for (int k = 1; k < n; k++) {
                b.append("wire s" + (k - 1) + ".o -> s" + k + ".a\n");
            }
            need(say(AlcGraphRules.connect(AlcGraph.read(b.toString()), "s" + (n - 1), "o", "s0", "a")).equals("That would make a loop: this node already feeds the other one."),
                    "a loop through " + n);
        }
        AlcGraph g = AlcGraph.read("nodebrush = 1\nnode a curve 0 0\nnode b curve 0 0\nwire a.o -> b.a\n");
        need(!AlcGraphRules.connect(g, "b", "o", "a", "lo").ok, "a loop through a setting is a loop too");
        g = AlcGraph.read("nodebrush = 1\nnode a math 0 0\nnode b math 0 0\nwire a.o -> b.a\n");
        need(AlcGraphRules.connect(g, "a", "o", "b", "a").ok, "plugging in the same wire again is fine");

        // limits and what stays
        StringBuilder pins = new StringBuilder("nodebrush = 1\n");
        for (int k = 0; k < 8; k++) {
            pins.append("node p" + k + (k % 2 == 0 ? " pin" : " cpin") + " 0 0\n");
        }
        g = AlcGraph.read(pins.toString());
        need("A brush can have 8 pins. Take one away first.".equals(AlcGraphRules.cannotAdd(g, "pin")) && AlcGraphRules.cannotAdd(g, "cpin") != null
                && AlcGraphRules.cannotAdd(g, "wave") == null, "eight pins of both kinds, no ninth");
        need(AlcGraphRules.cannotAdd(g, "brush") != null, "one Brush");
        StringBuilder many = new StringBuilder("nodebrush = 1\n");
        for (int k = 0; k < 198; k++) {
            many.append("node n" + k + " number 0 0\n");
        }
        g = AlcGraph.read(many.toString());
        need("A brush can have 200 nodes.".equals(AlcGraphRules.cannotAdd(g, "wave")), "200 nodes with the Pen path and the Brush (" + g.nodes.size() + ")");
        need("The Brush is where every layer ends, so it stays.".equals(AlcGraphRules.cannotDelete(g, g.brush().id)), "the Brush stays");
        need("A brush needs a line to draw, so the last Pen path stays.".equals(AlcGraphRules.cannotDelete(g, "pen1")), "the last Pen path stays");
        need(AlcGraphRules.cannotDelete(AlcGraph.read("nodebrush = 1\nnode a pen 0 0\nnode b pen 0 0\n"), "a") == null, "one of two Pen paths may go");
        StringBuilder l = new StringBuilder("nodebrush = 1\nnode z brush 0 0\n");
        for (int k = 0; k < 17; k++) {
            l.append("node l" + k + " layer 0 0\nwire l" + k + ".o -> z." + (k + 1) + "\n");
        }
        g = AlcGraph.read(l.toString());
        need(broken(g).equals(Arrays.asList("l16>z: A brush can have 16 layers.")), "sixteen layers; the seventeenth isn't used");
        need(!AlcGraphRules.connect(g, "l16", "o", "z", "17").ok, "...nor can it be connected");

        // a saved brush with bad wires
        g = AlcGraph.read("nodebrush = 1\nnode a smooth 0 0\nnode b wave 0 0\nnode c jitter 0 0\nnode r ribbon 0 0\nnode l layer 0 0\nnode q sparkle 0 0\n"
                + "wire a.o -> b.a\nwire b.o -> c.a\nwire c.o -> a.a\nwire l.o -> r.a\nwire q.o -> l.a\nwire c.o -> r.width\n");
        need(broken(g).equals(Arrays.asList("c>a: That would make a loop: this node already feeds the other one.", "l>r: A layer plugs only into the Brush.",
                "q>l: This node comes from a newer Kinseam.", "c>r: A setting needs a number, and this is a path.")), "a saved brush opens with just its bad wires marked: " + broken(g));
        need(AlcGraph.read(g.write("X")).write("X").equals(g.write("X")) && g.wires.size() == 6, "...and keeps them");
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }

    static List<String> broken(AlcGraph g) {
        List<String> l = new ArrayList<String>();
        for (AlcGraph.Wire w : g.wires) {
            if (w.broken != null) {
                l.add(w.from + ">" + w.to + ": " + w.broken);
            }
        }
        return l;
    }
}
