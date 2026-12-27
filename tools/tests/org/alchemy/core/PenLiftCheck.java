package org.alchemy.core;

import java.awt.Color;
import java.awt.PaintContext;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.TexturePaint;
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.ColorModel;
import java.lang.reflect.Field;
import java.util.ArrayList;

/** Lifting the pen adds the new stroke to a see-through picture; the strokes already there are not drawn again. */
public class PenLiftCheck {

    static int fails, painted;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    /** a plain colour that counts how often it is painted with */
    static final class Counted extends TexturePaint {

        Counted(BufferedImage im) {
            super(im, new Rectangle(0, 0, 4, 4));
        }

        @Override
        public PaintContext createContext(ColorModel cm, Rectangle d, Rectangle2D u, AffineTransform t, RenderingHints h) {
            synchronized (PenLiftCheck.class) {
                painted++;
            }
            return super.createContext(cm, d, u, t, h);
        }
    }

    static AlcCanvas c;

    static Field field(String name) throws Exception {
        Field f = AlcCanvas.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    static AlcShape shape(int i, int alpha) throws Exception {
        GeneralPath p = new GeneralPath();
        p.moveTo(40 + i * 23 % 600, 30 + i * 37 % 300);
        p.curveTo(200 + i * 5, 10, 90, 350 - i, 500 - i * 3, 200 + i * 2);
        AlcShape s = new AlcShape(p, new Color(40 * i % 255, 200 - i * 3, 90, alpha), alpha, i % 2, 6);
        return s;
    }

    static AlcShape counted(int i) throws Exception {
        AlcShape s = shape(i, 160);
        BufferedImage im = new BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB);
        for (int k = 0; k < 16; k++) {
            im.setRGB(k % 4, k / 4, 0xA0000000 | i * 5000 + 77);
        }
        s.setTexturePaint(new Counted(im));
        return s;
    }

    @SuppressWarnings("unchecked")
    static ArrayList<AlcShape> list(String name) throws Exception {
        return (ArrayList<AlcShape>) field(name).get(c);
    }

    static int far(BufferedImage a, BufferedImage b) {
        int worst = 0;
        for (int y = 0; y < a.getHeight(); y++) {
            for (int x = 0; x < a.getWidth(); x++) {
                int p = a.getRGB(x, y), q = b.getRGB(x, y);
                if (p >>> 24 < 8 && q >>> 24 < 8) {
                    continue;
                }
                for (int s = 0; s < 32; s += 8) {
                    worst = Math.max(worst, Math.abs((p >> s & 255) - (q >> s & 255)) * (p >>> 24) / 255);
                }
            }
        }
        return worst;
    }

    /** every stroke, one after the other */
    static BufferedImage inOrder() throws Exception {
        BufferedImage im = new BufferedImage(c.getWidth(), c.getHeight(), BufferedImage.TYPE_INT_ARGB_PRE);
        java.awt.Graphics2D g = im.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        for (String l : new String[]{"shapes", "createShapes", "affectShapes"}) {
            for (AlcShape s : list(l)) {
                AlcParallel.drawShape(g, s);
            }
        }
        g.dispose();
        return im;
    }

    /** the pen lifts on what is in createShapes: how many old strokes were painted, and is the picture right */
    static void lift(String what, boolean added) throws Exception {
        painted = 0;
        BufferedImage got = (BufferedImage) c.liftedPicture();
        int again = painted;
        BufferedImage right = inOrder();
        if (added) {
            need(again == 0, what + ": strokes already there painted again: " + again);
        }
        int d = got.getWidth() == right.getWidth() ? far(got, right) : 999;
        // drawn on several cores, see-through strokes round a little differently
        need(d <= (added ? 1 : 24), what + ": the same picture as drawing everything (off by " + d + " of 255)");
    }

    public static void main(String[] a) throws Exception {
        Alchemy.preferences = new AlcPreferences();
        c = new AlcCanvas(true);
        Alchemy.canvas = c;
        if (Alchemy.session == null) {
            Alchemy.session = new AlcSession();
        }
        c.setSize(700, 400);
        field("liveBackground").set(c, new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB));   // see-through, as with Spout's Transparent
        need(c.layerMode(), "the canvas is a see-through layer");
        ArrayList<AlcShape> done = list("shapes"), now = list("createShapes"), affected = list("affectShapes");
        lift("a blank canvas, never drawn", true);
        for (int i = 0; i < 40; i++) {
            done.add(counted(i));
        }
        now.add(shape(45, 120));
        lift("no picture yet", false);

        now.clear();
        field("canvasImage").set(c, inOrder());
        now.add(shape(41, 130));
        now.add(shape(42, 255));
        affected.add(shape(43, 90));
        lift("a stroke", true);

        AlcShape add = shape(44, 200);
        add.blend = AlcConstants.BLEND_SCREEN;
        now.add(add);
        lift("a stroke in Screen", true);

        c.setSize(600, 380);
        lift("the canvas has changed size", false);
        c.setSize(700, 400);
        BufferedImage solid = new BufferedImage(700, 400, BufferedImage.TYPE_INT_RGB);
        field("canvasImage").set(c, solid);
        lift("the picture was a solid one", false);

        // busy, live pictures are drawn smaller; back at full size, the last small one is still there for a moment
        BufferedImage small = new BufferedImage(595, 340, BufferedImage.TYPE_INT_ARGB_PRE);
        field("canvasImage").set(c, small);
        need(c.getRenderScale() == 1f, "drawing at full size again");
        BufferedImage out = c.strokeFrame();
        need(out.getWidth() == 700 && out.getHeight() == 400, "what goes out keeps its size while a stroke is drawn: " + out.getWidth() + "x" + out.getHeight());
        painted = 0;
        c.liftedPicture();
        need(painted == 0, "lifting the pen just then: strokes already there painted again: " + painted);
        now.clear();
        affected.clear();
        out = c.strokeFrame();
        need(out.getWidth() == 700 && out.getHeight() == 400, "and with no stroke being drawn: " + out.getWidth() + "x" + out.getHeight());
        System.out.println(fails == 0 ? "PEN LIFT OK" : "PEN LIFT FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
