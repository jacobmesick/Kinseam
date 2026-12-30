package org.alchemy.core;

import java.util.List;

/** Field lines and Dance, the Flow Field brush's two nodes */
public final class FieldNodeCheck {

    static final String LINES = "node f fieldlines 0 0\nwire pen.o -> f.a\nnode n lines 0 0\nset n.count = 1\nset n.width = 1\nwire f.o -> n.a\nnode l layer 0 0\nwire n.o -> l.a\nwire l.o -> out.1\n";
    static final String DANCE = "node d dance 0 0\nwire pen.o -> d.a\nnode n lines 0 0\nset n.count = 1\nwire d.o -> n.a\nnode l layer 0 0\nwire n.o -> l.a\nwire l.o -> out.1\n";

    static void need(boolean ok, String what) {
        VineNodeCheck.need(ok, what);
    }

    static GraphRunCheck.Fake quiet() {
        return new GraphRunCheck.Fake().set("Level", 0);
    }

    static String play(AlcGraphRun r, GraphRunCheck.Fake m, int ms) {
        return GraphRunCheck.print(VineNodeCheck.play(r, m, ms));
    }

    public static void main(String[] args) throws Exception {
        AlcGraphRun r = GraphRunCheck.run(LINES), again = GraphRunCheck.run(LINES);
        String a = play(r, quiet(), 100);
        AlcGraphParts.Path[] p = r.op("f").paths;
        need(p.length > 30 && p.length % 6 == 0, "six lines at each place (" + p.length + ")");
        need(Math.abs(p[0].len - 120) < 8, "as long as Length says (" + p[0].len + ")");
        need(a.equals(play(again, quiet(), 100)), "the same stroke makes the same lines");
        need(!a.equals(play(GraphRunCheck.run(LINES + "set f.field = 60\n"), quiet(), 100)), "another Field, other lines");
        play(r, RootsNodeCheck.loud(), 500);
        need(r.op("f").paths == p || r.op("f").paths[0] == p[0], "without Stir they rest, and aren't made again");
        AlcGraphRun s = GraphRunCheck.run(LINES + "set f.stir = 60\n");
        a = play(s, RootsNodeCheck.loud(), 100);
        need(!a.equals(play(s, RootsNodeCheck.loud(), 300)), "Stir: they sway with the music");
        a = play(s, quiet(), 100);
        need(a.equals(play(s, quiet(), 300)), "and rest in silence");

        AlcGraphRun d = GraphRunCheck.run(DANCE);
        String rest = play(d, quiet(), 1500);
        GraphRunCheck.Fake m = RootsNodeCheck.kick(RootsNodeCheck.loud().set("Bass", 1), 5);
        String one = play(d, m, 64);
        need(!one.equals(rest), "Dance moves the line with the music");
        need(!one.equals(play(d, m, 64)), "and keeps moving it");
        need(rest.equals(play(d, RootsNodeCheck.kick(quiet().set("Bass", 0), 5), 3000)), "in silence the line is as it was drawn");
        d = GraphRunCheck.run(DANCE + "set d.swell = 0\nset d.ripple = 0\n");
        rest = play(d, quiet(), 100);
        need(rest.equals(play(d, m, 300)), "both at 0: it stays put");

        AlcGraph g = AlcGraph.read(AlcGraphBrushes.BUILT_IN.get("Flow Field nodes"));
        need(g.kept.isEmpty() && g.problems().isEmpty(), "Flow Field nodes reads without a word " + g.kept + g.problems());
        r = new AlcGraphRun(g, GraphRunCheck.ink(90, 7), new AlcGraphPins());
        List<AlcGraphRun.Piece> l = VineNodeCheck.play(r, RootsNodeCheck.loud(), 500);
        need(l.size() == 1 && r.trimmed().isEmpty(), "and draws (" + l.size() + ") " + r.trimmed());
        System.exit(VineNodeCheck.fails == 0 ? 0 : 1);
    }
}
