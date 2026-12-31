package org.alchemy.core;

import java.util.HashSet;
import java.util.Set;

/** Drum hits and Shapes from a file: what Transient Stamp nodes is made of */
public final class StampNodeCheck {

    static void need(boolean ok, String what) {
        VineNodeCheck.need(ok, what);
    }

    static AlcGraphRun run(String more, AlcGraphTrail.Row row) {
        AlcGraph g = AlcGraph.read("nodebrush = 1\nnode out brush 0 0\nnode pen pen 0 0\nnode d drumhits 0 0\nwire pen.o -> d.a\nnode s filestamps 0 0\nset s.as = filled\nwire d.o -> s.a\nnode l layer 0 0\nwire s.o -> l.a\nwire l.o -> out.1\n" + more);
        need(g.problems().isEmpty(), "reads " + g.problems());
        AlcGraphParts.Ink k = GraphRunCheck.ink(60, 7);
        k.row = row;
        need(AlcGraphRun.drawnSources(g).contains("Snare random"), "the hits are kept as each point is drawn");
        for (String s : AlcGraphStamp.HITS) {
            k.drawn.put(s, new float[60]);
        }
        for (int i = 30; i < 60; i++) {
            k.drawn.get("Snare random")[i] = 1;   // one snare, halfway
        }
        return new AlcGraphRun(g, k, new AlcGraphPins());
    }

    static void kick(AlcGraphRun r, GraphRunCheck.Fake m) {
        Long n = m.hits.get("Kick random");
        m.hits.put("Kick random", n == null ? 1 : n + 1);
        VineNodeCheck.play(r, m, 16);
    }

    public static void main(String[] args) throws Exception {
        GraphRunCheck.Fake m = FieldNodeCheck.quiet().set("Bass", 0);
        for (String s : AlcGraphStamp.HITS) {
            m.hits.put(s, 0L);
        }
        AlcGraph g = AlcGraph.read(AlcGraphBrushes.BUILT_IN.get("Transient Stamp nodes"));
        need(g.kept.isEmpty() && g.problems().isEmpty(), "Transient Stamp nodes reads without a word " + g.kept + g.problems());
        AlcGraphTrail.Row row = new AlcGraphTrail.Row();
        AlcGraphRun r = run("set d.spacing = 0\nset d.keeps = 5\n", row);
        VineNodeCheck.play(r, m, 48);
        need(r.op("d").points.n == 2 && r.op("d").pointsOn("snares").n == 1 && r.op("d").pointsOn("kicks").n == 1, "one where the pen touched down, one where the snare hit (" + r.op("d").points.n + ")");
        kick(r, m);
        kick(r, m);
        need(r.op("d").points.n == 4, "two kicks after it: two more");
        AlcGraphParts.Points p = r.op("d").points;
        need(p.u[2] != p.u[3], "further along each time");
        for (int i = 0; i < 6; i++) {
            kick(r, m);
        }
        Set<Long> ids = new HashSet<Long>();
        for (long l : r.op("d").points.id) {
            ids.add(l);
        }
        need(r.op("d").points.n == 7 && ids.size() == 7, "no more than it keeps (" + r.op("d").points.n + ")");
        AlcGraphRun later = run("set d.spacing = 0\n", row);
        VineNodeCheck.play(later, m, 48);
        long first = r.op("d").points.id[2];
        kick(r, m);
        need(r.op("d").points.id[2] == first && r.op("d").points.n == 7, "a newer stroke: the hits go to that one");
        need(!VineNodeCheck.of(r.shown(), 0).path.getBounds2D().isEmpty(), "and shapes are drawn");

        r = run("set d.fade = 1\n", null);
        VineNodeCheck.play(r, m, 32);
        need(r.op("d").points.alpha != null && r.op("d").points.n > 2, "Fade: points with a strength");
        VineNodeCheck.play(r, m, 500);
        int half = VineNodeCheck.of(r.shown(), 0).alpha;
        VineNodeCheck.play(r, m, 700);
        need(half > 60 && half < 200 && r.op("d").points.n == 0, "half gone, then gone (" + half + ")");
        System.exit(VineNodeCheck.fails == 0 ? 0 : 1);
    }
}
