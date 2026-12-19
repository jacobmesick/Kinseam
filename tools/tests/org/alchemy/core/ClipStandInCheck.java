package org.alchemy.core;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;

/** Clips: the canvas shows stand-ins that follow a brush copy's strokes, moved and scaled into place */
public class ClipStandInCheck {

    static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
        System.out.println("ok   " + what);
    }

    static boolean near(double a, double b) {
        return Math.abs(a - b) < 0.01;
    }

    static GeneralPath rect(float x, float y, float w, float h) {
        return new GeneralPath(new Rectangle2D.Float(x, y, w, h));
    }

    public static void main(String[] args) throws Exception {
        AffineTransform at = AlcClipStandIn.place(100, 50, 0.5f, 10, 10);
        Point2D a = at.transform(new Point2D.Float(10, 10), null), b = at.transform(new Point2D.Float(30, 10), null);
        check(near(a.getX(), 100) && near(a.getY(), 50) && near(b.getX(), 110) && near(b.getY(), 50),
                "the clip's centre lands on the spot and it is half size");

        AlcShape src = new AlcShape(rect(10, 10, 20, 40), new Color(255, 0, 0), 128, AlcConstants.STYLE_STROKE, 4);
        src.setBlend(AlcConstants.BLEND_ADD);
        src.setGradientPaint(new GradientPaint(0, 0, Color.RED, 20, 0, Color.BLUE));
        src.brush = "Pulse Shapes";
        AlcShape s = AlcClipStandIn.make(src, at, 0.5f);
        Rectangle2D r = s.getPath().getBounds2D();
        check(near(r.getX(), 100) && near(r.getY(), 50) && near(r.getWidth(), 10) && near(r.getHeight(), 20),
                "the stand-in's path is moved and scaled: " + r);
        check(s.getLineWidth() == 2f, "its line is scaled too");
        check(s.getColor().getRed() == 255 && s.getAlpha() == 128 && s.getBlend() == AlcConstants.BLEND_ADD
                && s.getStyle() == AlcConstants.STYLE_STROKE, "same colour, transparency, blend and style");
        GradientPaint g = s.getGradientPaint();
        check(g != null && near(g.getPoint1().getX(), 95) && near(g.getPoint2().getX(), 105), "the gradient moves with it");
        check("Pulse Shapes".equals(s.brush), "it remembers the brush");
        check(src.getPath() != s.getPath(), "it has its own path");

        check(!AlcClipStandIn.follow(src, s, at, 0.5f), "nothing changed: nothing to do");
        src.setPath(rect(10, 10, 40, 40));
        check(AlcClipStandIn.follow(src, s, at, 0.5f), "the brush copy changed the stroke: the stand-in follows");
        check(near(s.getPath().getBounds2D().getWidth(), 20), "with the new shape");
        src.setColor(Color.GREEN);
        src.touch();
        AlcClipStandIn.follow(src, s, at, 0.5f);
        check(s.getColor().getGreen() == 255 && s.getColor().getRed() == 0, "and the new colour");

        src.setPath(rect(0, 0, 1, 1));
        src.setDots(new float[]{10, 30}, new float[]{10, 10}, new float[]{4, 6}, new byte[]{0, 0}, 2, false);
        AlcClipStandIn.follow(src, s, at, 0.5f);
        check(s.dots != null && s.dots.n == 2 && near(s.dots.x[0], 100) && near(s.dots.x[1], 110) && near(s.dots.r[1], 3)
                && s.dots.path == s.getPath(), "the fast dots move and shrink with it, on its own path");
        System.out.println("ClipStandInCheck OK");
    }
}
