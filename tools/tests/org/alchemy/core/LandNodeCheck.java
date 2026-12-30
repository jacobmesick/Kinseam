package org.alchemy.core;

import java.awt.Color;
import java.awt.geom.GeneralPath;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The Topography node: contour lines along a stroke, and the one land that all strokes share */
public final class LandNodeCheck {

    static final String NODES = "node t topography 0 0\nset t.rough = 0\nset t.roll = 0\nset t.push = 0\nset t.rise = 0\nwire pen.o -> t.a\nnode m mine 0 0\n"
            + "node l1 layer 0 0\nwire t.o -> l1.a\nwire m.o -> l1.c\nwire l1.o -> out.1\nnode l2 layer 0 0\nwire t.index -> l2.a\nwire m.o -> l2.c\nwire l2.o -> out.2\n";

    static void need(boolean ok, String what) {
        VineNodeCheck.need(ok, what);
    }

    static final List<AlcShape> OTHERS = new ArrayList<AlcShape>();

    static AlcGraphLand.Ground ground() {
        return new AlcGraphLand.Ground() {

            @Override
            protected Collection<AlcShape> others() {
                return OTHERS;
            }
        };
    }

    static AlcGraphRun stroke(String nodes, AlcGraphLand.Ground g, float dy, int colour, final boolean[] here) {
        AlcGraphParts.Ink k = GraphRunCheck.ink(90, 7);
        for (int i = 0; i < k.n; i++) {
            k.ys[i] += dy;
        }
        k.c1 = new Color(colour);
        k.ground = g;
        k.here = new AlcGraphLand.Here() {

            public boolean here() {
                return here[0];
            }
        };
        return GraphRunCheck.run(nodes, k, new AlcGraphPins());
    }

    /** a frame of several strokes on one canvas */
    static void frames(GraphRunCheck.Fake m, int n, AlcGraphRun... rs) {
        for (int f = 0; f < n; f++) {
            GraphRunCheck.now += 16;
            for (AlcGraphRun r : rs) {
                r.advance(16, m, GraphRunCheck.now, 100);
            }
            for (AlcGraphRun r : rs) {
                r.layout(GraphRunCheck.now);
            }
        }
    }

    static int points(AlcGraphRun r) {
        int n = 0;
        for (AlcGraphRun.Piece p : r.shown()) {
            for (java.awt.geom.PathIterator i = p.path.getPathIterator(null); !i.isDone(); i.next()) {
                n++;
            }
        }
        return n;
    }

    static Set<Integer> colours(AlcGraphRun r) {
        Set<Integer> l = new HashSet<Integer>();
        for (AlcGraphRun.Piece p : r.shown()) {
            l.add(p.colour.getRGB() & 0xFFFFFF);
        }
        return l;
    }

    /** the most rings on one another: how many lines cross a straight line up from the middle */
    static double tall(AlcGraphRun r) {
        java.awt.geom.Rectangle2D b = null;
        for (AlcGraphRun.Piece p : r.shown()) {
            b = b == null ? p.path.getBounds2D() : b.createUnion(p.path.getBounds2D());
        }
        return b == null ? 0 : b.getHeight();
    }

