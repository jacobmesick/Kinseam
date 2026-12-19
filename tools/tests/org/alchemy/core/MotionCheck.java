/*
 * Kinseam test: Motion styles, Breathe and the scene string.
 * Run from the repo root after ./build.sh:
 *   javac -cp dist/Kinseam.jar -d /tmp/mc tools/tests/org/alchemy/core/MotionCheck.java
 *   java -Djava.awt.headless=true -cp /tmp/mc:dist/Kinseam.jar org.alchemy.core.MotionCheck
 */
package org.alchemy.core;

import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;

public class MotionCheck {

    static int fails;

    static void check(boolean ok, String what) {
        if (!ok) {
            fails++;
            System.out.println("FAIL: " + what);
        }
    }

    static boolean near(double a, double b) {
        return Math.abs(a - b) < 0.01;
    }

    static Point2D mid(AffineTransform t, Rectangle2D r) {
        return t.transform(new Point2D.Double(r.getCenterX(), r.getCenterY()), null);
    }

    static double width(AffineTransform t, Rectangle2D r) {
        return t.createTransformedShape(r).getBounds2D().getWidth();
    }

    public static void main(String[] a) throws Exception {
        Point2D.Float c = new Point2D.Float(500, 400);
        Rectangle2D view = new Rectangle2D.Double(0, 0, 1000, 800);
        Rectangle2D right = new Rectangle2D.Double(590, 390, 20, 20);   // middle at c + (100, 0)
        Rectangle2D far = new Rectangle2D.Double(890, 390, 20, 20);     // middle at c + (400, 0)
        double quarter = Math.PI / 2;

        // Together: the whole canvas turns around the centre
        AffineTransform t = AlcMotionMath.transform(AlcMotionMath.TOGETHER, c, right, view, quarter, 1, 0, 0);
        Point2D m = mid(t, right);
        check(near(m.getX(), 500) && near(m.getY(), 500), "Together turns (100,0) to (0,100), got " + m);

        // Each stroke: each turns and zooms around its own middle, which stays put
        t = AlcMotionMath.transform(AlcMotionMath.EACH, c, right, view, quarter, 1.5, 0, 0);
        m = mid(t, right);
        check(near(m.getX(), 600) && near(m.getY(), 400), "Each stroke keeps its middle, got " + m);
        check(near(width(t, right), 30), "Each stroke grows by the zoom, got " + width(t, right));

        // Scatter: strokes fly out from the centre without growing
        t = AlcMotionMath.transform(AlcMotionMath.SCATTER, c, right, view, 0, 1.1, 0, 0);
        m = mid(t, right);
        check(near(m.getX(), 610) && near(m.getY(), 400), "Scatter moves (100,0) out to (110,0), got " + m);
        check(near(width(t, right), 20), "Scatter keeps the size, got " + width(t, right));

        // Whirlpool: strokes near the centre turn further than far ones
        double small = 0.1;
        Point2D mn = mid(AlcMotionMath.transform(AlcMotionMath.WHIRLPOOL, c, right, view, small, 1, 0, 0), right);
        Point2D mf = mid(AlcMotionMath.transform(AlcMotionMath.WHIRLPOOL, c, far, view, small, 1, 0, 0), far);
        double an = Math.atan2(mn.getY() - c.y, mn.getX() - c.x), af = Math.atan2(mf.getY() - c.y, mf.getX() - c.x);
        check(an > af * 1.5 && af > 0, "Whirlpool: near turns " + an + " more than far " + af);
        check(near(mn.distance(c), 100), "Whirlpool keeps the distance, got " + mn.distance(c));

        // Drift moves every style
        t = AlcMotionMath.transform(AlcMotionMath.EACH, c, right, view, 0, 1, 5, -3);
        m = mid(t, right);
        check(near(m.getX(), 605) && near(m.getY(), 397), "drift moves Each stroke, got " + m);

        // Breathe: zoom eases in and out over the bars
        check(near(AlcMotionMath.breathe(0, 0), 1) && near(AlcMotionMath.breathe(13.7, 0), 1), "Breathe off is always 1");
        check(near(AlcMotionMath.breathe(0, 2), 1), "Breathe starts zooming the set way");
        check(near(AlcMotionMath.breathe(8, 2), -1), "after 2 bars it zooms the other way");
        check(near(AlcMotionMath.breathe(16, 2), 1), "after 4 bars it is back");
        check(near(AlcMotionMath.breathe(4, 2), 0), "half way it rests");

        // the scene string round-trips and tolerates junk
        AlcMotionMath.Settings s = new AlcMotionMath.Settings();
        s.on = true; s.style = AlcMotionMath.WHIRLPOOL; s.spin = -40; s.zoom = 12; s.driftX = 3; s.driftY = -7;
        s.react = 60; s.kick = 20; s.breathe = 4; s.centre = AlcMotionMath.CENTRE_PEN;
        String str = s.toString();
        AlcMotionMath.Settings back = AlcMotionMath.Settings.parse(str);
        check(back != null && back.toString().equals(str), "round trip " + str + " -> " + back);
        check(AlcMotionMath.Settings.parse("garbage") == null, "junk is null");
        AlcMotionMath.Settings clamp = AlcMotionMath.Settings.parse("on;9;500;-500;0;0;50;30;99;7");
        check(clamp != null && clamp.style == AlcMotionMath.TOGETHER && clamp.spin == 100 && clamp.zoom == -100
                && clamp.breathe == 8 && clamp.centre == AlcMotionMath.CENTRE_MIDDLE, "values are clamped: " + clamp);
        check(AlcMotionMath.STYLES.length == 5 && AlcMotionMath.CENTRES.length == 3, "5 styles, 3 centres");

        // Tunnel: strokes grow out of the centre, faster the further out they are
        double R = Math.hypot(1000, 800) / 2;
        double kNear = Math.pow(1.1, 1 + 2 * 100 / R), kFar = Math.pow(1.1, 1 + 2 * 400 / R);
        t = AlcMotionMath.transform(AlcMotionMath.TUNNEL, c, right, view, 0, 1.1, 0, 0);
        m = mid(t, right);
        check(near(m.getX(), 500 + 100 * kNear) && near(m.getY(), 400), "Tunnel moves (100,0) out by k, got " + m);
        check(near(width(t, right), 20 * kNear), "Tunnel grows by k " + 20 * kNear + ", got " + width(t, right));
        AffineTransform tf = AlcMotionMath.transform(AlcMotionMath.TUNNEL, c, far, view, 0, 1.1, 0, 0);
        check(near(width(tf, far), 20 * kFar) && width(tf, far) > width(t, right), "Tunnel: far grows faster");
        check(mid(tf, far).getX() - 900 > m.getX() - 600, "Tunnel: far moves out faster");
        t = AlcMotionMath.transform(AlcMotionMath.TUNNEL, c, right, view, 0, 1 / 1.1, 0, 0);
        m = mid(t, right);
        check(width(t, right) < 20 && m.getX() < 600 && m.getX() > 500, "Tunnel below zero pulls in and shrinks, got " + m);

        // Fog: dim near the vanishing point, clear further out, off at 0
        Rectangle2D dot = new Rectangle2D.Double(499, 399, 2, 2);
        check(AlcMotionMath.fog(100, c, dot, view) < 0.05f, "fog 100 hides the centre: " + AlcMotionMath.fog(100, c, dot, view));
        check(near(AlcMotionMath.fog(100, c, far, view), 1), "fog leaves far strokes clear");
        check(near(AlcMotionMath.fog(0, c, dot, view), 1), "fog 0 is off");
        check(Math.abs(AlcMotionMath.fog(50, c, dot, view) - 0.5) < 0.03, "fog 50 at the centre is half");

        // the settings line carries fog; old ten-field lines still read, with fog 40
        AlcMotionMath.Settings tu = new AlcMotionMath.Settings();
        tu.on = true; tu.style = AlcMotionMath.TUNNEL; tu.zoom = 60; tu.fog = 70;
        AlcMotionMath.Settings tb = AlcMotionMath.Settings.parse(tu.toString());
        check(tb != null && tb.style == AlcMotionMath.TUNNEL && tb.fog == 70 && tu.toString().split(";").length == 11,
                "Tunnel and fog round trip: " + tu);
        AlcMotionMath.Settings old = AlcMotionMath.Settings.parse("on;1;5;5;0;0;50;30;0;0");
        check(old != null && old.fog == 40 && old.style == AlcMotionMath.EACH, "ten-field line reads with fog 40");
        AlcMotionMath.Settings hi = AlcMotionMath.Settings.parse("on;4;5;5;0;0;50;30;0;0;150");
        check(hi != null && hi.fog == 100, "fog clamps to 100");

        if (fails > 0) {
            System.exit(1);
        }
        System.out.println("MotionCheck OK");
    }
}
