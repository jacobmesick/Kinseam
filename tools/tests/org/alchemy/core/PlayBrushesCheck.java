package org.alchemy.core;

import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Kinseam: the brushes that show the playful nodes: whole, and at home with a pen, a mouse and a tap, in silence and with music */
public final class PlayBrushesCheck {

    static final String[] NAMES = {"Folded Nib", "Kick Spray", "Thrown Paint", "Spun Hatching", "Beat Beads", "Bass Wiggle", "String Art", "Shell", "Moon Loop", "Spider Silk", "Wings",
        "Sunflowers", "Graffiti", "Gear Vine", "Paper Flower", "Shockwave", "Sound Skyline", "Breathing Shell", "Feather Wings", "Echo Tunnel", "Paper Mandala"};
    private static int failures;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        failures += ok ? 0 : 1;
    }

    static GraphRunCheck.Fake music(boolean on, int frame) {
        GraphRunCheck.Fake m = new GraphRunCheck.Fake();
        for (String s : new String[]{"Kick", "Bass", "Level", "Snare", "Hat", "Beat", "Mids", "Highs", "Wave 1 bar", "Wave 4 bars", "Wave 16 bars"}) {
            m.is.put(s, on ? 0.5f + 0.5f * (float) Math.sin(frame * 0.4 + s.length()) : 0f);
            m.hits.put(s + " random", on ? (long) (frame / 12) : 0L);
        }
        return m;
    }

    /** what a brush draws after a second: pieces with something in them, and "" or what is wrong */
    static String draws(String text, AlcGraphParts.Ink k, boolean on, int[] shapes) {
        AlcGraph g = AlcGraph.read(text);
        AlcGraphRun r = new AlcGraphRun(g, k, new AlcGraphPins());
        long t = 100000;
        k.born = t - (long) k.ts[k.n - 1];
        List<AlcGraphRun.Piece> l = null;
        for (int f = 0; f < 60; f++) {
            t += 16;
            r.advance(16, music(on, f), t, 100);
            l = r.layout(t);
        }
        String bad = "";
        for (AlcGraph.Node n : g.nodes) {
            bad += r.op(n.id) != null && r.op(n.id).failed != null ? n.id + ": " + r.op(n.id).failed + "; " : "";
        }
        for (AlcGraphRun.Piece p : r.shown()) {
            Rectangle2D b = p.path.getBounds2D();
            if (Double.isNaN(b.getX() + b.getY() + b.getWidth() + b.getHeight()) || b.getWidth() > 4000 || b.getHeight() > 4000) {
                bad += "a shape of " + b + "; ";
            }
            shapes[0] += b.getWidth() > 0.3 && b.getHeight() > 0.3 ? 1 : 0;
        }
        return bad;
    }

    public static void main(String[] args) throws Exception {
        List<String> all = new ArrayList<String>(AlcGraphBrushes.BUILT_IN.keySet());
        need(all.containsAll(Arrays.asList(NAMES)), "all 21 are there");
        String used = "";
        for (String name : NAMES) {
            String text = AlcGraphBrushes.BUILT_IN.get(name);
            if (text == null) {
                continue;
            }
            AlcGraph g = AlcGraph.read(text);
            boolean fine = g.kept.isEmpty();
            int layers = 0;
            String loose = "";
            for (AlcGraph.Wire w : g.wires) {
                fine &= w.broken == null;
            }
            for (AlcGraph.Node n : g.nodes) {
                used += " " + n.type;
                layers += "layer".equals(n.type) ? 1 : 0;
                boolean out = "brush".equals(n.type);
                for (AlcGraph.Wire w : g.wires) {
                    out |= w.from.equals(n.id);
                }
                loose += out ? "" : n.id + " ";
            }
            // every setting it names is one the node has, a choice is one of its choices and a number is within its range
            String unknown = "";
            int wires = 0;
            for (String line : text.split("\n")) {
                wires += line.startsWith("wire ") ? 1 : 0;
                if (line.startsWith("set ")) {
                    String id = line.substring(4, line.indexOf('.')), key = line.substring(line.indexOf('.') + 1, line.indexOf(" = ")), v = line.substring(line.indexOf(" = ") + 3);
                    AlcNodes.Setting s = AlcNodes.get(g.node(id).type).setting(key);
                    boolean ok = s != null && (s.choices != null && s.choices.length > 0 ? Arrays.asList(s.choices).contains(v) : v.startsWith("#") || Float.parseFloat(v) >= s.min && Float.parseFloat(v) <= s.max);
                    unknown += ok ? "" : line + "; ";
                }
            }
            need(fine && layers <= 4 && loose.length() == 0 && unknown.length() == 0 && wires == g.wires.size(), name + " is whole: " + layers + " layers, loose: " + loose + ", unknown: " + unknown);
            for (int hand = 0; hand < 3; hand++) {
                for (int on = 0; on < 2; on++) {
                    AlcGraphParts.Ink k = GraphRunCheck.ink(hand == 2 ? 1 : 200, 7);
                    if (hand == 1) {   // a mouse: no pressure, no tilt
                        Arrays.fill(k.ps, 1);
                        Arrays.fill(k.tilt, 0);
                    }
                    if (hand == 2) {
                        k.xs[0] = 300;
                        k.ys[0] = 200;
                    }
                    int[] n = new int[1];
                    String bad = draws(text, k, on == 1, n);
                    need(bad.length() == 0 && (n[0] > 0 || hand == 2), name + (hand == 0 ? ", pen" : hand == 1 ? ", mouse" : ", tap") + (on == 1 ? ", music" : ", silence") + ": " + n[0] + " shapes " + bad);
                }
            }
        }
        for (String type : "nib spray rays orbit overshoot weave feedback drips travel spectrumalong".split(" ")) {
            need((used + " ").contains(" " + type + " "), type + " has a brush that shows it");
        }
        System.exit(failures > 0 ? 1 : 0);
    }
}