    public static void main(String[] args) throws Exception {
        GraphRunCheck.Fake quiet = FieldNodeCheck.quiet().set("Bass", 0).set("Change", 0);
        boolean[] on = {true}, two = {true};
        AlcGraphRun a = stroke(NODES, ground(), 0, 0xff0000, on), b = stroke(NODES, ground(), 0, 0xff0000, on);
        frames(quiet, 3, a);
        frames(quiet, 3, b);
        String alone = GraphRunCheck.print(a.shown());
        need(a.shown().size() == 2 && a.shown().get(0).width == 1 && a.shown().get(1).width == 2, "lines, and every fifth one heavier (" + a.shown().size() + ")");
        need(alone.equals(GraphRunCheck.print(b.shown())), "the same stroke makes the same lines");
        frames(quiet, 30, a);
        need(alone.equals(GraphRunCheck.print(a.shown())), "with nothing to move them they rest");
        int moves = 0;
        for (java.awt.geom.PathIterator i = a.shown().get(0).path.getPathIterator(null); !i.isDone(); i.next()) {
            moves += i.currentSegment(new float[6]) == 0 ? 1 : 0;
        }
        need(moves < 40, "each line is one line, not a piece for each cell (" + moves + " of " + points(a) + " points)");

        // one land
        AlcGraphLand.Ground g = ground();
        a = stroke(NODES, g, 0, 0xff0000, on);
        b = stroke(NODES, g, 50, 0x0000ff, two);
        frames(quiet, 3, a);
        need(alone.equals(GraphRunCheck.print(a.shown())), "alone on the canvas: as before");
        frames(quiet, 3, a, b);
        String both = GraphRunCheck.print(a.shown());
        need(!alone.equals(both), "another stroke next to it: their hills add up");
        need(colours(a).size() > 3 && colours(a).contains(0xff0000) && !colours(a).contains(0x0000ff), "and their colours fade into each other (" + colours(a).size() + ")");
        two[0] = false;
        frames(quiet, 3, a);
        need(alone.equals(GraphRunCheck.print(a.shown())), "Undo: the land is as it was");
        two[0] = true;
        frames(quiet, 3, a, b);
        need(both.equals(GraphRunCheck.print(a.shown())), "Redo: the hill is back");
        a = stroke(NODES + "set t.blend = 0\n", g = ground(), 0, 0xff0000, on);
        b = stroke(NODES + "set t.blend = 0\n", g, 50, 0x0000ff, on);
        frames(quiet, 3, a, b);
        need(colours(a).size() == 1 && colours(b).size() == 1, "Blend 0: each keeps its own colour");

        // what others drew
        GeneralPath line = new GeneralPath();
        line.moveTo(0, 230);
        line.lineTo(640, 230);
        for (int i = 0; i < 80; i++) {
            line.lineTo(640 - i * 8, 230);
        }
        OTHERS.add(new AlcShape(line, Color.WHITE, 255, 1, 1));
        a = stroke(NODES, ground(), 0, 0xff0000, on);
        frames(quiet, 3, a);
        need(!alone.equals(GraphRunCheck.print(a.shown())), "what another brush drew lifts the land");
        a = stroke(NODES + "set t.terrain = 0\n", ground(), 0, 0xff0000, on);
        frames(quiet, 3, a);
        need(alone.equals(GraphRunCheck.print(a.shown())), "Terrain 0: it doesn't");
        OTHERS.clear();

        // the music
        a = stroke(NODES.replace("rise = 0", "rise = 100"), ground(), 0, 0xff0000, on);
        frames(quiet, 3, a);
        double low = tall(a);
        frames(RootsNodeCheck.loud().set("Bass", 1), 3, a);
        need(tall(a) > low + 5, "Rise: the bass swells the hill (" + low + ", " + tall(a) + ")");
        a = stroke(NODES.replace("push = 0", "push = 100"), g = ground(), 0, 0xff0000, on);
        b = stroke(NODES.replace("push = 0", "push = 100"), g, 0, 0xff0000, on);
        GraphRunCheck.Fake m = RootsNodeCheck.kick(quiet, 1);
        frames(m, 3, a);
        String before = GraphRunCheck.print(a.shown());
        frames(RootsNodeCheck.kick(quiet, 2), 60, a);
        need(!before.equals(GraphRunCheck.print(a.shown())), "Push: a kick moves the rings");
        need(!GraphRunCheck.print(a.shown()).equals(before), "and they stay there");

        // by height
        a = stroke(NODES.replace("wire m.o -> l1.c", "node s src-along 0 0\nwire s.o -> l1.c").replace("node l2", "set l1.c1 = #000000\nset l1.c2 = #ffffff\nnode l2"), ground(), 0, 0xff0000, on);
        frames(quiet, 3, a);
        need(colours(a).size() > 4, "Along in the Layer's colour: coloured by height (" + colours(a).size() + ")");

        AlcGraph gr = AlcGraph.read(AlcGraphBrushes.BUILT_IN.get("Topography nodes"));
        need(gr.kept.isEmpty() && gr.problems().isEmpty(), "Topography nodes reads without a word " + gr.kept + gr.problems());
        AlcGraphRun r = new AlcGraphRun(gr, GraphRunCheck.ink(90, 7), new AlcGraphPins());
        VineNodeCheck.play(r, RootsNodeCheck.loud(), 500);
        need(r.shown().size() == 2 && r.trimmed().isEmpty(), "and draws, on its own too (" + r.shown().size() + ")");
        System.exit(VineNodeCheck.fails == 0 ? 0 : 1);
    }
}
