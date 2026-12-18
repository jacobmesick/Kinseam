/*
 * Kinseam test: the Curve, Circle, Ellipse and Arc shape modes, as gestures (press, drag, release,
 * keys) turned into the points the brush is given.
 * Run from the repo root after ./build.sh:
 *   javac -cp dist/Kinseam.jar -d /tmp/sg tools/tests/org/alchemy/core/ShapeGestureCheck.java
 *   java -Djava.awt.headless=true -cp /tmp/sg:dist/Kinseam.jar org.alchemy.core.ShapeGestureCheck
 */
package org.alchemy.core;

import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.List;

public class ShapeGestureCheck {

    static int fails;

    static void check(boolean ok, String what) {
        if (!ok) {
            fails++;
            System.out.println("FAIL: " + what);
        }
    }

    static Rectangle2D bounds(List<Point2D.Float> p) {
        Rectangle2D.Float r = new Rectangle2D.Float(p.get(0).x, p.get(0).y, 0, 0);
        for (Point2D.Float q : p) {
            r.add(q);
        }
        return r;
    }

    static double maxStep(List<Point2D.Float> p) {
        double m = 0;
        for (int i = 1; i < p.size(); i++) {
            m = Math.max(m, p.get(i).distance(p.get(i - 1)));
        }
        return m;
    }

    static boolean near(double a, double b, double tol) {
        return Math.abs(a - b) <= tol;
    }

