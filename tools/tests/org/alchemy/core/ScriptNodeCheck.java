package org.alchemy.core;

import java.awt.geom.Rectangle2D;

/** Calligraphy: what Waveform Calligraphy nodes is made of */
public final class ScriptNodeCheck {

    static void need(boolean ok, String what) {
        VineNodeCheck.need(ok, what);
    }

    /** a flat stroke of 400 px, with the same sound written into it all along */
    static AlcGraphRun run(String more, float left, float right) {
        AlcGraph g = AlcGraph.read("nodebrush = 1\nnode out brush 0 0\nnode pen pen 0 0\nnode c calligraphy 0 0\nset c.angle = 90\nset c.width = 20\nset c.sway = 0\nset c.wave = 0\nset c.tilt = 0\nset c.swell = 0\nset c.splash = 0\n"
                + "wire pen.o -> c.a\nnode l layer 0 0\nwire c.o -> l.a\nwire l.o -> out.1\nnode d layer 0 0\nwire c.drops -> d.a\nwire d.o -> out.2\n" + more);
        need(g.problems().isEmpty(), "reads " + g.problems());
        need(AlcGraphRun.drawnSources(g).size() == 2, "the sound at both edges is kept as each point is drawn");
        AlcGraphParts.Ink k = GraphRunCheck.ink(100, 7);
        for (int e = 0; e < 2; e++) {
            float[] v = new float[100];
            java.util.Arrays.fill(v, e == 0 ? left : right);
            k.drawn.put(AlcGraphScript.EDGES[e], v);
        }
        for (int i = 0; i < 100; i++) {
            k.xs[i] = 100 + i * 4;
            k.ys[i] = 200;
        }
        k.born = GraphRunCheck.now;
        return new AlcGraphRun(g, k, new AlcGraphPins());
    }

    static Rectangle2D box(AlcGraphRun r, int layer) {
        for (AlcGraphRun.Piece p : r.shown()) {
            if (p.layer == layer && !p.path.getBounds2D().isEmpty()) {
                return p.path.getBounds2D();
            }
        }
        return new Rectangle2D.Double();
    }

    static boolean near(double a, double b) {
        return Math.abs(a - b) < 0.3;
    }

    public static void main(String[] args) throws Exception {
        GraphRunCheck.Fake m = FieldNodeCheck.quiet().set("Bass", 0).set("Note", 0.5f);
        m.hits.put("Kick random", 0L);
        m.hits.put("Hat random", 0L);
        AlcGraph g = AlcGraph.read(AlcGraphBrushes.BUILT_IN.get("Waveform Calligraphy nodes"));
        need(g.kept.isEmpty() && g.problems().isEmpty(), "Waveform Calligraphy nodes reads without a word " + g.kept + g.problems());

        AlcGraphRun r = run("", 0, 0);
        VineNodeCheck.play(r, m, 32);
        need(near(box(r, 0).getHeight(), 20), "across the nib: its whole width (" + box(r, 0).getHeight() + ")");
        need(!r.op("c").live, "with nothing for the music to do it holds still");
        r = run("set c.angle = 0\nset c.hair = 25\n", 0, 0);
        VineNodeCheck.play(r, m, 32);
        need(near(box(r, 0).getHeight(), 5), "along it: the hairline (" + box(r, 0).getHeight() + ")");
        r = run("", 1, -1);
        VineNodeCheck.play(r, m, 32);
        Rectangle2D b = box(r, 0);
        need(near(b.getMaxY() - 200, 12.5) && near(200 - b.getMinY(), 7.5), "the sound it was written with is in each edge (" + b + ")");

        r = run("set c.swell = 100\nset c.dry = 1\n", 0, 0);
        VineNodeCheck.play(r, m, 32);
        m.hits.put("Kick random", 1L);
        VineNodeCheck.play(r, m, 16);
        need(box(r, 0).getHeight() > 27, "a kick swells wet ink (" + box(r, 0).getHeight() + ")");
        VineNodeCheck.play(r, m, 2500);
        m.hits.put("Kick random", 2L);
        VineNodeCheck.play(r, m, 16);
        need(near(box(r, 0).getHeight(), 20), "and not dry ink (" + box(r, 0).getHeight() + ")");

        r = run("set c.splash = 100\n", 0, 0);
        VineNodeCheck.play(r, m, 32);
        need(box(r, 1).isEmpty(), "no droplets before a hat");
        m.hits.put("Hat random", 1L);
        VineNodeCheck.play(r, m, 16);
        need(!box(r, 1).isEmpty(), "a hat flicks some off");
        VineNodeCheck.play(r, m, 800);
        need(box(r, 1).isEmpty(), "and they are gone in a moment");

        AlcGraphScript.Recorder rec = new AlcGraphScript.Recorder();
        float[] w = new float[1024];
        for (int i = 0; i < w.length; i++) {
            w[i] = i / 1024f;
        }
        float one = rec.next(0, w, 100), two = rec.next(0, w, 100), other = rec.next(1, w, 100);
        need(one > two && one > other && two > 0.9f, "points written in one moment take the samples one after another");
        for (int i = 0; i < 500; i++) {
            float v = rec.next(1, w, 100);
            if (v < 0 || v > 1) {
                need(false, "however many there are");
                break;
            }
        }
        need(rec.next(0, null, 116) == 0, "silence leaves a clean edge");
        System.exit(VineNodeCheck.fails == 0 ? 0 : 1);
    }
}
