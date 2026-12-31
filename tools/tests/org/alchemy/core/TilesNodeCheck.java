package org.alchemy.core;

import java.awt.TexturePaint;
import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;

/** Kinseam: the Tiles, Lightning, Silk strands, Storm cloud, Circuit and Two textures nodes, and the brushes made with them */
public class TilesNodeCheck {

    static void need(boolean ok, String what) {
        VineNodeCheck.need(ok, what);
    }

    static final String TWO = "node k layer 0 0\nwire k.o -> out.2\nwire x.o -> l.a\n";

    /** the pixels a shape is painted with */
    static int[] tile(AlcGraphRun.Piece p) {
        java.awt.image.BufferedImage b = ((TexturePaint) p.look.fill).getImage();
        return b.getRGB(0, 0, b.getWidth(), b.getHeight(), null, 0, b.getWidth());
    }

    static Rectangle2D lies(AlcGraphRun.Piece p) {
        return ((TexturePaint) p.look.fill).getAnchorRect();
    }

    public static void main(String[] args) throws Exception {
        for (String b : new String[]{"Tessellation nodes", "Lightning nodes", "Silk Ribbon nodes", "Storm Clouds nodes", "Circuit Trace nodes", "Texture Fill nodes"}) {
            AlcGraph g = AlcGraph.read(AlcGraphBrushes.BUILT_IN.get(b));
            need(g.kept.isEmpty() && g.problems().isEmpty(), b + " reads without a word " + g.kept + g.problems());
        }
        SmokeNodeCheck.Song m = new SmokeNodeCheck.Song();

        // tiles
        for (String k : AlcGraphTiles.NAMES) {
            AlcGraphRun r = SmokeNodeCheck.run("tiles", "wire x.o -> l.a\nset x.tiles = " + k + "\n");
            VineNodeCheck.play(r, m, 32);
            Rectangle2D b = SmokeNodeCheck.box(r);
            need(FrostNodeCheck.pieces(r) > 15 && b.getHeight() > 60 && b.getHeight() < 220, k + ": tiles fill the band (" + FrostNodeCheck.pieces(r) + ", " + b.getHeight() + ")");
        }
        AlcGraphRun r = SmokeNodeCheck.run("tiles", "wire x.o -> l.a\nset x.flow = 0\nset x.swell = 0\nset x.sparkle = 0\nset x.flip = 100\n");
        m.loud = 0;
        VineNodeCheck.play(r, m, 3000);
        double still = SmokeNodeCheck.box(r).getHeight();
        AlcGraphRun.Piece was = r.shown().get(0);
        GeneralPath shape = was.path;
        m.kicks++;
        VineNodeCheck.play(r, m, 300);
        need(still > 60 && shape != r.shown().get(0).path, "a kick turns some over");

        // lightning
        m.loud = 0;
        r = SmokeNodeCheck.run("lightning", TWO + "wire x.glow -> k.a\n");
        VineNodeCheck.play(r, m, 48);
        need(r.shown().size() > 1, "a bolt strikes as the pen lifts");
        VineNodeCheck.play(r, m, 2000);
        need(FrostNodeCheck.pieces(r) == 0, "and is gone (" + FrostNodeCheck.pieces(r) + ")");
        m.kicks++;
        VineNodeCheck.play(r, m, 48);
        need(FrostNodeCheck.pieces(r) > 0, "a kick brings another");
        r = SmokeNodeCheck.run("lightning", "wire x.o -> l.a\nset x.stays = stay\nset x.on = hats\n");
        VineNodeCheck.play(r, m, 3000);
        need(FrostNodeCheck.pieces(r) > 0, "or it stays");
        was = r.shown().get(0);
        m.kicks++;
        VineNodeCheck.play(r, m, 100);
        need(was == r.shown().get(0), "and leaves kicks alone when hats bring it");
        m.hats++;
        VineNodeCheck.play(r, m, 100);
        need(was != r.shown().get(0), "hats do");

        // silk
        r = SmokeNodeCheck.run("silk", "wire x.o -> l.a\nset x.width = 60\n");
        VineNodeCheck.play(r, m, 32);
        double narrow = SmokeNodeCheck.box(r).getHeight();
        was = r.shown().get(0);
        m.loud = 1;
        VineNodeCheck.play(r, m, 400);
        need(narrow > 25 && SmokeNodeCheck.box(r).getHeight() > narrow && was != r.shown().get(0), "silk sways, and the bass opens it (" + narrow + " " + SmokeNodeCheck.box(r).getHeight() + ")");
        m.loud = 0;

        // cloud
        r = SmokeNodeCheck.run("cloud", TWO + "wire x.flash -> k.a\n");
        VineNodeCheck.play(r, m, 100);
        need(SmokeNodeCheck.box(r).getHeight() > 40 && r.shown().size() > 1, "a cloud, in shades (" + r.shown().size() + ")");
        boolean lit = false;
        for (int i = 0; i < 30; i++) {
            m.kicks++;
            VineNodeCheck.play(r, m, 60);
            for (AlcGraphRun.Piece p : r.shown()) {
                lit |= p.layer == 1 && p.alpha > 0;
            }
        }
        need(lit, "kicks light it up from inside");

        // circuit
        String plain = "wire x.o -> l.a\nset x.press = 0\nset x.jogs = 0\nset x.cuts = 0\nset x.parts = 0\nset x.ends = plain\n";
        r = SmokeNodeCheck.run("circuit", plain);
        VineNodeCheck.play(r, m, 32);
        Rectangle2D b = SmokeNodeCheck.box(r);
        need(Math.abs(b.getHeight() - 8) < 0.1 && b.getWidth() > 390, "a trace as wide as it is set (" + b + ")");
        was = r.shown().get(0);
        VineNodeCheck.play(r, m, 500);
        need(was == r.shown().get(0), "it rests without music");
        m.kicks++;
        VineNodeCheck.play(r, m, 32);
        need(SmokeNodeCheck.box(r).getHeight() > 9.5, "a kick makes it thicker (" + SmokeNodeCheck.box(r).getHeight() + ")");
        VineNodeCheck.play(r, m, 3000);
        need(Math.abs(SmokeNodeCheck.box(r).getHeight() - 8) < 0.2, "and it comes back (" + SmokeNodeCheck.box(r).getHeight() + ")");
        r = SmokeNodeCheck.run("circuit", plain + "set x.lines = 3\nset x.gap = 10\n");
        VineNodeCheck.play(r, m, 32);
        need(Math.abs(SmokeNodeCheck.box(r).getHeight() - 44) < 0.2, "three lines side by side (" + SmokeNodeCheck.box(r).getHeight() + ")");
        AlcGraph g = AlcGraph.read("nodebrush = 1\nnode out brush 0 0\nnode pen pen 0 0\nnode l layer 0 0\nwire l.o -> out.1\nnode x circuit 0 0\nwire pen.o -> x.a\n" + plain);
        AlcGraphParts.Ink k = GraphRunCheck.ink(100, 7);
        for (int i = 0; i < 100; i++) {
            k.xs[i] = 100 + i * 4;
            k.ys[i] = 300 + (float) Math.sin(i / 9.0) * 70;
        }
        r = new AlcGraphRun(g, k, new AlcGraphPins());
        VineNodeCheck.play(r, m, 32);
        AlcGraphParts.Path p = r.op("x").paths[0];
        boolean straight = true;
        for (int i = 1; i < p.n; i++) {
            double a = Math.toDegrees(Math.atan2(p.ys[i] - p.ys[i - 1], p.xs[i] - p.xs[i - 1])) / 45;
            straight &= Math.abs(a - Math.round(a)) < 0.02;
        }
        need(straight && r.op("x").pointsOn("turns").n > 4, "a wave runs across, up and slantwise only (" + r.op("x").pointsOn("turns").n + " corners)");

        // two textures
        String fill = "node f twotextures 0 0\nwire f.o -> l.c\nwire x.o -> l.a\nset x.width = 80\n";
        r = SmokeNodeCheck.run("ribbon", fill + "set f.drift = 0\n");
        VineNodeCheck.play(r, m, 32);
        was = r.shown().get(0);
        need(r.shown().size() == 1 && was.look.fill instanceof TexturePaint, "one shape, painted with pictures");
        VineNodeCheck.play(r, m, 500);
        need(was == r.shown().get(0), "it rests without music and Drift");
        int[] before = tile(was);
        Rectangle2D lay = lies(was);
        AlcShape s = new AlcShape(new GeneralPath());
        s.setTexturePaint(was.look.fill);
        AlcGraphRun.keep(s);
        m.kicks++;
        VineNodeCheck.play(r, m, 48);
        was = r.shown().get(0);
        need(lies(was).getWidth() > lay.getWidth() + 20, "a kick makes them grow (" + lay.getWidth() + " " + lies(was).getWidth() + ")");
        need(Math.abs(lies(was).getCenterX() - lay.getCenterX()) > 1, "and jump");
        long bright = 0, dim = 0;
        int[] now = tile(was);
        for (int i = 0; i < now.length; i += 97) {
            bright += (now[i] >>> 24) + (now[i] & 255);
            dim += (before[i] >>> 24) + (before[i] & 255);
        }
        need(bright > dim, "and flash (" + dim + " " + bright + ")");
        for (int i = 0; i < 60; i++) {
            m.kicks++;
            VineNodeCheck.play(r, m, 32);
        }
        java.awt.image.BufferedImage kept = ((TexturePaint) s.getTexturePaint()).getImage();
        need(java.util.Arrays.equals(before, kept.getRGB(0, 0, 512, 512, null, 0, 512)), "a frozen stroke keeps its picture");
        AlcGraphRun one = SmokeNodeCheck.run("ribbon", fill), two = SmokeNodeCheck.run("ribbon", fill), rest = SmokeNodeCheck.run("ribbon", fill + "set f.drift = 0\n");
        SmokeNodeCheck.Song quiet = new SmokeNodeCheck.Song();
        for (int i = 1; i < 90; i++) {
            for (AlcGraphRun q : new AlcGraphRun[]{one, two, rest}) {
                q.advance(16, quiet, 900000 + i * 16, 100);
                q.layout(900000 + i * 16);
            }
            if (i == 5) {
                before = tile(rest.shown().get(0));
            }
        }
        need(((TexturePaint) one.shown().get(0).look.fill).getImage() == ((TexturePaint) two.shown().get(0).look.fill).getImage(), "strokes that look the same share a tile");
        need(java.util.Arrays.equals(before, tile(rest.shown().get(0))), "and nobody paints over one that rests");
        r = SmokeNodeCheck.run("ribbon", fill + "set f.holes = fill/none of that name.png\nset f.tones = fill/seams.png\n");
        VineNodeCheck.play(r, m, 32);
        need(tile(r.shown().get(0))[0] >>> 24 > 0, "a picture that is missing leaves solid paint");

        // by its shape
        for (int c = 0; c < 2; c++) {
            g = AlcGraph.read("nodebrush = 1\nnode out brush 0 0\nnode pen pen 0 0\nnode l layer 0 0\nwire l.o -> out.1\nnode x drawnline 0 0\nset x.as = by its shape\nset x.size = 5\nwire pen.o -> x.a\nwire x.o -> l.a\n");
            for (int i = 0; i < 100; i++) {
                k.xs[i] = c == 0 ? 100 + i * 4 : 300 + 80 * (float) Math.cos(i * 0.0634);
                k.ys[i] = c == 0 ? 300 : 300 + 80 * (float) Math.sin(i * 0.0634);
            }
            r = new AlcGraphRun(g, k, new AlcGraphPins());
            VineNodeCheck.play(r, m, 32);
            need(Float.isNaN(r.shown().get(0).width) == (c == 1), c == 0 ? "a straight stroke is a line" : "a circle is filled");
        }
        System.exit(VineNodeCheck.fails == 0 ? 0 : 1);
    }
}
