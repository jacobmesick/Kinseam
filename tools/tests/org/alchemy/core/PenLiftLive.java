package org.alchemy.core;

import java.awt.Color;
import java.awt.Rectangle;
import java.awt.geom.GeneralPath;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.Random;
import javax.swing.SwingUtilities;

/**
 * Run by penlift.sh inside the whole app: with the see-through output on and heavy strokes on the canvas, lifting
 * the pen takes a fraction of drawing everything, and the finished stroke is in every picture that goes out.
 */
public class PenLiftLive {

    static final int LIFTS = 8, LOOKS = 40;
    static int gone, looks;

    static AlcShape heavy(int seed) {
        Random r = new Random(seed);
        GeneralPath p = new GeneralPath();
        p.moveTo(200, 200);
        for (int k = 0; k < 60; k++) {
            p.curveTo(200 + r.nextInt(900), 200 + r.nextInt(500), 200 + r.nextInt(900), 200 + r.nextInt(500), 200 + r.nextInt(900), 200 + r.nextInt(500));
        }
        return new AlcShape(p, new Color(r.nextInt(255), r.nextInt(255), 200), 120, AlcConstants.STYLE_FILL, 3);
    }

    static void drawingThread(Runnable r) throws Exception {
        SwingUtilities.invokeAndWait(r);
    }

    static boolean showing(int x) {
        BufferedImage f = Alchemy.canvas.strokeFrame();
        return f != null && f.getRGB(x, 820) >>> 24 > 200;
    }

    public static void main(String[] a) throws Exception {
        Alchemy.main(new String[0]);
        for (int i = 0; i < 80 && (Alchemy.canvas == null || Alchemy.window == null || !Alchemy.window.isShowing()); i++) {
            Thread.sleep(250);
        }
        // room for the strokes further down, whatever size the window was left at
        drawingThread(() -> {
            Alchemy.window.setLocation(0, 0);
            Alchemy.window.setSize(1560, 980);
            Alchemy.window.validate();
        });
        Thread.sleep(5000);
        final AlcCanvas c = Alchemy.canvas;
        final boolean was = AlcSpout.get().isTransparent();   // the setting is kept between runs: put back at the end
        final long[] all = new long[1], lift = new long[LIFTS];
        drawingThread(() -> {
            for (int i = 0; i < 60; i++) {
                c.shapes.add(heavy(i));
            }
            AlcSpout.get().setTransparent(true);
            AlcSpout.get().start();
            c.requestRedraw();
        });
        Thread.sleep(2000);
        drawingThread(() -> {
            BufferedImage im = new BufferedImage(c.getWidth(), c.getHeight(), BufferedImage.TYPE_INT_ARGB_PRE);
            java.awt.Graphics2D g = im.createGraphics();
            long t = System.nanoTime();
            for (AlcShape s : c.shapes) {
                AlcParallel.drawShape(g, s);
            }
            all[0] = (System.nanoTime() - t) / 1000000;
            g.dispose();
        });
        for (int n = 0; n < LIFTS; n++) {
            final int nn = n, x = 50 + 60 * n;
            drawingThread(() -> {
                c.createShapes.add(new AlcShape(new GeneralPath(new Rectangle(x - 10, 800, 40, 40)), Color.RED, 254, AlcConstants.STYLE_FILL, 1));
                c.redraw(false);
            });
            for (int k = 0; k < 12; k++) {
                Thread.sleep(10);
                drawingThread(() -> c.requestRedraw());   // something on the canvas moves: frames keep coming
            }
            drawingThread(() -> {
                long t = System.nanoTime();
                c.commitShapes();
                lift[nn] = (System.nanoTime() - t) / 1000000;
                c.redraw();
            });
            for (int k = 0; k < LOOKS; k++) {
                drawingThread(() -> {
                    looks++;
                    gone += showing(x) ? 0 : 1;
                    c.requestRedraw();
                });
                Thread.sleep(6);
            }
        }
        Arrays.sort(lift);
        long mid = lift[LIFTS / 2];
        String on = AlcGpu.isActive() ? "graphics card" : "processor";
        boolean layer = c.layerMode(), quick = mid < all[0] / 2;
        System.out.println((layer ? "ok   " : "FAIL ") + on + ": the canvas goes out see-through");
        System.out.println((quick ? "ok   " : "FAIL ") + on + ": lifting the pen takes " + mid + " ms, drawing every stroke " + all[0] + " ms");
        System.out.println((gone == 0 ? "ok   " : "FAIL ") + on + ": the finished stroke was missing in " + gone + " of " + looks + " looks");
        System.out.println(layer && quick && gone == 0 ? "PEN LIFT LIVE OK" : "PEN LIFT LIVE FAILED");
        AlcSpout.get().setTransparent(was);
        System.out.flush();
        Runtime.getRuntime().halt(0);
    }
}
