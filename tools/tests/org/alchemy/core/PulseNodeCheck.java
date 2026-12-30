package org.alchemy.core;

/** Marching points and Small shapes: what Pulse Shapes nodes is made of */
public final class PulseNodeCheck {

    static void need(boolean ok, String what) {
        VineNodeCheck.need(ok, what);
    }

    static AlcGraphRun run(String more) {
        return GraphRunCheck.run("node m march 0 0\nset m.spacing = 20\nwire pen.o -> m.a\nnode s smallshapes 0 0\nset s.size = 10\nset s.as = filled\nwire m.o -> s.a\nnode l layer 0 0\nwire s.o -> l.a\nwire l.o -> out.1\n" + more);
    }

    public static void main(String[] args) throws Exception {
        GraphRunCheck.Fake quiet = FieldNodeCheck.quiet().set("Bass", 0), loud = FieldNodeCheck.quiet().set("Level", 1);
        for (String name : new String[]{"Pulse Shapes nodes"}) {
            AlcGraph g = AlcGraph.read(AlcGraphBrushes.BUILT_IN.get(name));
            need(g.kept.isEmpty() && g.problems().isEmpty(), name + " reads without a word " + g.kept + g.problems());
            AlcGraphRun r = new AlcGraphRun(g, GraphRunCheck.ink(40, 7), new AlcGraphPins());
            VineNodeCheck.play(r, loud, 200);
            need(!r.shown().isEmpty(), "and draws (" + r.shown().size() + ")");
        }
        for (java.util.Map.Entry<String, String> e : AlcGraphBrushes.BUILT_IN.entrySet()) {
            int n = 0;
            for (AlcGraph.Node k : AlcGraph.read(e.getValue()).nodes) {
                n += AlcNodes.isPin(k.type) ? 1 : 0;
            }
            if (n > AlcRecipe.MAX_PINS) {
                need(false, e.getKey() + " has " + n + " sliders");
            }
        }
        AlcGraphRun r = run("");
        VineNodeCheck.play(r, quiet, 32);
        AlcGraphParts.Points a = r.op("m").points;
        float x = a.xs[0], y = a.ys[0];
        need(a.n > 5, "points along the stroke (" + a.n + ")");
        VineNodeCheck.play(r, quiet, 500);
        need(r.op("m").points.xs[0] == x, "in silence they wait");
        VineNodeCheck.play(r, loud, 250);   // 40 * 4 px a second
        AlcGraphParts.Points b = r.op("m").points;
        double far = Math.hypot(b.xs[0] - x, b.ys[0] - y);
        need(b.n == a.n && b.id[0] == a.id[0] && far > 20 && far < 60, "loud: they glide on, the same points (" + far + ")");
        quiet.hits.put("Beat random", 1L);
        VineNodeCheck.play(r, quiet, 32);
        double s = r.op("m").points.u[0] - b.u[0];
        quiet.hits.put("Beat random", 2L);
        VineNodeCheck.play(r, quiet, 32);
        need(r.op("m").points.u[0] - b.u[0] > s, "a beat: they jump");
        VineNodeCheck.play(r, loud, 60000);
        boolean in = true;
        for (float u : r.op("m").points.u) {
            in &= u >= 0 && u <= 1;
        }
        need(in, "a minute on they are still on the stroke");

        for (String k : AlcGraphPulse.SHAPES) {
            r = run("set s.shape = " + k + "\n");
            VineNodeCheck.play(r, quiet, 32);
            need(VineNodeCheck.of(r.shown(), 0) != null && Float.isNaN(VineNodeCheck.of(r.shown(), 0).width), k + " draws, filled");
        }
        r = run("set s.as = outline\n");
        r.ink.weight = 3;
        VineNodeCheck.play(r, quiet, 32);
        need(VineNodeCheck.of(r.shown(), 0).width == 3, "outlined in the toolbar's weight");
        r = new AlcGraphRun(AlcGraph.read(AlcGraphBrushes.BUILT_IN.get("Pulse Shapes nodes")), GraphRunCheck.ink(1, 5), new AlcGraphPins());
        VineNodeCheck.play(r, loud, 64);
        need(!r.shown().isEmpty(), "a tap makes one");
        System.exit(VineNodeCheck.fails == 0 ? 0 : 1);
    }
}
