package org.alchemy.core;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.geom.GeneralPath;

/**
 * The probe draws a test stroke in a private copy and watches it: a still brush settles at
 * once, a brush that keeps moving never does, a brush that draws nothing can't be measured,
 * and the real canvas is never touched. Run with -Dkinseam.noFrameClock=true (timers on Swing).
 */
public class CostProbeCheck {

    static int bad;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            bad++;
        }
    }

    /** puts down `count` squares on release; keeps wobbling one when `moving` */
    public static class Squares extends AlcModule {

        static int count = 40;
        static boolean moving;
        AlcShape last;

        public Squares() {
        }

        @Override
        protected void setup() {
            if (moving) {
                new AlcClockTimer(33, new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        if (last != null) {
                            GeneralPath p = new GeneralPath();
                            float d = (float) (5 * Math.sin(System.currentTimeMillis() / 50.0));
                            p.moveTo(10 + d, 10);
                            p.lineTo(60, 10);
                            p.lineTo(60, 60);
                            p.closePath();
                            last.setPath(p);
                        }
                    }
                }).start();
            }
        }

        @Override
        public void mouseReleased(MouseEvent e) {
            for (int i = 0; i < count; i++) {
                GeneralPath p = new GeneralPath();
                p.moveTo(i * 10, 100);
                p.lineTo(i * 10 + 30, 100);
                p.lineTo(i * 10 + 30, 130);
                p.closePath();
                AlcShape s = new AlcShape(new java.awt.Point(0, 0), java.awt.Color.WHITE, 255, AlcConstants.STYLE_FILL, 1);
                s.setPath(p);
                canvas.shapes.add(s);
                last = s;
            }
        }
    }

    static AlcCostProbe.Result run(final int count, final boolean moving) throws Exception {
        final AlcCostProbe.Result[] out = new AlcCostProbe.Result[1];
        javax.swing.SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                Squares.count = count;
                Squares.moving = moving;
                Squares real = new Squares();
                real.setName("Squares");
                AlcCostProbe.probe(real, null, new AlcCostProbe.Done() {

                    public void done(AlcCostProbe.Result r) {
                        out[0] = r;
                    }
                });
            }
        });
        long until = System.currentTimeMillis() + AlcCostProbe.WATCH_MS + 3000;
        while (out[0] == null && System.currentTimeMillis() < until) {
            Thread.sleep(50);
        }
        return out[0];
    }

    public static void main(String[] args) throws Exception {
        System.setProperty("kinseam.noFrameClock", "true");   // (the brushes' timers run on Swing here)
        if (Alchemy.bundle == null) {
            Alchemy.bundle = java.util.ResourceBundle.getBundle("org/alchemy/core/AlcResourceBundle", java.util.Locale.ENGLISH);
        }
        if (Alchemy.preferences == null) {
            Alchemy.preferences = new AlcPreferences();
        }
        long t0 = System.currentTimeMillis();
        AlcCostProbe.Result still = run(40, false);
        long took = System.currentTimeMillis() - t0;
        need(still != null && still.measured, "a still brush is measured");
        need(still != null && still.shapes == 40 && still.units > 0, "it counts the 40 pieces (" + (still == null ? "-" : still.shapes) + ")");
        need(still != null && still.settle < 0.2f && "Light".equals(still.level()), "still once drawn: Light (" + (still == null ? "-" : still.summary()) + ")");
        need(took < AlcCostProbe.QUIET_MS + 1500, "a still brush is done quickly (" + took + " ms)");
        AlcCostProbe.Result moving = run(40, true);
        need(moving != null && moving.measured && moving.never(), "a brush that keeps moving never settles");
        boolean named = false;
        for (AlcCostProbe.Part p : moving.causes) {
            named |= p.moving;
        }
        need(named, "the reasons say it keeps moving");
        AlcCostProbe.Result none = run(0, false);
        need(none != null && !none.measured && none.summary().startsWith("Can't measure"), "a brush that draws nothing can't be measured");
        // a Live wire on the music keeps a Brush Lab stroke moving on stage, even if it was measured in silence
        AlcRecipe rec = AlcRecipe.parse("name = W\nlayer = ribbon\nL1.width = 10\nwire = L1.width <- Bass, straight, 0.2 .. 3, live\n");
        AlcCostProbe.Result whole = new AlcCostProbe.Result(), one = new AlcCostProbe.Result();
        whole.measured = one.measured = true;
        whole.units = one.units = 100;
        whole.shapes = one.shapes = 1;
        whole.settle = one.settle = 0;
        java.util.Map<String, AlcCostProbe.Result> got = new java.util.HashMap<String, AlcCostProbe.Result>();
        got.put("all", whole);
        got.put("L0", one);
        AlcCostProbe.Result c = AlcCostProbe.combine(rec, got, java.util.Arrays.asList(0));
        boolean wire = false;
        for (AlcCostProbe.Part p : c.causes) {
            wire |= p.moving && p.what.startsWith("Live wire Bass");
        }
        need(c.never() && wire, "a Live wire on Bass: never settles, and the wire is named");
        // a Live wire on Pulse moves the canvas fluid, not the stroke: it settles, and Pulse is named
        AlcRecipe pr = AlcRecipe.parse("name = K\nlayer = shape\nL1.pulse = 70\nwire = L1.pulse <- Kick, straight, 0 .. 1, live, decay 250\n");
        AlcCostProbe.Result pw = new AlcCostProbe.Result(), p1 = new AlcCostProbe.Result();
        pw.measured = p1.measured = true;
        pw.units = p1.units = 100;
        pw.shapes = p1.shapes = 1;
        pw.settle = p1.settle = 0;
        java.util.Map<String, AlcCostProbe.Result> pg = new java.util.HashMap<String, AlcCostProbe.Result>();
        pg.put("all", pw);
        pg.put("L0", p1);
        AlcCostProbe.Result pc = AlcCostProbe.combine(pr, pg, java.util.Arrays.asList(0));
        boolean pulseNamed = false, stillMoving = false;
        for (AlcCostProbe.Part p : pc.causes) {
            System.out.println("  " + p.what + " | " + p.fix);
            pulseNamed |= p.what.startsWith("Pulse");
            stillMoving |= p.moving;
        }
        need(!pc.never() && !stillMoving && pulseNamed, "a Live wire on Pulse: the stroke settles, and Pulse is named");
        need(AlcPreviewSandbox.current == null && AlcModule.canvas == null, "the real canvas was never swapped out");
        System.exit(bad == 0 ? 0 : 1);
    }
}
