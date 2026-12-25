package org.alchemy.core;

import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

/** Thousands of node brushes put together by chance (always the same ones): every one connects, saves, reads back and draws, or draws nothing, without a node giving up */
public class GraphChanceCheck {

    static final Map<String, Integer> BAD = new TreeMap<String, Integer>();

    static void bad(String what) {
        Integer n = BAD.get(what);
        BAD.put(what, n == null ? 1 : n + 1);
    }

    static String nodes(Random r) {
        String[] often = {"src-kick", "ribbon", "stamps", "along", "layer", "grow", "mirror", "layer"};
        List<AlcNodes.Type> all = new ArrayList<AlcNodes.Type>(AlcNodes.all());
        StringBuilder b = new StringBuilder();
        for (int i = 0, n = 3 + r.nextInt(16); i < n; i++) {
            AlcNodes.Type t = r.nextInt(3) == 0 ? AlcNodes.get(often[r.nextInt(often.length)]) : all.get(r.nextInt(all.size()));
            if (AlcNodes.BRUSH.equals(t.id)) {
                continue;
            }
            b.append("node f").append(i).append(' ').append(t.id).append(" 0 0\n");
            for (int k = AlcNodes.SVG.equals(t.id) ? r.nextInt(5) : 0; k > 0; k--) {
                b.append("svg f").append(i).append(r.nextInt(3) == 0 ? " layer " : String.format(" #%06x ", r.nextInt(1 << 24))).append(1 + r.nextInt(255))
                        .append(" M").append(r.nextInt(90)).append(' ').append(r.nextInt(90)).append("Q5 ").append(r.nextInt(90)).append(" 9 9L").append(r.nextInt(90)).append(" 0Z\n");
            }
            for (AlcNodes.Setting s : t.settings) {
                if (r.nextInt(3) == 0) {
                    b.append("set f").append(i).append('.').append(s.key).append(" = ").append(s.choices != null ? s.choices[r.nextInt(s.choices.length)]
                            : s.colour != null ? String.format("#%06x", r.nextInt(1 << 24))
                            : String.valueOf(s.min + (s.max - s.min) * (r.nextInt(4) == 0 ? r.nextInt(2) : r.nextFloat()))).append('\n');
                }
            }
        }
        return b.toString();
    }

    static AlcGraph brush(Random r) {
        AlcGraphEdit e = new AlcGraphEdit(AlcGraph.read(AlcGraphBrushes.START + nodes(r)), new Runnable() {

            public void run() {
            }
        });
        for (int i = 0; i < 60; i++) {
            List<AlcGraph.Node> l = e.graph().nodes;
            AlcGraph.Node a = l.get(r.nextInt(l.size())), b = l.get(r.nextInt(l.size()));
            AlcNodes.Type from = AlcNodes.get(a.type), to = AlcNodes.get(b.type);
            List<String> in = new ArrayList<String>();
            for (AlcNodes.Socket s : to.in) {
                in.addAll(Arrays.asList(s.id, s.id, s.id));
            }
            for (AlcNodes.Setting s : to.settings) {
                in.add(s.key);
            }
            if (AlcNodes.BRUSH.equals(to.id)) {
                in.add("1");
            }
            if (!from.out.isEmpty() && !in.isEmpty()) {
                e.connect(a.id, from.out.get(r.nextInt(from.out.size())).id, b.id, in.get(r.nextInt(in.size())));
            }
            if (r.nextInt(25) == 0) {
                e.undo();
            }
            if (r.nextInt(40) == 0) {
                e.redo();
            }
        }
        return e.graph();
    }

    static boolean draws(AlcGraph g, Random r, int seed) {
        int n = new int[]{1, 2, 60, 400}[r.nextInt(4)];
        AlcGraphParts.Ink ink = GraphRunCheck.ink(n, seed);
        if (r.nextInt(5) == 0) {   // every point in one place
            Arrays.fill(ink.xs, 300);
            Arrays.fill(ink.ys, 300);
        }
        for (String s : AlcGraphRun.drawnSources(g)) {
            ink.drawn.put(s, new float[n]);
        }
        AlcGraphPins pins = new AlcGraphPins();
        AlcGraphRun run = new AlcGraphRun(g, ink, pins);
        GraphRunCheck.Fake music = new GraphRunCheck.Fake();
        boolean any = false;
        for (int f = 0; f < 4; f++) {
            music.set("Kick", r.nextFloat());
            music.set("Bass", r.nextFloat());
            for (AlcGraph.Node p : g.nodes) {
                if (AlcNodes.isPin(p.type) && r.nextBoolean()) {
                    pins.set(p.id, r.nextFloat() * 2);
                }
            }
            for (AlcGraphRun.Piece p : GraphRunCheck.frame(run, music, r.nextInt(3) * 100)) {
                Rectangle2D b = p.path.getBounds2D();
                double all = b.getX() + b.getY() + b.getWidth() + b.getHeight();
                any |= !b.isEmpty();
                if (Double.isNaN(all) || Double.isInfinite(all) || p.colour == null || p.alpha < 0 || p.alpha > 255) {
                    bad("a bad number or colour, brush " + seed);
                }
            }
        }
        for (AlcGraph.Node q : g.nodes) {
            if (run.failed(q.id) != null) {
                bad(q.type + ": " + run.failed(q.id));
            }
        }
        return any;
    }

    public static void main(String[] args) {
        int drew = 0, count = 4000;
        try {   // a pin's slider moved by a colour that isn't worked out until the first frame
            for (String pin : new String[]{"cpin", "pin"}) {
                draws(AlcGraph.read(AlcGraphBrushes.START + "node co colour 0 0\nnode gr gradient 0 0\nnode rc readcolour 0 0\nnode p " + pin + " 0 0\n"
                        + "wire co.o -> gr.c1\nwire gr.o -> rc.a\nwire rc.o -> p.v\nwire p.o -> layer1.c\n"), new Random(1), -1);
            }
        } catch (Throwable ex) {
            bad("a pin fed by a colour: " + ex);
        }
        for (int i = 0; i < count; i++) {
            try {
                Random r = new Random(i);
                AlcGraph g = brush(r);
                for (AlcGraph.Wire w : g.wires) {
                    if (w.broken != null) {
                        bad("connected, and can't be used: " + w.broken);
                    }
                }
                String t = g.write("Chance");
                if (!AlcGraph.read(t).write("Chance").equals(t)) {
                    bad("reads back different, brush " + i);
                }
                drew += draws(g, r, i) ? 1 : 0;
            } catch (Throwable ex) {
                bad(ex + " at " + ex.getStackTrace()[0]);
            }
        }
        boolean ok = BAD.isEmpty() && drew > count / 3;
        System.out.println((ok ? "ok   " : "FAIL ") + count + " brushes by chance, " + drew + " drew something " + BAD);
        System.out.println(ok ? "ALL OK" : "1 FAILED");
        System.exit(ok ? 0 : 1);
    }
}
