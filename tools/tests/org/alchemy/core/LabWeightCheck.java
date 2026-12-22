package org.alchemy.core;

import java.io.File;
import java.nio.file.Files;
import javax.swing.SwingUtilities;

/**
 * The Brush Lab's Weight strip: it waits for editing to stop, measures the brush being
 * edited, and shows the level, how many strokes fit a frame, and the causes with fixes.
 */
public class LabWeightCheck {

    static int bad;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            bad++;
        }
    }

    /** a test brush: puts down 30 squares when the pen lifts */
    public static class Blocks extends AlcModule {

        AlcShape last;

        public Blocks() {
        }

        @Override
        protected void setup() {
            // keeps moving, like a stroke with a Live wire on the music
            new AlcClockTimer(33, new java.awt.event.ActionListener() {

                public void actionPerformed(java.awt.event.ActionEvent e) {
                    if (last != null) {
                        java.awt.geom.GeneralPath p = new java.awt.geom.GeneralPath();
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

        @Override
        public void mouseReleased(java.awt.event.MouseEvent e) {
            for (int i = 0; i < 30; i++) {
                java.awt.geom.GeneralPath p = new java.awt.geom.GeneralPath();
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

    public static void main(String[] args) throws Exception {
        System.setProperty("kinseam.noFrameClock", "true");
        File dir = Files.createTempDirectory("brushes").toFile();
        System.setProperty("kinseam.brushesDir", dir.getPath());
        if (Alchemy.preferences == null) {
            Alchemy.preferences = new AlcPreferences();
        }
        if (Alchemy.bundle == null) {
            Alchemy.bundle = java.util.ResourceBundle.getBundle("org/alchemy/core/AlcResourceBundle", java.util.Locale.ENGLISH);
        }
        final AlcBrushLabWindow[] w = new AlcBrushLabWindow[1];
        final int[] probes = {0};
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                AlcBrushLabWindow.costModule = new Blocks();
                AlcBrushLabWindow.costModule.setName("Squares");
                AlcBrushLabWindow.costProbes = probes;
                w[0] = AlcBrushLabWindow.forTest();
                w[0].load("Ribbon");
                need(w[0].weightText().startsWith("Measuring"), "after loading a brush the strip says it is measuring: " + w[0].weightText());
                // quick edits: one measurement after they stop
                w[0].weighSoon();
                w[0].weighSoon();
                w[0].weighSoon();
            }
        });
        long t0 = System.currentTimeMillis(), until = t0 + 12000;
        String text = "";
        while (System.currentTimeMillis() < until) {
            Thread.sleep(100);
            final String[] t = new String[1];
            SwingUtilities.invokeAndWait(new Runnable() {

                public void run() {
                    t[0] = w[0].weightText();
                }
            });
            text = t[0];
            if (!text.startsWith("Measuring")) {
                break;
            }
        }
        need(text.startsWith("Light") || text.startsWith("Medium") || text.startsWith("Heavy") || text.startsWith("Very heavy"),
                "it shows a level: " + text);
        need(text.contains("strokes fill a 60 FPS frame"), "and how many strokes fit a frame");
        long took = System.currentTimeMillis() - t0;
        need(took < 4500, "a Brush Lab brush with a Live wire is measured within a few seconds (" + took + " ms)");
        need(probes[0] == 1, "quick edits are measured once, after they stop (" + probes[0] + ")");
        final String[] why = new String[1];
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                why[0] = w[0].weightWhy();
            }
        });
        need(why[0].contains("Layer 1 Ribbon") && why[0].contains("Width"), "the causes name the layer and the fix: " + why[0]);
        need(!why[0].contains("It keeps moving"), "a named Live wire is the reason given, not a second general one");
        System.out.println(bad == 0 ? "LabWeightCheck OK" : "LabWeightCheck FAILED " + bad);
        System.exit(bad == 0 ? 0 : 1);
    }
}
