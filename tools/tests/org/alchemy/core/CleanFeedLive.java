package org.alchemy.core;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.GeneralPath;
import java.awt.image.BufferedImage;
import javax.swing.SwingUtilities;

/**
 * Run by cleanfeed.sh inside the whole app, on the graphics card: with the effects only on the artist's screen, the
 * glow is on the screen and never in the picture that goes out, also while drawing, at pen lift and after Clear.
 */
public class CleanFeedLive {

    static int fails;
    static AlcCanvas c;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        fails += ok ? 0 : 1;
    }

    static void onSwing(Runnable r) throws Exception {
        SwingUtilities.invokeAndWait(r);
    }

    /** the picture that goes out (as Spout, NDI, the replay buffer and the Show Log take it), or the screen's */
    static BufferedImage picture(boolean out) {
        BufferedImage im = new BufferedImage(c.getWidth(), c.getHeight(), BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = im.createGraphics();
        if (out) {
            c.paintForOutput(g);
        } else {
            c.paintComponent(g.create());
        }
        g.dispose();
        return im;
    }

    static AlcShape block(int x) {
        return new AlcShape(new GeneralPath(new Rectangle(x, 300, 80, 80)), Color.RED, 254, AlcConstants.STYLE_FILL, 1);
    }

    static boolean same(int a, int b) {
        for (int s = 0; s < 24; s += 8) {
            if (Math.abs((a >> s & 255) - (b >> s & 255)) > 3) {
                return false;
            }
        }
        return true;
    }

    /** beside a stroke, where only its glow reaches */
    static boolean glows(BufferedImage im, int x) {
        return !same(im.getRGB(x - 12, 340), im.getRGB(5, 5));
    }

    static boolean stroke(BufferedImage im, int x) {
        return !same(im.getRGB(x + 40, 340), im.getRGB(5, 5));
    }

    static boolean layerGlows(int x) {
        BufferedImage f = c.strokeFrame();
        return f != null && f.getRGB(x - 12, 340) >>> 24 > 2;
    }

    public static void main(String[] a) throws Exception {
        Alchemy.main(new String[0]);
        for (int i = 0; i < 80 && (Alchemy.canvas == null || Alchemy.window == null || !Alchemy.window.isShowing()); i++) {
            Thread.sleep(250);
        }
        Thread.sleep(5000);
        c = Alchemy.canvas;
        final boolean was = AlcSpout.get().isTransparent();   // the setting is kept between runs: put back at the end
        for (final boolean seeThrough : new boolean[]{true, false}) {
            final String on = seeThrough ? "see-through output: " : "solid output: ";
            onSwing(() -> {
                c.clear();
                for (String k : AlcGpuFx.KEYS) {
                    AlcGpuFx.put(k, 0);
                }
                AlcGpuFx.put("glow", 100);
                AlcGpuFx.put("glowSize", 60);
                AlcGpuFx.on = true;
                AlcGpuFx.setOnlyScreen(false);
                AlcSpout.get().setTransparent(seeThrough);
                AlcSpout.get().start();
                c.shapes.add(block(200));
                c.requestRedraw();   // as a brush asks: the frame clock draws it, on the card
            });
            Thread.sleep(700);
            onSwing(() -> {
                need(AlcGpu.isActive(), on + "on the graphics card" + (AlcGpu.isActive() ? "" : ": " + AlcGpu.status()));
                need(glows(picture(true), 200), on + "as before, the glow goes out");
                AlcGpuFx.setOnlyScreen(true);
            });
            Thread.sleep(700);
            onSwing(() -> {
                BufferedImage out = picture(true), mine = picture(false);
                need(stroke(out, 200) && !glows(out, 200), on + "only on my screen: the stroke goes out without its glow");
                need(stroke(mine, 200) && glows(mine, 200), on + "and the screen has both");
                need(!seeThrough || !layerGlows(200), on + "nothing of it in the see-through layer");
            });
            // drawing, lifting, and right after
            final int[] bad = new int[4];
            for (int n = 0; n < 5; n++) {
                final int x = 350 + 110 * n;
                onSwing(() -> {
                    c.createShapes.add(block(x));
                    c.redraw(false);
                });
                for (int k = 0; k < 50; k++) {
                    final int kk = k;
                    onSwing(() -> {
                        if (kk == 15) {
                            c.commitShapes();
                            c.redraw();
                        }
                        BufferedImage out = picture(true), mine = picture(false);
                        bad[0] += stroke(out, x) ? 0 : 1;
                        bad[1] += glows(out, x) || glows(out, 200) ? 1 : 0;
                        bad[2] += stroke(mine, x) ? 0 : 1;
                        bad[3] += glows(mine, 200) ? 0 : 1;
                    });
                    Thread.sleep(6);
                }
                onSwing(() -> need(glows(picture(false), x), on + "the new stroke glows on the screen"));
            }
            need(bad[0] == 0, on + "strokes drawn and lifted are in every picture that goes out (missing " + bad[0] + ")");
            need(bad[1] == 0, on + "with no glow in any of them (" + bad[1] + ")");
            need(bad[2] == 0, on + "and in every picture on the screen (missing " + bad[2] + ")");
            need(bad[3] == 0, on + "where the glow never blinks (" + bad[3] + ")");
            onSwing(() -> {
                c.clear();
                need(!stroke(picture(true), 200) && !stroke(picture(false), 200) && !glows(picture(false), 200), on + "Clear clears both at once");
            });
            Thread.sleep(300);
            onSwing(() -> {
                need(!stroke(picture(false), 200) && !glows(picture(false), 200), on + "and nothing comes back");
                c.shapes.add(block(200));
                AlcShape s = block(500);
                s.blend = AlcConstants.BLEND_MULTIPLY;   // the processor draws this one: no effects at all
                c.shapes.add(s);
                c.redraw(true);
                need(stroke(picture(false), 500) && !glows(picture(false), 200), on + "a picture from the processor isn't covered by an old one with glow");
            });
        }
        onSwing(() -> AlcGpuFx.setOnlyScreen(false));
        System.out.println(fails == 0 ? "CLEAN FEED LIVE OK" : "CLEAN FEED LIVE FAILED");
        AlcSpout.get().setTransparent(was);
        System.out.flush();
        Runtime.getRuntime().halt(0);
    }
}
