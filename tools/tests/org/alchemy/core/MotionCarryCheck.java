/*
 * Kinseam test: Motion carries strokes a brush is still animating (they travel instead of
 * freezing), bakes the carry once they go quiet, and Tunnel fades and deletes strokes.
 * Run from the repo root after ./build.sh:
 *   javac -cp dist/Kinseam.jar -d /tmp/mcc tools/tests/org/alchemy/core/MotionCarryCheck.java
 *   java -cp /tmp/mcc:dist/Kinseam.jar org.alchemy.core.MotionCarryCheck
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class MotionCarryCheck implements AlcConstants {

    static int fails;

    static void need(boolean ok, String what) {
        if (!ok) {
            fails++;
        }
        System.out.println((ok ? "ok   " : "FAIL ") + what);
    }

    static boolean near(double a, double b) {
        return Math.abs(a - b) < 0.01;
    }

    static GeneralPath rect(double x, double y, double w, double h) {
        return new GeneralPath(new Rectangle2D.Double(x, y, w, h));
    }

    static AlcShape shape(GeneralPath p) {
        return new AlcShape(p, Color.RED, 255, STYLE_FILL, 1);
    }

    static final Rectangle2D VIEW = new Rectangle2D.Double(0, 0, 200, 200);
    static final Point2D.Float ORIGIN = new Point2D.Float(0, 0);
    static final Point2D.Float MIDDLE = new Point2D.Float(100, 100);

    static List<AlcShape> frame(AlcMotion m, List<AlcShape> shapes, Point2D.Float c, double factor) {
        return m.stepShapes(shapes, VIEW, c, 0, factor, 0, 0);
    }

    public static void main(String[] a) throws Exception {
        AlcMotion m = AlcMotion.get();
        m.cull = true;
        m.style = AlcMotionMath.TOGETHER;

        // a still stroke is moved in place, as before, with no carry
        m.resetTracking();
        AlcShape still = shape(rect(10, 10, 10, 10));
        List<AlcShape> one = Arrays.asList(still);
        frame(m, one, ORIGIN, 2);
        frame(m, one, ORIGIN, 2);
        need(near(still.getPath().getBounds2D().getX(), 40) && still.getCarry() == null,
                "a still stroke moves in place: " + still.getPath().getBounds2D());

        // a stroke a brush animates (new path every frame) travels by its carry
        m.resetTracking();
        AlcShape live = shape(rect(10, 10, 10, 10));
        one = Arrays.asList(live);
        frame(m, one, ORIGIN, 2);                      // the first frame sees it as still
        for (int i = 0; i < 3; i++) {
            live.setPath(rect(10, 10, 10, 10));        // the brush redraws it where it lives
            frame(m, one, ORIGIN, 2);
        }
        Rectangle2D db = live.drawPath().getBounds2D();
        need(near(live.getPath().getBounds2D().getX(), 10), "the brush's own path is left alone");
        need(near(db.getX(), 80) && near(db.getWidth(), 80), "an animated stroke travels with Motion: " + db);

        // a brush that skips a frame: the stroke keeps going, it never jumps back
        frame(m, one, ORIGIN, 2);                      // no new path this frame
        need(near(live.drawPath().getBounds2D().getX(), 160), "a skipped frame keeps the carry going: "
                + live.drawPath().getBounds2D());
        need(live.getCarry() != null, "and keeps the carry (not baked yet)");
        live.setPath(rect(10, 10, 10, 10));
        frame(m, one, ORIGIN, 2);
        need(near(live.drawPath().getBounds2D().getX(), 320), "then animates on from there: " + live.drawPath().getBounds2D());

        // quiet for 15 frames: the carry is baked into the path
        Rectangle2D held = live.drawPath().getBounds2D();
        for (int i = 0; i < 14; i++) {
            frame(m, one, ORIGIN, 1);
        }
        need(live.getCarry() != null, "14 quiet frames: still carried");
        frame(m, one, ORIGIN, 1);
        need(live.getCarry() == null && near(live.getPath().getBounds2D().getX(), held.getX()),
                "15 quiet frames: baked where it was drawn: " + live.getPath().getBounds2D());

        // Freeze: the brushes stop, so every carry is baked (erasers and flips see the real place)
        m.resetTracking();
        AlcShape fz = shape(rect(10, 10, 10, 10));
        fz.setCarry(java.awt.geom.AffineTransform.getTranslateInstance(30, 0));
        m.bakeAll(Arrays.asList(fz));
        need(fz.getCarry() == null && near(fz.getPath().getBounds2D().getX(), 40), "Freeze bakes the carry");

        // Tunnel: off the page is gone, partly on stays
        m.style = AlcMotionMath.TUNNEL;
        m.fog = 0;
        m.resetTracking();
        AlcShape off = shape(rect(300, 300, 10, 10));
        AlcShape edge = shape(rect(190, 190, 20, 20));
        List<AlcShape> two = new ArrayList<AlcShape>(Arrays.asList(off, edge));
        List<AlcShape> gone = frame(m, two, MIDDLE, 1.0001);
        need(gone.contains(off) && !gone.contains(edge), "Tunnel deletes strokes fully off the page only: " + gone.size());

        // Tunnel below zero: a stroke shrunk to nothing is gone
        m.resetTracking();
        AlcShape tiny = shape(rect(150, 150, 0.3, 0.3));
        gone = frame(m, Arrays.asList(tiny), MIDDLE, 0.9);
        need(gone.contains(tiny), "Tunnel deletes a stroke shrunk to nothing");
        need(frame(m, Arrays.asList(tiny), MIDDLE, 1.1).isEmpty(), "but not while zooming in");

        // fog dims strokes near the vanishing point
        m.fog = 100;
        m.resetTracking();
        AlcShape centre = shape(rect(99, 99, 2, 2));
        AlcShape far = shape(rect(180, 100, 10, 10));
        frame(m, Arrays.asList(centre, far), MIDDLE, 1.0001);
        need(centre.getFade() < 0.1f && far.getFade() == 1f, "fog: " + centre.getFade() + " at the centre, " + far.getFade() + " far out");

        // fading to nothing while shrinking is gone too
        gone = frame(m, Arrays.asList(centre), MIDDLE, 0.99);
        need(gone.contains(centre), "fog: a stroke faded away while shrinking is deleted");

        // other styles: fade back to 1
        m.style = AlcMotionMath.TOGETHER;
        frame(m, Arrays.asList(centre), MIDDLE, 1.0001);
        need(centre.getFade() == 1f, "leaving Tunnel clears the fog");

        // "delete strokes far off the canvas" switched off: nothing is deleted
        m.style = AlcMotionMath.TUNNEL;
        m.cull = false;
        m.resetTracking();
        off = shape(rect(300, 300, 10, 10));
        need(frame(m, Arrays.asList(off), MIDDLE, 1.0001).isEmpty(), "with deleting off, Tunnel keeps everything");
        m.cull = true;

        // the Fog slider and the MCP motion tool
        final AlcMotionMath.Settings was = m.settings();
        m.fog = 33;
        if (Alchemy.bundle == null) {
            Alchemy.bundle = java.util.ResourceBundle.getBundle("org/alchemy/core/AlcResourceBundle", java.util.Locale.ENGLISH);
        }
        javax.swing.SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                AlcMotionControls.install();
            }
        });
        need(AlcMotionControls.home("Fog", 99) == 33, "Motion/Fog is a real slider: " + AlcMotionControls.home("Fog", 99));
        final java.util.Map<String, Object> args = new java.util.HashMap<String, Object>();
        args.put("style", "Tunnel");
        args.put("fog", 70);
        args.put("on", false);
        // the MCP server runs tools on the Swing thread (AlcControl.onSwing)
        final Object[] res = new Object[1];
        javax.swing.SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                res[0] = AlcControl.motion(args);
            }
        });
        Object r = res[0];
        need(String.valueOf(r).contains("style=Tunnel") && String.valueOf(r).contains("fog=70"), "MCP motion takes Tunnel and fog: " + r);
        need(m.settings().fog == 70 && m.style == AlcMotionMath.TUNNEL, "and Motion has them");
        javax.swing.SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                AlcMotion.get().apply(was);
            }
        });

        System.out.println(fails == 0 ? "MOTION CARRY OK" : "MOTION CARRY FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
