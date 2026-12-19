/*
 * Kinseam test: a stroke's Motion carry and fade (AlcShape) - drawn where the carry puts it,
 * Mirror copies and dots following, faded paints, baking, and snapshots saving the carried place.
 * Run from the repo root after ./build.sh:
 *   javac -cp dist/Kinseam.jar -d /tmp/cc tools/tests/org/alchemy/core/CarryCheck.java
 *   java -cp /tmp/cc:dist/Kinseam.jar org.alchemy.core.CarryCheck
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.TexturePaint;
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;

public class CarryCheck implements AlcConstants {

    static int fails;

    static void need(boolean ok, String what) {
        if (!ok) {
            fails++;
        }
        System.out.println((ok ? "ok   " : "FAIL ") + what);
    }

    static AlcShape square() {
        return new AlcShape(new GeneralPath(new Rectangle2D.Float(10, 10, 10, 10)), Color.RED, 255, STYLE_FILL, 1);
    }

    static BufferedImage draw(AlcShape s) {
        BufferedImage img = new BufferedImage(120, 60, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        AlcParallel.drawShape(g, s);
        g.dispose();
        return img;
    }

    static boolean painted(BufferedImage img, int x, int y) {
        return (img.getRGB(x, y) >>> 24) > 128;
    }

    public static void main(String[] a) throws Exception {
        AffineTransform right50 = AffineTransform.getTranslateInstance(50, 0);

        // the carry moves what is drawn, not the brush's path
        AlcShape s = square();
        int before = s.changes;
        s.setCarry(right50);
        need(s.changes != before, "setCarry counts as a change");
        need(s.getCarry() != null && s.getCarry().getTranslateX() == 50, "getCarry");
        need(near(s.drawPath().getBounds2D().getX(), 60), "drawPath is carried: " + s.drawPath().getBounds2D());
        need(near(s.getPath().getBounds2D().getX(), 10), "the path itself stays where the brush put it");
        need(s.drawPath() == s.drawPath(), "drawPath is cached while nothing changes");
        need(s.drawBounds().contains(65, 15) && !s.drawBounds().contains(15, 15), "drawBounds follow the carry");
        BufferedImage img = draw(s);
        need(painted(img, 65, 15) && !painted(img, 15, 15), "drawn where the carry puts it");

        // a new path from the brush is carried too
        s.setPath(new GeneralPath(new Rectangle2D.Float(0, 40, 10, 10)));
        need(near(s.drawPath().getBounds2D().getX(), 50) && near(s.drawPath().getBounds2D().getY(), 40),
                "a new brush path is carried: " + s.drawPath().getBounds2D());

        // Mirror copies follow the carried stroke
        AlcShape m = square();
        m.setMirror(new AffineTransform[]{AffineTransform.getTranslateInstance(0, 30)});
        m.setCarry(right50);
        img = draw(m);
        need(painted(img, 65, 45) && !painted(img, 15, 45), "the mirror copy follows the carry");
        need(m.drawBounds().contains(65, 45), "drawBounds include the carried copy");

        // dots (stamped sprites) follow the carry
        AlcShape d = new AlcShape(new GeneralPath(), Color.RED, 255, STYLE_FILL, 1);
        GeneralPath dp = new GeneralPath();
        AlcDotSprites.outline(dp, AlcDotSprites.ELLIPSE, 15, 15, 5);
        d.setPath(dp);
        d.setDots(new float[]{15}, new float[]{15}, new float[]{5}, new byte[]{AlcDotSprites.ELLIPSE}, 1, false);
        d.setCarry(right50);
        img = draw(d);
        need(painted(img, 65, 15) && !painted(img, 15, 15), "dots are drawn where the carry puts them");

        // no carry: drawPath is the path
        AlcShape plain = square();
        need(plain.drawPath() == plain.getPath(), "no carry: drawPath is the path");

        // fade scales the drawn alpha, not the stroke's own
        AlcShape f = square();
        f.setFade(0.5f);
        Color fc = (Color) f.getPaint();
        need(Math.abs(fc.getAlpha() - 127.5) <= 1 && fc.getRed() == 255, "faded colour has half alpha: " + fc.getAlpha());
        need(Math.abs(f.drawAlpha() - 127.5) <= 1, "drawAlpha is faded: " + f.drawAlpha());
        need(f.getAlpha() == 255, "getAlpha stays the stroke's own");
        need(f.getFade() == 0.5f, "getFade");
        f.setFade(7f);
        need(f.getFade() == 1f && f.getPaint() == f.getColor(), "fade clamps to 1, and 1 is the plain colour");
        img = draw(square());
        int full = img.getRGB(15, 15) >>> 24;
        AlcShape f2 = square();
        f2.setFade(0.5f);
        int half = draw(f2).getRGB(15, 15) >>> 24;
        need(Math.abs(half - full / 2) <= 2, "a faded stroke is drawn half see-through: " + half + " of " + full);

        // gradients fade, textures are left alone
        AlcShape gs = square();
        gs.setGradientPaint(new GradientPaint(0, 0, new Color(255, 0, 0, 200), 10, 0, new Color(0, 0, 255, 100)));
        gs.setFade(0.5f);
        GradientPaint gp = (GradientPaint) gs.getPaint();
        need(Math.abs(gp.getColor1().getAlpha() - 100) <= 1 && Math.abs(gp.getColor2().getAlpha() - 50) <= 1,
                "gradient colours fade: " + gp.getColor1().getAlpha() + ", " + gp.getColor2().getAlpha());
        AlcShape ts = square();
        TexturePaint tp = new TexturePaint(new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB), new Rectangle2D.Float(0, 0, 2, 2));
        ts.setTexturePaint(tp);
        ts.setFade(0.5f);
        need(ts.getPaint() == tp, "texture paint is left as it is");

        // baking moves the path (and spine and gradient) and clears the carry
        AlcShape b = square();
        java.lang.reflect.Field sf = AlcShape.class.getDeclaredField("spine");
        sf.setAccessible(true);
        java.util.ArrayList<Point2D.Float> sp = new java.util.ArrayList<Point2D.Float>();
        sp.add(new Point2D.Float(12, 12));
        sf.set(b, sp);
        b.setGradientPaint(new GradientPaint(10, 10, Color.RED, 20, 10, Color.BLUE));
        GeneralPath brushPath = new GeneralPath(new Rectangle2D.Float(10, 10, 10, 10));
        b.setPath(brushPath);
        b.setCarry(right50);
        b.bakeCarry();
        need(b.getCarry() == null && near(b.getPath().getBounds2D().getX(), 60), "bake moves the path: " + b.getPath().getBounds2D());
        need(b.getPath() == brushPath, "bake keeps the same path object");
        need(b.drawPath() == b.getPath(), "after bake drawPath is the path");
        need(near(b.getSpine().get(0).x, 62), "bake moves the spine: " + b.getSpine().get(0));
        need(near(b.getGradientPaint().getPoint1().getX(), 60), "bake moves the gradient");
        b.bakeCarry();
        need(near(b.getPath().getBounds2D().getX(), 60), "baking with no carry does nothing");

        // Motion's own changes (carry, fade) are not "the brush redrew it" for the audio reactions
        AlcShape oc = square();
        int own = oc.ownChanges(), all = oc.changes;
        oc.setCarry(right50);
        oc.setFade(0.3f);
        need(oc.ownChanges() == own && oc.changes != all, "carry and fade change the drawing, not the stroke's own look");
        oc.setPath(new GeneralPath(new Rectangle2D.Float(0, 0, 5, 5)));
        need(oc.ownChanges() != own, "a new path from the brush is an own change");
        own = oc.ownChanges();
        oc.bakeCarry();
        need(oc.ownChanges() != own, "baking moves the path: an own change");

        // snapshots (undo, autosave, .kcanvas) keep the brush's own outline and the carry apart, so a
        // brush brought back with the stroke animates on from the carried place (no jump back)
        AlcShape sn = square();
        sn.setCarry(right50);
        GeneralPath saved = AlcCanvasStore.savedPath(sn);
        need(saved != null && near(saved.getBounds2D().getX(), 10), "snapshot keeps the brush's own outline");
        AlcShape plainSn = square();
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        java.io.DataOutputStream out = new java.io.DataOutputStream(bo);
        AlcCanvasStore.writeCarries(out, java.util.Arrays.asList(plainSn, sn));
        out.close();
        AlcShape back0 = square(), back1 = square();
        AlcCanvasStore.readCarries(new java.io.DataInputStream(new java.io.ByteArrayInputStream(bo.toByteArray())),
                new AlcShape[]{back0, back1});
        need(back0.getCarry() == null && back1.getCarry() != null && near(back1.drawPath().getBounds2D().getX(), 60),
                "the carry is saved and put back: " + back1.drawPath().getBounds2D());

        // a gradient travels with the carry
        AlcShape gc = square();
        gc.setGradientPaint(new GradientPaint(10, 10, Color.RED, 20, 10, Color.BLUE));
        gc.setCarry(right50);
        GradientPaint cg = (GradientPaint) gc.getPaint();
        need(near(cg.getPoint1().getX(), 60) && near(cg.getPoint2().getX(), 70), "the gradient is carried: " + cg.getPoint1());
        need(near(gc.getGradientPaint().getPoint1().getX(), 10), "the stroke's own gradient stays the brush's");
        gc.setFade(0.5f);
        cg = (GradientPaint) gc.getPaint();
        need(near(cg.getPoint1().getX(), 60) && cg.getColor1().getAlpha() < 200, "carried and faded together");

        // fog keeps dots that may overlap on the fast stamped path (an opaque stroke only faded by fog)
        AlcShape fd = new AlcShape(new GeneralPath(), Color.RED, 255, STYLE_FILL, 1);
        GeneralPath fdp = new GeneralPath();
        AlcDotSprites.outline(fdp, AlcDotSprites.ELLIPSE, 15, 15, 5);
        fd.setPath(fdp);
        fd.setDots(new float[]{15}, new float[]{15}, new float[]{5}, new byte[]{AlcDotSprites.ELLIPSE}, 1, true);
        fd.setFade(0.5f);
        long refusedBefore = AlcDotSprites.refused;
        int fdA = draw(fd).getRGB(15, 15) >>> 24;
        need(AlcDotSprites.refused == refusedBefore, "faded overlapping dots are still stamped");
        need(Math.abs(fdA - 127) <= 3, "and drawn half see-through: " + fdA);

        System.out.println(fails == 0 ? "CARRY OK" : "CARRY FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }

    static boolean near(double a, double b) {
        return Math.abs(a - b) < 0.01;
    }
}