    public static void main(String[] a) {
        // ---- Circle: press at the centre, drag out the radius
        AlcShapeGesture g = new AlcShapeGesture(AlcShapeGesture.CIRCLE);
        g.press(200, 200, 1, false, false);
        check(g.active(), "circle: placing after the press");
        g.drag(260, 200, false);
        check(!g.guide().getBounds2D().isEmpty(), "circle: a guide while dragging");
        g.release(260, 200, false);
        check(g.finished(), "circle: done on release");
        List<Point2D.Float> c = g.points();
        check(g.closed(), "circle: closed");
        Rectangle2D cb = bounds(c);
        check(near(cb.getWidth(), 120, 2) && near(cb.getHeight(), 120, 2), "circle: radius 60 (" + cb + ")");
        check(near(c.get(0).x, 260, 1) && near(c.get(0).y, 200, 1), "circle: starts where you let go");
        check(maxStep(c) < 6, "circle: smooth (" + maxStep(c) + ")");
        // a tap is no circle
        g = new AlcShapeGesture(AlcShapeGesture.CIRCLE);
        g.press(10, 10, 1, false, false);
        g.release(11, 10, false);
        check(!g.finished() && !g.active(), "circle: a tap makes nothing");

        // ---- Ellipse: drag a box; Shift makes it round
        g = new AlcShapeGesture(AlcShapeGesture.ELLIPSE);
        g.press(100, 100, 1, false, false);
        g.drag(300, 180, false);
        g.release(300, 180, false);
        check(g.finished() && g.closed(), "ellipse: done and closed");
        Rectangle2D eb = bounds(g.points());
        check(near(eb.getMinX(), 100, 2) && near(eb.getMaxX(), 300, 2) && near(eb.getMinY(), 100, 2) && near(eb.getMaxY(), 180, 2),
                "ellipse: fills the box (" + eb + ")");
        g = new AlcShapeGesture(AlcShapeGesture.ELLIPSE);
        g.press(100, 100, 1, false, false);
        g.drag(300, 180, true);
        g.release(300, 180, true);
        Rectangle2D rb = bounds(g.points());
        check(near(rb.getWidth(), rb.getHeight(), 2), "ellipse with Shift: a circle (" + rb + ")");
        g = new AlcShapeGesture(AlcShapeGesture.ELLIPSE);
        g.press(300, 180, 1, false, false);
        g.release(100, 100, false);
        Rectangle2D back = bounds(g.points());
        check(near(back.getWidth(), 200, 2) && near(back.getHeight(), 80, 2), "ellipse: dragged backwards works too");

        // ---- Arc: drag from end to end, then move to bend it and click
        g = new AlcShapeGesture(AlcShapeGesture.ARC);
        g.press(100, 300, 1, false, false);
        g.drag(300, 300, false);
        g.release(300, 300, false);
        check(g.active() && !g.finished(), "arc: after the drag it waits for the bend");
        g.move(200, 200);
        check(!g.guide().getBounds2D().isEmpty(), "arc: a guide while bending");
        g.press(200, 200, 1, false, false);
        check(g.finished() && !g.closed(), "arc: a click finishes it, open");
        List<Point2D.Float> arc = g.points();
        check(near(arc.get(0).x, 100, 1) && near(arc.get(arc.size() - 1).x, 300, 1), "arc: from one end to the other");
        Rectangle2D ab = bounds(arc);
        check(near(ab.getMinY(), 200, 2), "arc: passes through the bend point (" + ab + ")");
        check(maxStep(arc) < 6, "arc: smooth");
        // bending it the other way
        g = new AlcShapeGesture(AlcShapeGesture.ARC);
        g.press(100, 300, 1, false, false);
        g.release(300, 300, false);
        g.press(200, 420, 1, false, false);
        check(near(bounds(g.points()).getMaxY(), 420, 2), "arc: bends downwards too");
        // three points in a row: a straight line
        g = new AlcShapeGesture(AlcShapeGesture.ARC);
        g.press(100, 300, 1, false, false);
        g.release(300, 300, false);
        g.press(200, 300, 1, false, false);
        check(g.finished() && near(bounds(g.points()).getHeight(), 0, 1), "arc: no bend, a straight line");
        // Esc while bending
        g = new AlcShapeGesture(AlcShapeGesture.ARC);
        g.press(100, 300, 1, false, false);
        g.release(300, 300, false);
        check(g.escape() && !g.active() && !g.finished(), "arc: Esc cancels");

        // ---- Curve: click for corners, drag to bend
        g = new AlcShapeGesture(AlcShapeGesture.CURVE);
        g.press(100, 100, 1, false, false);
        g.release(100, 100, false);
        g.press(200, 100, 1, false, false);
        g.release(200, 100, false);
        g.press(300, 100, 1, false, false);
        g.release(300, 100, false);
        check(g.active() && !g.finished(), "curve: placing points");
        check(g.enter(false) && g.finished() && !g.closed(), "curve: Enter finishes it open");
        Rectangle2D straight = bounds(g.points());
        check(near(straight.getHeight(), 0, 1) && near(straight.getWidth(), 200, 1), "curve: clicks only make straight lines");
        // dragging a point bends the curve through it
        g = new AlcShapeGesture(AlcShapeGesture.CURVE);
        g.press(100, 100, 1, false, false);
        g.drag(150, 40, false);
        g.release(150, 40, false);
        g.press(300, 100, 1, false, false);
        g.release(300, 100, false);
        g.enter(false);
        Rectangle2D bent = bounds(g.points());
        check(bent.getMinY() < 85, "curve: a dragged point bends the line out (" + bent + ")");
        check(near(g.points().get(0).x, 100, 1) && near(g.points().get(g.points().size() - 1).x, 300, 1), "curve: still from point to point");
        check(maxStep(g.points()) < 6, "curve: smooth");
        // clicking the first point closes it
        g = new AlcShapeGesture(AlcShapeGesture.CURVE);
        g.press(100, 100, 1, false, false);
        g.release(100, 100, false);
        g.press(200, 100, 1, false, false);
        g.release(200, 100, false);
        g.press(150, 180, 1, false, false);
        g.release(150, 180, false);
        g.press(103, 102, 1, false, false);
        check(g.finished() && g.closed(), "curve: clicking the first point closes it");
        // a double-click finishes it open, without an extra point
        g = new AlcShapeGesture(AlcShapeGesture.CURVE);
        g.press(100, 100, 1, false, false);
        g.release(100, 100, false);
        g.press(200, 150, 1, false, false);
        g.release(200, 150, false);
        g.press(200, 150, 2, false, false);
        check(g.finished() && !g.closed(), "curve: a double-click finishes it");
        check(near(bounds(g.points()).getMaxX(), 200, 1), "curve: the double-click adds no point");
        // right-click finishes too; Backspace takes back a point; Esc throws it away
        g = new AlcShapeGesture(AlcShapeGesture.CURVE);
        g.press(100, 100, 1, false, false);
        g.release(100, 100, false);
        g.press(200, 100, 1, false, false);
        g.release(200, 100, false);
        g.press(300, 300, 1, false, false);
        g.release(300, 300, false);
        check(g.backspace(), "curve: Backspace takes back the last point");
        g.press(0, 0, 1, true, false);
        check(g.finished() && near(bounds(g.points()).getMaxY(), 100, 1), "curve: right-click finishes, without the taken-back point");
        g = new AlcShapeGesture(AlcShapeGesture.CURVE);
        g.press(100, 100, 1, false, false);
        g.release(100, 100, false);
        check(g.escape() && !g.active(), "curve: Esc throws it away");
        // one point is not a curve
        g = new AlcShapeGesture(AlcShapeGesture.CURVE);
        g.press(100, 100, 1, false, false);
        g.release(100, 100, false);
        g.enter(false);
        check(!g.finished(), "curve: one point makes nothing");

        // the names, in the menu's order
        check(AlcGeometry.NAMES.length == 7 && AlcGeometry.NAMES[AlcShapeGesture.CURVE].equals("Curve")
                && AlcGeometry.NAMES[AlcShapeGesture.ARC].equals("Arc"), "the Shape menu lists the new modes");
        check(AlcGeometry.KEYS[AlcShapeGesture.ELLIPSE].equals("ellipse"), "MCP names");
        check(AlcGeometry.modeFor("arc") == AlcShapeGesture.ARC && AlcGeometry.modeFor("Ellipse") == AlcShapeGesture.ELLIPSE
                && AlcGeometry.modeFor("polygon") == AlcGeometry.POLYGON && AlcGeometry.modeFor("nonsense") == -1, "MCP names back to modes");
        check(AlcGeometry.clicky(AlcShapeGesture.CURVE) && AlcGeometry.clicky(AlcShapeGesture.ARC) && !AlcGeometry.clicky(AlcShapeGesture.CIRCLE),
                "click-placed modes");

        if (fails == 0) {
            System.out.println("SHAPE GESTURE CHECK OK");
        } else {
            System.out.println(fails + " FAILED");
            System.exit(1);
        }
    }
}
