package org.alchemy.core;

import java.awt.Color;
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;

/** The new engine's stroke room: which strokes solid ones cover, how many fit, and that ink gives the outline it stands for */
public class StrokeRoomCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        fails += ok ? 0 : 1;
    }

    static AlcStrokeRoom.Seen box(double x, double y, double w, double h, boolean solid) {
        AlcStrokeRoom.Seen s = new AlcStrokeRoom.Seen();
        s.path = new GeneralPath(new Rectangle2D.Double(x, y, w, h));
        s.solid = solid;
        return s;
    }

    static boolean first(AlcStrokeRoom.Seen... s) {
        int[] own = new int[s.length];
        for (int i = 0; i < own.length; i++) {
            own[i] = i;
        }
        return AlcStrokeRoom.covered(s, own, s.length, 1920, 1080)[0];
    }

    static AlcShape shape(Color c, int alpha) {
        return new AlcShape(new GeneralPath(new Rectangle2D.Double(0, 0, 50, 50)), c, alpha, AlcConstants.STYLE_FILL, 1);
    }

    public static void main(String[] a) throws Exception {
        need(first(box(300, 300, 100, 100, true), box(200, 200, 400, 400, true)), "a stroke under a solid one is covered");
        need(!first(box(300, 300, 100, 100, true), box(200, 200, 400, 400, false)), "not under a see-through one");
        need(!first(box(300, 300, 100, 100, true), box(320, 200, 400, 400, true)), "not when an edge sticks out");
        need(!first(box(300, 300, 100, 100, true), box(299, 299, 102, 102, true)), "not when it only just fits (its cover may move)");
        need(!first(box(200, 200, 400, 400, true), box(300, 300, 100, 100, true)), "not by a smaller one on top");
        need(first(box(300, 300, 100, 100, true), box(200, 200, 150, 400, true), box(340, 200, 200, 400, true)), "covered by two together");
        AlcStrokeRoom.Seen empty = new AlcStrokeRoom.Seen();
        empty.path = new GeneralPath();
        need(!first(empty, box(200, 200, 400, 400, true)), "an empty stroke is left alone");
        AlcStrokeRoom.Seen unknown = new AlcStrokeRoom.Seen();
        need(!first(unknown, box(200, 200, 400, 400, true)), "a stroke whose outline isn't known is drawn");
        AlcStrokeRoom.Seen m = box(300, 300, 100, 100, true);
        m.mirror = new AffineTransform[]{AffineTransform.getTranslateInstance(900, 0)};
        need(!first(m, box(200, 200, 400, 400, true)), "a mirror copy in the open keeps the stroke");
        boolean[] two = AlcStrokeRoom.covered(new AlcStrokeRoom.Seen[]{box(300, 300, 50, 50, true), box(900, 300, 50, 50, true), box(200, 200, 400, 400, true)},
                new int[]{0, 0, 1}, 2, 1920, 1080);
        need(!two[0], "a stroke of two parts, one in the open, is drawn");

        need(AlcStrokeRoom.solid(shape(Color.RED, 255)), "solid colour is solid");
        need(!AlcStrokeRoom.solid(shape(Color.RED, 200)), "see-through isn't");
        AlcShape add = shape(Color.RED, 255);
        add.setBlend(AlcConstants.BLEND_ADD);
        need(!AlcStrokeRoom.solid(add), "glowing isn't");
        AlcShape shine = shape(Color.RED, 255);
        shine.setShading(AlcShape.SHADE_GLASS, .5f, 0);
        need(!AlcStrokeRoom.solid(shine), "glass isn't");
        AlcShape going = shape(Color.RED, 255);
        going.setLeave(.5f);
        need(!AlcStrokeRoom.solid(going) && going.drawAlpha() == 128, "one fading out isn't, and is half there");
        AlcShape grad = shape(Color.RED, 255);
        grad.setGradientPaint(new java.awt.GradientPaint(0, 0, Color.RED, 9, 9, new Color(0, 0, 255, 100)));
        need(!AlcStrokeRoom.solid(grad), "a gradient to see-through isn't");

        need(Math.abs(AlcStrokeRoom.fits(100, 5, 4, 1, 0, 16.667f) - 182) < 3, "100 strokes in 5 ms, 4 ms of the rest: about 182 fit (each costs a little more when there are more)");
        need(AlcStrokeRoom.fits(100, .1f, 4, 10, 0, 16.667f) < 145, "the card can be the slow one");
        need(AlcStrokeRoom.fits(500, 5, 4, 1, 200, 16.667f) == 300, "strokes waiting their turn don't fit");
        need(AlcStrokeRoom.fits(40, 50, 40, 1, 0, 16.667f) == AlcStrokeRoom.LEAST, "never fewer than the least");

        need(Math.abs(AlcStrokeRoom.paced(100, 10.3f, 11.9f, 16.667f) - 88) < 2, "drawing may take two thirds of a frame: about 88 fit");

        // ink: the outline is the one the brushes built
        float[] x = {10, 60, 90, 200}, y = {10, 40, 20, 90}, h = {1, 5, 3, 2};
        AlcInk k = AlcInk.line(new AlcInk.Line(x, y, h, 4), 6);
        GeneralPath[] was = {new GeneralPath()};
        float[][] o = AlcLab.offset(x, y, 4, 6);
        AlcLab.ribbon(was[0], o[0], o[1], 4, h);
        need(same(k.outline(), was[0]), "a line's outline is the same as without the engine");
        AlcInk.Marks sp = AlcInk.particles("sparks", null, 4);
        GeneralPath q = new GeneralPath();
        for (int i = 0; i < 9; i++) {
            sp.particle(i * 30, i * 7, 3 + i, 10 * i, i % 3 * 200 - 100, i * 40 - 90, 1);
            AlcEmit.mark(q, "sparks", null, i * 30, i * 7, 3 + i, 10 * i, i % 3 * 200 - 100, i * 40 - 90, 1);
        }
        need(same(sp.ink().outline(), q), "sparks' too");
        AlcShape s = new AlcShape(new GeneralPath(), Color.RED, 255, AlcConstants.STYLE_FILL, 1);
        s.setInk(k);
        AlcShape c = (AlcShape) s.clone();
        need(s.getInk() == k && same(s.getPath(), was[0]) && same(c.getPath(), was[0]), "a shape gives that outline to whoever asks, and stays ink");
        s.move(5, 0);
        need(s.getInk() == null && Math.abs(s.getPath().getBounds2D().getX() - was[0].getBounds2D().getX() - 5) < 1e-3
                && same(k.outline(), was[0]), "moved, it is an outline of its own");
        AffineTransform t = new AffineTransform(-2, 0, 0, 2, 100, 7);
        need(near(k.moved(t, 2).outline().getBounds2D(), was[0].createTransformedShape(t).getBounds2D()), "flipped and twice as big, it is where its outline would be");
        System.out.println(fails == 0 ? "STROKE ROOM OK" : "STROKE ROOM FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }

    static boolean near(Rectangle2D a, Rectangle2D b) {
        return Math.abs(a.getX() - b.getX()) + Math.abs(a.getY() - b.getY()) + Math.abs(a.getMaxX() - b.getMaxX()) + Math.abs(a.getMaxY() - b.getMaxY()) < .01;
    }

    static boolean same(GeneralPath a, GeneralPath b) {
        java.awt.geom.PathIterator i = a.getPathIterator(null), j = b.getPathIterator(null);
        float[] p = new float[6], q = new float[6];
        for (; !i.isDone() && !j.isDone(); i.next(), j.next()) {
            java.util.Arrays.fill(p, 0);
            java.util.Arrays.fill(q, 0);
            if (i.currentSegment(p) != j.currentSegment(q)) {
                return false;
            }
            for (int n = 0; n < 6; n++) {
                if (Math.abs(p[n] - q[n]) > .002f) {
                    return false;
                }
            }
        }
        return i.isDone() && j.isDone();
    }
}
